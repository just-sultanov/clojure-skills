"use strict";

// One NOTICE.md format for every adapted skill and for the aggregate root
// NOTICE.md: a block per adapted upstream, headed by `<owner>/<repo>` and
// carrying its own pinned revision. The `notice:*` tasks validate the blocks;
// `notice:diff` and the sync workflow read them, so the format rules live
// here only. This file is not executable, so mise does not expose it as a
// task.

const { execFileSync } = require("node:child_process");
const fs = require("node:fs");
const path = require("node:path");

const FIELDS = ["Upstream", "Source", "Author", "License", "Pinned revision"];
const UPSTREAM = /^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/;
const SPDX = /^[A-Za-z0-9.+-]+$/;
const PIN = /^([0-9a-f]{40}) \((\d{4})-(\d{2})-(\d{2})\)$/;

function stripAngles(value) {
  const match = value.match(/^<(.+)>$/);
  return match ? match[1] : value;
}

// Collects every `<owner>/<repo>` heading with the `- Key: value` lines that
// follow it. Any other heading closes the block.
function parseNotice(text) {
  const blocks = [];
  let current;
  for (const line of text.split(/\r?\n/)) {
    const heading = line.match(/^(#{1,6})\s+(.+?)\s*$/);
    if (heading) {
      if (current) {
        blocks.push(current);
        current = undefined;
      }
      if (UPSTREAM.test(heading[2])) {
        current = {
          heading: heading[2],
          level: heading[1].length,
          fields: {},
          lines: [],
        };
      }
      continue;
    }
    if (!current) continue;
    current.lines.push(line);
    const field = line.match(/^-\s+([A-Za-z][A-Za-z ]*?):\s*(.*?)\s*$/);
    if (field) current.fields[field[1]] = stripAngles(field[2]);
  }
  if (current) blocks.push(current);
  return { blocks };
}

// Splits the root NOTICE.md into its `## <skill>` sections.
function parseRootSections(text) {
  const sections = [];
  for (const part of text.split(/^## /m).slice(1)) {
    const [heading, ...rest] = part.split(/\r?\n/);
    sections.push({ name: heading.trim(), text: rest.join("\n") });
  }
  return sections;
}

function dateError(value) {
  const match = value.match(PIN);
  if (!match) {
    return `expected "- Pinned revision: <40-hex sha> (<YYYY-MM-DD>)", got "${value}"`;
  }
  const [, , year, month, day] = match;
  const date = new Date(Date.UTC(Number(year), Number(month) - 1, Number(day)));
  if (
    date.getUTCFullYear() !== Number(year) ||
    date.getUTCMonth() !== Number(month) - 1 ||
    date.getUTCDate() !== Number(day)
  ) {
    return `pinned revision date "${year}-${month}-${day}" is not a calendar date`;
  }
  return undefined;
}

function blockErrors(block, label, level) {
  const errors = [];
  const at = `${label}: block "${block.heading}"`;
  if (level !== undefined && block.level !== level) {
    errors.push(`${at} must be a level-${level} heading`);
  }
  for (const field of FIELDS) {
    if (!block.fields[field]) errors.push(`${at} is missing "- ${field}:"`);
  }
  if (block.fields.Upstream && block.fields.Upstream !== block.heading) {
    errors.push(
      `${at} has "- Upstream: ${block.fields.Upstream}:"; it must match the heading`,
    );
  }
  if (block.fields.Source && !/^https?:\/\/\S+$/.test(block.fields.Source)) {
    errors.push(`${at} has "- Source:" without an http(s) URL`);
  }
  if (block.fields.License && !SPDX.test(block.fields.License)) {
    errors.push(
      `${at} has "- License: ${block.fields.License}:"; use one SPDX id`,
    );
  }
  const pin = block.fields["Pinned revision"];
  if (pin) {
    const error = dateError(pin);
    if (error) errors.push(`${at} ${error}`);
  }
  return errors;
}

// Validates one adapted skill's NOTICE.md against the license declared in its
// SKILL.md. Returns the parsed blocks so the root check can compare the two
// files.
function validateSkillNotice(text, skill, license) {
  const label = `${skill} NOTICE.md`;
  const { blocks } = parseNotice(text);
  const errors = [];
  if (!blocks.length) {
    errors.push(`${label}: needs one block per adapted upstream`);
  }
  const seen = new Set();
  for (const block of blocks) {
    errors.push(...blockErrors(block, label, 2));
    if (seen.has(block.heading)) {
      errors.push(`${label}: duplicate block "${block.heading}"`);
    }
    seen.add(block.heading);
  }
  if (blocks.length && !license) {
    errors.push(`${label}: adapted skill needs a "license:" line in SKILL.md`);
  }
  if (blocks.length && license) {
    const declared = new Set(
      license
        .split(/\s+AND\s+/)
        .map((id) => id.trim())
        .filter(Boolean),
    );
    const upstreams = new Set(
      blocks
        .map((block) => block.fields.License)
        .filter((id) => id && SPDX.test(id)),
    );
    const missing = [...upstreams].filter((id) => !declared.has(id));
    const extra = [...declared].filter((id) => !upstreams.has(id));
    if (missing.length || extra.length) {
      errors.push(
        `${label}: "license: ${license}" must equal the upstream licenses (${[...upstreams].join(" AND ") || "none parsed"})`,
      );
    }
  }
  return { blocks, errors };
}

// Validates the root NOTICE.md against the skills' blocks: every skill gets its
// own `## <skill>` section, and each pin sits inside it.
function validateRootNotice(text, skills) {
  const errors = [];
  const sections = parseRootSections(text);
  const byName = new Map();
  for (const section of sections) {
    if (byName.has(section.name)) {
      errors.push(`root NOTICE.md: duplicate "## ${section.name}" section`);
    }
    byName.set(section.name, section);
    if (UPSTREAM.test(section.name)) {
      errors.push(
        `root NOTICE.md: "## ${section.name}" is an upstream; nest it under a "## <skill>" section`,
      );
    }
    const { blocks } = parseNotice(section.text);
    for (const block of blocks) {
      errors.push(
        ...blockErrors(block, `root NOTICE.md "## ${section.name}"`, 3),
      );
    }
  }
  for (const skill of skills) {
    if (!skill.blocks.length) continue;
    const section = byName.get(skill.name);
    if (!section) {
      errors.push(`root NOTICE.md: no "## ${skill.name}" section`);
      continue;
    }
    for (const block of skill.blocks) {
      const pin = block.fields["Pinned revision"];
      if (pin && !section.text.includes(pin)) {
        errors.push(
          `root NOTICE.md: "## ${skill.name}" does not mention the ${block.heading} pin ${pin}`,
        );
      }
    }
  }
  return errors;
}

module.exports = {
  declaredLicense,
  parseNotice,
  parseRootSections,
  repoRoot,
  validateSkillNotice,
  validateRootNotice,
};

function repoRoot() {
  try {
    return execFileSync("git", ["rev-parse", "--show-toplevel"], {
      encoding: "utf8",
    }).trim();
  } catch {
    return process.cwd();
  }
}

// Reads the `license:` a skill declares in its SKILL.md frontmatter.
function declaredLicense(skillDir) {
  const skillFile = path.join(skillDir, "SKILL.md");
  if (!fs.existsSync(skillFile)) return undefined;
  const frontmatter = fs
    .readFileSync(skillFile, "utf8")
    .match(/^---\r?\n([\s\S]*?)\r?\n---/);
  const field = frontmatter && frontmatter[1].match(/^license:\s*(.+)$/m);
  if (!field) return undefined;
  return field[1].trim().replace(/^["']|["']$/g, "");
}
