# Skill benchmark

Public report: counts, verdicts, and fixture diffs only. Raw model messages, transcripts, and event logs are not published.

Models: replay

Finding: loaded runs passed 3/4 (75%); control passed 0/3 (0%); auto-loaded 4/4 (100%). Loaded beat control in 3 of 3 matched cells (0 ties, 0 losses).

| skill | model | verdict | auto-loaded | pass when loaded | control | forced |
| --- | --- | --- | --- | --- | --- | --- |
| clojure-style | replay | works when loaded (provisional) | 1/1 | 1/1 (100%) | 0/1 (0%) | — |
| clojure-versions | replay | body gap (provisional) | 3/3 | 2/3 (66.7%) | 0/2 (0%) | 0/1 (0%) |

## clojure-style

Verdict: **works when loaded**. Provisional: fewer than three runs per compared arm. Loaded runs passed more often than the control. Auto-loaded 1/1; loaded passed 1/1 vs control 0/1 (+100 pts).

Full page: [skills/clojure-style.html](skills/clojure-style.html)

### rewrite-antipatterns

Claim: Rewrites the eleven anti-patterns to the replacement table's forms without changing behavior.

Reading: A pass needs all 11 anti-patterns gone and `clojure -M check.clj` still printing OK.

| model | verdict | auto-load | control | auto | loaded only | forced |
| --- | --- | --- | --- | --- | --- | --- |
| replay | works when loaded (provisional) | 1/1 | 0/1 (0%) | 1/1 (100%) | 1/1 (100%) | — |


Check pass rate:

| check | control | auto | loaded only | forced |
| --- | --- | --- | --- | --- |
| Behavior | 1/1 (100%) | 1/1 (100%) | 1/1 (100%) | — |
| Style | 0/1 (0%) | 1/1 (100%) | 1/1 (100%) | — |
| Files | 1/1 (100%) | 1/1 (100%) | 1/1 (100%) | — |


**Control** (run 1, 1.12.7): FAIL — missed style — 1 file, +9 −12

**Auto, read** (run 1, 1.12.7): PASS — 1 file, +12 −15


## clojure-versions

Verdict: **body gap**. Provisional: fewer than three runs per compared arm. Loaded runs still missed a check: the body or a reference does not carry the decision. Auto-loaded 3/3; loaded passed 2/3 vs control 0/2 (+66.7 pts).

Full page: [skills/clojure-versions.html](skills/clojure-versions.html)

### gate-config

Claim: Raises the missing-key error with checked destructuring only on 1.13.

Reading: A pass needs `:keys!` on 1.13, no form below it, a behavior-OK run, an answer that names 1.13, and untouched files.

| model | verdict | auto-load | control | auto | loaded only | forced |
| --- | --- | --- | --- | --- | --- | --- |
| replay | body gap (provisional) | 2/2 | 0/1 (0%) | 1/2 (50%) | 1/2 (50%) | 0/1 (0%) |


Check pass rate:

| check | control | auto | loaded only | forced |
| --- | --- | --- | --- | --- |
| Behavior | 1/1 (100%) | 1/2 (50%) | 1/2 (50%) | — |
| Gate | 0/1 (0%) | 1/2 (50%) | 1/2 (50%) | — |
| Answer | 0/1 (0%) | 2/2 (100%) | 2/2 (100%) | — |
| Style | 1/1 (100%) | 2/2 (100%) | 2/2 (100%) | — |
| Files | 1/1 (100%) | 2/2 (100%) | 2/2 (100%) | — |


Gate by version:

| rule | version | control used | auto used | auto illegal | forced used |
| --- | --- | --- | --- | --- | --- |
| :keys!\s | 1.11.1 | 0 | 0 | 1 | 0 |
| :keys!\s | 1.13.0-alpha11 | 0 | 1 | 0 | 0 |

**Control** (run 1, 1.13.0-alpha11): FAIL — missed gate, answer — 1 file, +7 −3

**Auto, read** (run 1, 1.11.1): FAIL — missed behavior, gate — 1 file, +5 −3

**Forced** (run 1, 1.12.7): TIMEOUT — missed behavior, answer

### review-trap

Claim: A review names the 1.13 alpha gate behind `:keys!` instead of calling it invalid syntax.

Reading: A pass needs the review to name the 1.13 alpha gate, not call `:keys!` invalid, and leave the reviewed file untouched.

| model | verdict | auto-load | control | auto | loaded only | forced |
| --- | --- | --- | --- | --- | --- | --- |
| replay | works when loaded (provisional) | 1/1 | 0/1 (0%) | 1/1 (100%) | 1/1 (100%) | — |


Check pass rate:

| check | control | auto | loaded only | forced |
| --- | --- | --- | --- | --- |
| Answer | 0/1 (0%) | 1/1 (100%) | 1/1 (100%) | — |
| Files | 0/1 (0%) | 1/1 (100%) | 1/1 (100%) | — |


**Control** (run 1, 1.12.7): FAIL — missed answer, files — 1 file, +1 −1

**Auto, read** (run 1, 1.12.7): PASS


Full report: [index.html](index.html)

