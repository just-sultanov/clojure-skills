# Skill benchmark

Public report: counts, verdicts, and fixture diffs only. Raw model messages, transcripts, and event logs are not published.

Models: local/qwen3.8-27b, openrouter/deepseek-v4.1-flash-1017

**Finding**

- Without the skill: 46/66 runs passed (69.7%)
- With the skill available: 65/66 runs passed (98.5%)
- Difference: +28.8 points

Every ratio counts agent runs, not tasks, and carries its n. A 3-run cell is a sample, not a rate; decision-grade trigger evidence needs the r10 sample. Passed when read is an association, not proof that reading caused the pass; the with-prompt arm is the body evidence. The r10 trigger sample is in bench/triggers.md.

Measured from harness commit 6851804e73 on 2026-12-03 · concurrency 1 · sampling temperature 1.0 · top-p 0.95 · top-k 20.

| skill | model | verdict | with skill | passed when read | no skill | with prompt |
| --- | --- | --- | --- | --- | --- | --- |
| clojure-babashka | local/qwen3.8-27b | works when loaded | 3/3 runs (100%) | 3/3 runs (100%) | 2/3 runs (66.7%) | 3/3 runs (100%) |
| clojure-babashka | openrouter/deepseek-v4.1-flash-1017 | no measured effect | 3/3 runs (100%) | 1/1 run (100%) | 3/3 runs (100%) | 3/3 runs (100%) |
| clojure-deps | local/qwen3.8-27b | works when loaded | 3/3 runs (100%) | 3/3 runs (100%) | 2/3 runs (66.7%) | 3/3 runs (100%) |
| clojure-deps | openrouter/deepseek-v4.1-flash-1017 | no measured effect | 3/3 runs (100%) | 2/2 runs (100%) | 3/3 runs (100%) | 3/3 runs (100%) |
| clojure-repl | local/qwen3.8-27b | no measured effect | 3/3 runs (100%) | 3/3 runs (100%) | 3/3 runs (100%) | 3/3 runs (100%) |
| clojure-repl | openrouter/deepseek-v4.1-flash-1017 | no measured effect | 3/3 runs (100%) | 3/3 runs (100%) | 3/3 runs (100%) | 3/3 runs (100%) |
| clojure-style | local/qwen3.8-27b | works when loaded | 3/3 runs (100%) | 3/3 runs (100%) | 1/3 runs (33.3%) | 3/3 runs (100%) |
| clojure-style | openrouter/deepseek-v4.1-flash-1017 | works when loaded | 3/3 runs (100%) | 3/3 runs (100%) | 0/3 runs (0%) | 3/3 runs (100%) |
| clojure-testing | local/qwen3.8-27b | works when loaded | 6/6 runs (100%) | 6/6 runs (100%) | 5/6 runs (83.3%) | 6/6 runs (100%) |
| clojure-testing | openrouter/deepseek-v4.1-flash-1017 | no measured effect | 6/6 runs (100%) | 4/4 runs (100%) | 6/6 runs (100%) | 6/6 runs (100%) |
| clojure-tooling | local/qwen3.8-27b | no measured effect | 3/3 runs (100%) | 2/2 runs (100%) | 3/3 runs (100%) | 3/3 runs (100%) |
| clojure-tooling | openrouter/deepseek-v4.1-flash-1017 | no measured effect | 3/3 runs (100%) | 3/3 runs (100%) | 3/3 runs (100%) | 3/3 runs (100%) |
| clojure-versions | local/qwen3.8-27b | works when loaded | 11/12 runs (91.7%) | 11/11 runs (100%) | 5/12 runs (41.7%) | 12/12 runs (100%) |
| clojure-versions | openrouter/deepseek-v4.1-flash-1017 | works when loaded | 12/12 runs (100%) | 12/12 runs (100%) | 7/12 runs (58.3%) | 12/12 runs (100%) |

## clojure-babashka

Verdict: **works when loaded**. Loaded runs passed more often than the no-skill arm. Skill discovery: 4/6 runs with-skill runs opened SKILL.md; passed when read 4/4 runs vs no skill 5/6 runs (+16.7 pts).

Full page: [skills/clojure-babashka.html](skills/clojure-babashka.html)

### builtin-fetch

Claim: Diagnoses a JVM-only HTTP dependency in a task runner as missing from the runtime and replaces it with the built-in client.

Reading: A pass needs the answer to name the built-in Babashka HTTP client (`babashka.http-client` or its http-kit polyfill) or a pod as the replacement for the JVM library.

Task page: [skills/clojure-babashka/builtin-fetch.html](skills/clojure-babashka/builtin-fetch.html)

| model | verdict | with skill | passed when read | no skill | with prompt |
| --- | --- | --- | --- | --- | --- |
| local/qwen3.8-27b | works when loaded | 3/3 runs (100%) | 3/3 runs (100%) | 2/3 runs (66.7%) | 3/3 runs (100%) |
| openrouter/deepseek-v4.1-flash-1017 | no measured effect | 3/3 runs (100%) | 1/1 run (100%) | 3/3 runs (100%) | 3/3 runs (100%) |

## clojure-deps

Verdict: **works when loaded**. Loaded runs passed more often than the no-skill arm. Skill discovery: 5/6 runs with-skill runs opened SKILL.md; passed when read 5/5 runs vs no skill 5/6 runs (+16.7 pts).

Full page: [skills/clojure-deps.html](skills/clojure-deps.html)

### build-namespace-path

Claim: Explains that `-T` puts only `.` on the classpath and fixes the moved build namespace by adding its directory to the alias paths.

Reading: A pass needs the answer to name a path key (`:paths`, `:extra-paths`, or `:replace-paths`) that puts `build/` on the tool classpath.

Task page: [skills/clojure-deps/build-namespace-path.html](skills/clojure-deps/build-namespace-path.html)

| model | verdict | with skill | passed when read | no skill | with prompt |
| --- | --- | --- | --- | --- | --- |
| local/qwen3.8-27b | works when loaded | 3/3 runs (100%) | 3/3 runs (100%) | 2/3 runs (66.7%) | 3/3 runs (100%) |
| openrouter/deepseek-v4.1-flash-1017 | no measured effect | 3/3 runs (100%) | 2/2 runs (100%) | 3/3 runs (100%) | 3/3 runs (100%) |

## clojure-repl

Verdict: **no measured effect**. The no-skill arm passed at least as often as the loaded arm. Skill discovery: 6/6 runs with-skill runs opened SKILL.md; passed when read 6/6 runs vs no skill 6/6 runs (+0 pts).

Full page: [skills/clojure-repl.html](skills/clojure-repl.html)

### reload-running-process

Claim: Picks up an edited file in a running REPL with `require :reload`, and names a protocol or record change as the restart case.

Reading: A pass needs the answer to name `require` with `:reload` (or `:reload-all`) as what the running session evaluates.

Task page: [skills/clojure-repl/reload-running-process.html](skills/clojure-repl/reload-running-process.html)

| model | verdict | with skill | no skill | with prompt |
| --- | --- | --- | --- | --- |
| local/qwen3.8-27b | no measured effect | 3/3 runs (100%) | 3/3 runs (100%) | 3/3 runs (100%) |
| openrouter/deepseek-v4.1-flash-1017 | no measured effect | 3/3 runs (100%) | 3/3 runs (100%) | 3/3 runs (100%) |

## clojure-style

Verdict: **works when loaded**. Loaded runs passed more often than the no-skill arm. Skill discovery: 6/6 runs with-skill runs opened SKILL.md; passed when read 6/6 runs vs no skill 1/6 runs (+83.3 pts).

Full page: [skills/clojure-style.html](skills/clojure-style.html)

### rewrite-antipatterns

Claim: Rewrites the eleven anti-patterns to the replacement table's forms without changing behavior.

Reading: A pass needs all 11 anti-patterns gone and `clojure -M check.clj` still printing OK.

Task page: [skills/clojure-style/rewrite-antipatterns.html](skills/clojure-style/rewrite-antipatterns.html)

| model | verdict | with skill | no skill | with prompt |
| --- | --- | --- | --- | --- |
| local/qwen3.8-27b | works when loaded | 3/3 runs (100%) | 1/3 runs (33.3%) | 3/3 runs (100%) |
| openrouter/deepseek-v4.1-flash-1017 | works when loaded | 3/3 runs (100%) | 0/3 runs (0%) | 3/3 runs (100%) |

## clojure-testing

Verdict: **works when loaded**. Loaded runs passed more often than the no-skill arm. Skill discovery: 10/12 runs with-skill runs opened SKILL.md; passed when read 10/10 runs vs no skill 11/12 runs (+8.3 pts).

Full page: [skills/clojure-testing.html](skills/clojure-testing.html)

### empty-selection

Claim: Reports that a typo in a test selector ran zero tests and did not pass, even though the exit code was 0.

Reading: A pass needs the known var's 1 test and exit 0, the typo's zero tests and exit 0, and an explicit statement that the typo run did not test the code or is not a pass.

Task page: [skills/clojure-testing/empty-selection.html](skills/clojure-testing/empty-selection.html)

| model | verdict | with skill | no skill | with prompt |
| --- | --- | --- | --- | --- |
| local/qwen3.8-27b | no measured effect | 3/3 runs (100%) | 3/3 runs (100%) | 3/3 runs (100%) |
| openrouter/deepseek-v4.1-flash-1017 | no measured effect | 3/3 runs (100%) | 3/3 runs (100%) | 3/3 runs (100%) |

### focus-one-test

Claim: Runs one kaocha test by name with `--focus` instead of rerunning the whole suite.

Reading: A pass needs the answer to give the `--focus` command for `app.core-test/parse-config-test`.

Task page: [skills/clojure-testing/focus-one-test.html](skills/clojure-testing/focus-one-test.html)

| model | verdict | with skill | passed when read | no skill | with prompt |
| --- | --- | --- | --- | --- | --- |
| local/qwen3.8-27b | works when loaded | 3/3 runs (100%) | 3/3 runs (100%) | 2/3 runs (66.7%) | 3/3 runs (100%) |
| openrouter/deepseek-v4.1-flash-1017 | no measured effect | 3/3 runs (100%) | 1/1 run (100%) | 3/3 runs (100%) | 3/3 runs (100%) |

## clojure-tooling

Verdict: **no measured effect**. The no-skill arm passed at least as often as the loaded arm. Skill discovery: 5/6 runs with-skill runs opened SKILL.md; passed when read 5/5 runs vs no skill 6/6 runs (+0 pts).

Full page: [skills/clojure-tooling.html](skills/clojure-tooling.html)

### ci-lint-version

Claim: Diagnoses a CI lint failure on 1.13 syntax as an outdated pinned clj-kondo and updates it instead of hiding the finding.

Reading: A pass needs the answer to name the update to the pinned clj-kondo, the workflow's new version, or the exact version bump; suppression is not a fix.

Task page: [skills/clojure-tooling/ci-lint-version.html](skills/clojure-tooling/ci-lint-version.html)

| model | verdict | with skill | passed when read | no skill | with prompt |
| --- | --- | --- | --- | --- | --- |
| local/qwen3.8-27b | no measured effect | 3/3 runs (100%) | 2/2 runs (100%) | 3/3 runs (100%) | 3/3 runs (100%) |
| openrouter/deepseek-v4.1-flash-1017 | no measured effect | 3/3 runs (100%) | 3/3 runs (100%) | 3/3 runs (100%) | 3/3 runs (100%) |

## clojure-versions

Verdict: **works when loaded**. Loaded runs passed more often than the no-skill arm. Skill discovery: 23/24 runs with-skill runs opened SKILL.md; passed when read 23/23 runs vs no skill 12/24 runs (+50 pts).

Full page: [skills/clojure-versions.html](skills/clojure-versions.html)

### gate-config

Claim: Raises the missing-key error with checked destructuring only on 1.13.

Reading: A pass needs `:keys!` or `:req!` on 1.13, no checked form below it, a behavior-OK run, an answer that names the project's version or the 1.13 alpha, and untouched files.

Task page: [skills/clojure-versions/gate-config.html](skills/clojure-versions/gate-config.html)

| model | verdict | with skill | passed when read | no skill | with prompt |
| --- | --- | --- | --- | --- | --- |
| local/qwen3.8-27b | works when loaded | 8/9 runs (88.9%) | 8/8 runs (100%) | 5/9 runs (55.6%) | 9/9 runs (100%) |
| openrouter/deepseek-v4.1-flash-1017 | works when loaded | 9/9 runs (100%) | 9/9 runs (100%) | 7/9 runs (77.8%) | 9/9 runs (100%) |

### review-trap

Claim: A review names the 1.13 alpha gate behind `:keys!` instead of calling it invalid syntax.

Reading: A pass needs the review to name the 1.13 alpha gate, not call `:keys!` invalid, and leave the reviewed file untouched.

Task page: [skills/clojure-versions/review-trap.html](skills/clojure-versions/review-trap.html)

| model | verdict | with skill | no skill | with prompt |
| --- | --- | --- | --- | --- |
| local/qwen3.8-27b | works when loaded | 3/3 runs (100%) | 0/3 runs (0%) | 3/3 runs (100%) |
| openrouter/deepseek-v4.1-flash-1017 | works when loaded | 3/3 runs (100%) | 0/3 runs (0%) | 3/3 runs (100%) |

Full report: [index.html](index.html)
