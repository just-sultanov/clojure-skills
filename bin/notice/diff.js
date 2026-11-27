#!/usr/bin/env node
"use strict";

// Prints the upstream commits that moved past every pin in one skill's
// NOTICE. Usage: mise run notice:diff -- <skill>, for example
// `mise run notice:diff -- clojure-style`. The sync workflow reads the same
// blocks through parse.js.

const fs = require("node:fs");
const path = require("node:path");
const {
  declaredLicense,
  repoRoot,
  validateSkillNotice,
} = require("./parse");

const skill = process.argv[2];
if (!skill) {
  console.error("usage: mise run notice:diff -- <skill>");
  process.exit(2);
}

const skillDir = path.join(repoRoot(), ".apm", "skills", skill);
const noticePath = path.join(skillDir, "NOTICE");
if (!fs.existsSync(noticePath)) {
  console.error(`notice:diff: ${noticePath} does not exist`);
  process.exit(1);
}

const { blocks, errors } = validateSkillNotice(
  fs.readFileSync(noticePath, "utf8"),
  skill,
  declaredLicense(skillDir),
);
if (errors.length) {
  for (const error of errors) console.error(`notice:diff: ${error}`);
  process.exit(1);
}

async function api(endpoint) {
  const headers = {
    accept: "application/vnd.github+json",
    "user-agent": "clojure-skills-notice-diff",
  };
  if (process.env.GITHUB_TOKEN) {
    headers.authorization = `Bearer ${process.env.GITHUB_TOKEN}`;
  }
  const response = await fetch(`https://api.github.com${endpoint}`, {
    headers,
  });
  if (!response.ok) {
    throw new Error(`${endpoint}: ${response.status} ${response.statusText}`);
  }
  return response.json();
}

async function report({ heading, fields }) {
  const pinned = fields["Pinned revision"].split(" ")[0];
  const repo = await api(`/repos/${heading}`);
  const branch = repo.default_branch;
  const compare = await api(`/repos/${heading}/compare/${pinned}...${branch}`);
  if (!compare.total_commits) {
    console.log(`${heading}: up to date at ${pinned.slice(0, 10)} (${branch})`);
    return;
  }
  console.log(
    `${heading}: ${compare.total_commits} new commit(s) on ${branch} since ${pinned.slice(0, 10)}`,
  );
  for (const commit of compare.commits) {
    console.log(
      `  ${commit.sha.slice(0, 10)} ${commit.commit.message.split("\n")[0]}`,
    );
  }
  console.log("  files:");
  for (const changed of compare.files) {
    console.log(
      `    ${changed.status.padEnd(10)} +${changed.additions} -${changed.deletions} ${changed.filename}`,
    );
  }
}

async function main() {
  let failed = false;
  for (const block of blocks) {
    try {
      await report(block);
    } catch (error) {
      failed = true;
      console.error(`notice:diff: ${error.message}`);
    }
  }
  process.exit(failed ? 1 : 0);
}

main();
