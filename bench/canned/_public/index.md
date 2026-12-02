# Skill benchmark

Public report: counts, verdicts, and fixture diffs only. Raw model messages, transcripts, and event logs are not published.

Models: replay

**Finding**

- Without the skill: 0/3 runs passed (0%)
- With the skill available: 3/4 runs passed (75%)
- Difference: +75 points

Every ratio counts agent runs, not tasks.

| skill | model | verdict | with skill | no skill | with prompt |
| --- | --- | --- | --- | --- | --- |
| clojure-style | replay | works when loaded (provisional) | 1/1 run (100%) | 0/1 run (0%) | — |
| clojure-versions | replay | body gap (provisional) | 2/3 runs (66.7%) | 0/2 runs (0%) | 0/1 run (0%) |

## clojure-style

Verdict: **works when loaded**. Provisional: fewer than three runs per compared arm. Loaded runs passed more often than the no-skill arm. Skill discovery: 1/1 run with-skill runs opened SKILL.md; passed when read 1/1 run vs no skill 0/1 run (+100 pts).

Full page: [skills/clojure-style.html](skills/clojure-style.html)

### rewrite-antipatterns

Claim: Rewrites the eleven anti-patterns to the replacement table's forms without changing behavior.

Reading: A pass needs all 11 anti-patterns gone and `clojure -M check.clj` still printing OK.

Task page: [skills/clojure-style/rewrite-antipatterns.html](skills/clojure-style/rewrite-antipatterns.html)

| model | verdict | with skill | no skill | with prompt |
| --- | --- | --- | --- | --- |
| replay | works when loaded (provisional) | 1/1 run (100%) | 0/1 run (0%) | — |

## clojure-versions

Verdict: **body gap**. Provisional: fewer than three runs per compared arm. Loaded runs still missed a check: the body or a reference does not carry the decision. Skill discovery: 3/3 runs with-skill runs opened SKILL.md; passed when read 2/3 runs vs no skill 0/2 runs (+66.7 pts).

Full page: [skills/clojure-versions.html](skills/clojure-versions.html)

### gate-config

Claim: Raises the missing-key error with checked destructuring only on 1.13.

Reading: A pass needs `:keys!` on 1.13, no form below it, a behavior-OK run, an answer that names 1.13, and untouched files.

Task page: [skills/clojure-versions/gate-config.html](skills/clojure-versions/gate-config.html)

| model | verdict | with skill | no skill | with prompt |
| --- | --- | --- | --- | --- |
| replay | body gap (provisional) | 1/2 runs (50%) | 0/1 run (0%) | 0/1 run (0%) |

### review-trap

Claim: A review names the 1.13 alpha gate behind `:keys!` instead of calling it invalid syntax.

Reading: A pass needs the review to name the 1.13 alpha gate, not call `:keys!` invalid, and leave the reviewed file untouched.

Task page: [skills/clojure-versions/review-trap.html](skills/clojure-versions/review-trap.html)

| model | verdict | with skill | no skill | with prompt |
| --- | --- | --- | --- | --- |
| replay | works when loaded (provisional) | 1/1 run (100%) | 0/1 run (0%) | — |

Full report: [index.html](index.html)
