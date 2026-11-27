"use strict";

const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const test = require("node:test");
const {
  parseNotice,
  validateSkillNotice,
  validateRootNotice,
} = require("./parse");

const fixtures = path.join(__dirname, "fixtures", "two-pins");
const read = (name) => fs.readFileSync(path.join(fixtures, name), "utf8");

const notice = read("NOTICE.md");
const rootNotice = read("root-NOTICE.md");

test("parses one block per adapted upstream", () => {
  const { blocks } = parseNotice(notice);
  assert.deepEqual(
    blocks.map((block) => block.heading),
    ["clojure/clojure-site", "clojure/clojure"],
  );
  assert.equal(blocks[0].fields.Author, "Rich Hickey and contributors");
  assert.equal(blocks[1].fields.License, "EPL-1.0");
  assert.match(
    blocks[1].fields["Pinned revision"],
    /^2222{1}.*\(2026-11-18\)$/,
  );
});

test("a two-pin skill NOTICE.md and its root section pass", () => {
  const { blocks, errors } = validateSkillNotice(
    notice,
    "clojure-versions",
    "EPL-1.0",
  );
  assert.deepEqual(errors, []);
  assert.deepEqual(
    validateRootNotice(rootNotice, [{ name: "clojure-versions", blocks }]),
    [],
  );
});

test("the declared license must equal the upstream licenses", () => {
  assert.ok(
    validateSkillNotice(
      notice,
      "clojure-versions",
      "EPL-1.0 AND MIT",
    ).errors.some((error) =>
      error.includes("must equal the upstream licenses"),
    ),
  );
  assert.ok(
    validateSkillNotice(notice, "clojure-versions").errors.some((error) =>
      error.includes('needs a "license:" line'),
    ),
  );
});

test("a pin outside the skill's root section fails", () => {
  const { blocks } = validateSkillNotice(notice, "clojure-versions");
  const moved = rootNotice.replace(
    "1111111111111111111111111111111111111111",
    "3333333333333333333333333333333333333333",
  );
  const errors = validateRootNotice(moved, [
    { name: "clojure-versions", blocks },
  ]);
  assert.ok(
    errors.some((error) =>
      error.includes("does not mention the clojure/clojure-site pin"),
    ),
  );
});

test("a missing root section fails", () => {
  const { blocks } = validateSkillNotice(notice, "clojure-versions");
  const errors = validateRootNotice("# NOTICE\n", [
    { name: "clojure-versions", blocks },
  ]);
  assert.ok(
    errors.includes('root NOTICE.md: no "## clojure-versions" section'),
  );
});

test("each field is required", () => {
  const broken = notice.replace("- Author: Rich Hickey and contributors\n", "");
  const { errors } = validateSkillNotice(broken, "clojure-versions");
  assert.ok(errors.some((error) => error.includes('missing "- Author:"')));
});

test("the pin needs a full sha and a calendar date", () => {
  const broken = notice.replace(
    "2222222222222222222222222222222222222222 (2026-11-18)",
    "2222abc (2026-02-30)",
  );
  const { errors } = validateSkillNotice(broken, "clojure-versions");
  assert.ok(
    errors.some((error) =>
      error.includes(
        'expected "- Pinned revision: <40-hex sha> (<YYYY-MM-DD>)"',
      ),
    ),
  );
});

test("the heading and the Upstream field must agree", () => {
  const broken = notice.replace(
    "- Upstream: clojure/clojure\n",
    "- Upstream: clojure/clojure-site\n",
  );
  const { errors } = validateSkillNotice(broken, "clojure-versions");
  assert.ok(errors.some((error) => error.includes("must match the heading")));
});

test("a duplicate upstream fails", () => {
  const broken = notice.replace(
    "## clojure/clojure\n",
    "## clojure/clojure-site\n",
  );
  const { errors } = validateSkillNotice(broken, "clojure-versions");
  assert.ok(errors.some((error) => error.includes("duplicate block")));
});

test("skill blocks sit at level 2, root blocks at level 3", () => {
  const nested = notice.replace(
    "## clojure/clojure\n",
    "### clojure/clojure\n",
  );
  const { errors } = validateSkillNotice(nested, "clojure-versions");
  assert.ok(errors.some((error) => error.includes("level-2 heading")));

  const flat = rootNotice.replace(
    "### clojure/clojure\n",
    "## clojure/clojure\n",
  );
  const { blocks } = validateSkillNotice(notice, "clojure-versions");
  assert.ok(
    validateRootNotice(flat, [{ name: "clojure-versions", blocks }]).some(
      (error) => error.includes("is an upstream"),
    ),
  );
});
