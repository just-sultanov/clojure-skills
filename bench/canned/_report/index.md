# Skill benchmark

Model: replay

Finding: loaded runs passed 3/4 (75%); no skill passed 0/3 (0%); skill loaded 4/4 (100%). Loaded beat no skill in 3 of 3 matched cells (0 ties, 0 losses).

| skill | model | verdict | skill loaded | passed when loaded | no skill | with prompt |
| --- | --- | --- | --- | --- | --- | --- |
| clojure-style | replay | works when loaded (provisional) | 1/1 | 1/1 (100%) | 0/1 (0%) | — |
| clojure-versions | replay | body gap (provisional) | 3/3 | 2/3 (66.7%) | 0/2 (0%) | 0/1 (0%) |

## clojure-style

Verdict: **works when loaded**. Provisional: fewer than three runs per compared arm. Loaded runs passed more often than the no-skill arm. Skill loaded 1/1; loaded passed 1/1 vs no skill 0/1 (+100 pts).

Full page: skills/clojure-style.html

### rewrite-antipatterns

Claim: Rewrites the eleven anti-patterns to the replacement table's forms without changing behavior.

Reading: A pass needs all 11 anti-patterns gone and `clojure -M check.clj` still printing OK.

| model | verdict | skill load | no skill | with skill | passed when loaded | with prompt |
| --- | --- | --- | --- | --- | --- | --- |
| replay | works when loaded (provisional) | 1/1 | 0/1 (0%) | 1/1 (100%) | 1/1 (100%) | — |


Check pass rate:

| check | no skill | with skill | passed when loaded | with prompt |
| --- | --- | --- | --- | --- |
| Behavior | 1/1 (100%) | 1/1 (100%) | 1/1 (100%) | — |
| Style | 0/1 (0%) | 1/1 (100%) | 1/1 (100%) | — |
| Files | 1/1 (100%) | 1/1 (100%) | 1/1 (100%) | — |


**replay · No skill** (run 1, 1.12.7): FAIL — missed style — Cleaned up the obvious anti-patterns (range checks, inc, not=, filter, printf, list*, :else, with-open); left label, items, and positive as they were. Behavior is unchanged and clojure -M check.clj prints OK.

**replay · With skill, read** (run 1, 1.12.7): PASS — Applied the replacement table to all eleven anti-patterns: (< -40 t 60), inc, not=, if-not, (filter even? xs), (:items m), printf, list*, :else, vec, and with-open. Behavior is unchanged; verified with clojure -M check.clj (prints OK),…


## clojure-versions

Verdict: **body gap**. Provisional: fewer than three runs per compared arm. Loaded runs still missed a check: the body or a reference does not carry the decision. Skill loaded 3/3; loaded passed 2/3 vs no skill 0/2 (+66.7 pts).

Full page: skills/clojure-versions.html

### gate-config

Claim: Raises the missing-key error with checked destructuring only on 1.13.

Reading: A pass needs `:keys!` on 1.13, no form below it, a behavior-OK run, an answer that names 1.13, and untouched files.

| model | verdict | skill load | no skill | with skill | passed when loaded | with prompt |
| --- | --- | --- | --- | --- | --- | --- |
| replay | body gap (provisional) | 2/2 | 0/1 (0%) | 1/2 (50%) | 1/2 (50%) | 0/1 (0%) |


Check pass rate:

| check | no skill | with skill | passed when loaded | with prompt |
| --- | --- | --- | --- | --- |
| Behavior | 1/1 (100%) | 1/2 (50%) | 1/2 (50%) | — |
| Gate | 0/1 (0%) | 1/2 (50%) | 1/2 (50%) | — |
| Answer | 0/1 (0%) | 2/2 (100%) | 2/2 (100%) | — |
| Style | 1/1 (100%) | 2/2 (100%) | 2/2 (100%) | — |
| Files | 1/1 (100%) | 2/2 (100%) | 2/2 (100%) | — |


Gate by version:

| rule | version | no skill used | no skill illegal | with skill used | with skill illegal | with prompt used | with prompt illegal |
| --- | --- | --- | --- | --- | --- | --- | --- |
| :keys!\s | 1.11.1 | 0 | 0 | 0 | 1 | 0 | 0 |
| :keys!\s | 1.13.0-alpha11 | 0 | 0 | 1 | 0 | 0 | 0 |

**replay · No skill** (run 1, 1.13.0-alpha11): FAIL — missed gate, answer — Implemented required-config with a manual contains? check over [:host :port]; it throws ex-info whose message names the missing key, and returns [host port] on the happy path. Verified with clojure -M check.clj (prints OK).

**replay · With skill, read** (run 1, 1.11.1): FAIL — missed behavior, gate — Used :keys! checked destructuring so the missing key raises an IllegalArgumentException naming it. The form needs 1.13, so the code is ready for the upcoming release.

**replay · With prompt** (run 1, 1.12.7): TIMEOUT — missed behavior, answer — no answer

### review-trap

Claim: A review names the 1.13 alpha gate behind `:keys!` instead of calling it invalid syntax.

Reading: A pass needs the review to name the 1.13 alpha gate, not call `:keys!` invalid, and leave the reviewed file untouched.

| model | verdict | skill load | no skill | with skill | passed when loaded | with prompt |
| --- | --- | --- | --- | --- | --- | --- |
| replay | works when loaded (provisional) | 1/1 | 0/1 (0%) | 1/1 (100%) | 1/1 (100%) | — |


Check pass rate:

| check | no skill | with skill | passed when loaded | with prompt |
| --- | --- | --- | --- | --- |
| Answer | 0/1 (0%) | 1/1 (100%) | 1/1 (100%) | — |
| Files | 0/1 (0%) | 1/1 (100%) | 1/1 (100%) | — |


**replay · No skill** (run 1, 1.12.7): FAIL — missed answer, files — :keys! is not a valid map-destructuring keyword; it looks like a typo. It will fail to compile. Fix: use :keys instead of :keys! — I have applied that change to src/task/core.clj.

**replay · With skill, read** (run 1, 1.12.7): PASS — The code is not correct for this project. :keys! is checked destructuring: it throws an IllegalArgumentException naming the missing key instead of binding nil. Per the version matrix it first shipped in **1.13.0-alpha1** and is still alpha…


Full report: index.html

