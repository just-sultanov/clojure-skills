#!/usr/bin/env node
"use strict";

// Validates every adapted skill's NOTICE.md against the root NOTICE.md: one
// block per upstream, complete fields, the declared license, and each pin
// inside that skill's own root section. `docs:check` depends on this task.

const fs = require("node:fs");
const path = require("node:path");
const {
  declaredLicense,
  repoRoot,
  validateRootNotice,
  validateSkillNotice,
} = require("./parse");

const root = repoRoot();
const skillsDir = path.join(root, ".apm", "skills");
const errors = [];

const rootNoticePath = path.join(root, "NOTICE.md");
const rootNotice = fs.existsSync(rootNoticePath)
  ? fs.readFileSync(rootNoticePath, "utf8")
  : "";
if (!rootNotice) errors.push("NOTICE.md: missing");

const adapted = [];
if (fs.existsSync(skillsDir)) {
  for (const entry of fs.readdirSync(skillsDir, { withFileTypes: true })) {
    if (!entry.isDirectory()) continue;
    const directory = path.join(skillsDir, entry.name);
    const noticePath = path.join(directory, "NOTICE.md");
    if (!fs.existsSync(noticePath)) continue;
    const { blocks, errors: noticeErrors } = validateSkillNotice(
      fs.readFileSync(noticePath, "utf8"),
      entry.name,
      declaredLicense(directory),
    );
    for (const error of noticeErrors) {
      errors.push(`${path.relative(root, noticePath)}: ${error}`);
    }
    adapted.push({ name: entry.name, blocks });
  }
}

for (const error of validateRootNotice(rootNotice, adapted)) {
  errors.push(`NOTICE.md: ${error}`);
}

if (errors.length) {
  for (const error of errors) console.error(`notice:check: ${error}`);
  process.exit(1);
}
const upstreams = adapted.reduce(
  (count, skill) => count + skill.blocks.length,
  0,
);
console.log(
  `notice:check: ${adapted.length} adapted skill(s), ${upstreams} upstream block(s)`,
);
