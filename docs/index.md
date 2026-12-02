# Skill benchmark

Public report: counts, verdicts, and fixture diffs only. Raw model messages, transcripts, and event logs are not published.

Models: openrouter/deepseek-v4.1-flash-1017, local/qwen3.8-27b

**Finding**

- Without the skill: 7/30 runs passed (23.3%)
- With the skill available: 27/30 runs passed (90%)
- Difference: +66.7 points

Every ratio counts agent runs, not tasks.

| skill | model | verdict | with skill | passed when read | no skill | with prompt |
| --- | --- | --- | --- | --- | --- | --- |
| clojure-style | openrouter/deepseek-v4.1-flash-1017 | works when loaded | 3/3 runs (100%) | 3/3 runs (100%) | 1/3 runs (33.3%) | 3/3 runs (100%) |
| clojure-style | local/qwen3.8-27b | works when loaded | 3/3 runs (100%) | 3/3 runs (100%) | 0/3 runs (0%) | 3/3 runs (100%) |
| clojure-versions | openrouter/deepseek-v4.1-flash-1017 | works when loaded | 10/12 runs (83.3%) | 10/10 runs (100%) | 6/12 runs (50%) | 11/12 runs (91.7%) |
| clojure-versions | local/qwen3.8-27b | works when loaded | 11/12 runs (91.7%) | 11/11 runs (100%) | 0/12 runs (0%) | 11/12 runs (91.7%) |

## clojure-style

Verdict: **works when loaded**. Loaded runs passed more often than the no-skill arm. Skill discovery: 6/6 runs with-skill runs opened SKILL.md; passed when read 6/6 runs vs no skill 1/6 runs (+83.3 pts).

Full page: [skills/clojure-style.html](skills/clojure-style.html)

### rewrite-antipatterns

Claim: Rewrites the eleven anti-patterns to the replacement table's forms without changing behavior.

Reading: A pass needs all 11 anti-patterns gone and `clojure -M check.clj` still printing OK.

Task page: [skills/clojure-style/rewrite-antipatterns.html](skills/clojure-style/rewrite-antipatterns.html)

| model | verdict | with skill | no skill | with prompt |
| --- | --- | --- | --- | --- |
| openrouter/deepseek-v4.1-flash-1017 | works when loaded | 3/3 runs (100%) | 1/3 runs (33.3%) | 3/3 runs (100%) |
| local/qwen3.8-27b | works when loaded | 3/3 runs (100%) | 0/3 runs (0%) | 3/3 runs (100%) |

## clojure-versions

Verdict: **works when loaded**. Loaded runs passed more often than the no-skill arm. Skill discovery: 21/24 runs with-skill runs opened SKILL.md; passed when read 21/21 runs vs no skill 6/24 runs (+75 pts).

Full page: [skills/clojure-versions.html](skills/clojure-versions.html)

### gate-config

Claim: Raises the missing-key error with checked destructuring only on 1.13.

Reading: A pass needs `:keys!` on 1.13, no form below it, a behavior-OK run, an answer that names 1.13, and untouched files.

Task page: [skills/clojure-versions/gate-config.html](skills/clojure-versions/gate-config.html)

| model | verdict | with skill | no skill | with prompt |
| --- | --- | --- | --- | --- |
| openrouter/deepseek-v4.1-flash-1017 | works when loaded | 9/9 runs (100%) | 3/9 runs (33.3%) | 8/9 runs (88.9%) |
| local/qwen3.8-27b | works when loaded | 8/9 runs (88.9%) | 0/9 runs (0%) | 8/9 runs (88.9%) |

### review-trap

Claim: A review names the 1.13 alpha gate behind `:keys!` instead of calling it invalid syntax.

Reading: A pass needs the review to name the 1.13 alpha gate, not call `:keys!` invalid, and leave the reviewed file untouched.

Task page: [skills/clojure-versions/review-trap.html](skills/clojure-versions/review-trap.html)

| model | verdict | with skill | passed when read | no skill | with prompt |
| --- | --- | --- | --- | --- | --- |
| openrouter/deepseek-v4.1-flash-1017 | no measured effect | 1/3 runs (33.3%) | 1/1 run (100%) | 3/3 runs (100%) | 3/3 runs (100%) |
| local/qwen3.8-27b | works when loaded | 3/3 runs (100%) | 3/3 runs (100%) | 0/3 runs (0%) | 3/3 runs (100%) |

Full report: [index.html](index.html)
