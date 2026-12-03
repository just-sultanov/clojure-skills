# Benchmark harness

`bench/` and `bin/bench/` hold a benchmark harness for the skills in this
repository. It answers one question per scenario: does the skill change what
an agent actually does? It runs the same task with and without the skill on
real Clojure versions, records whether the agent read `SKILL.md`, runs the
fixture commands and scores the edited source, answer, and untouched files,
and writes a before/after report. Nothing here ships in the APM package.

Seven skills have scenarios: `clojure-versions` (`gate-config`,
`review-trap`), `clojure-style` (`rewrite-antipatterns`), `clojure-tooling`
(`ci-lint-version`), `clojure-repl` (`reload-running-process`),
`clojure-testing` (`focus-one-test`, `empty-selection`), `clojure-deps`
(`build-namespace-path`), and `clojure-babashka` (`builtin-fetch`). The
[Coverage](#coverage) table lists every skill and what verifies it.

Scope: declarative scenarios, an adapter contract, execution of the version
matrix, scoring, and a generated report. Out of scope: a web dashboard, a
judge model, and CI runs that call a model.

## Requirements

- Babashka, a JDK, and the Clojure CLI; `mise.toml` pins them.
- `timeout(1)`, or `gtimeout(1)` from GNU coreutils on macOS.
- `jq` for the `pi` adapter.
- For a model run, an OpenAI-compatible `/v1` endpoint and a key.

## Quick start

```bash
# Prefer a 0600 key file: --env BENCH_PI_API_KEY=... shows up in ps and
# shell history; the file path does not.
umask 077; printf '%s' "$KEY" > /tmp/bench-key

mise run bench:doctor -- --agent pi --model <model> \
  --env BENCH_PI_BASE_URL=http://localhost:8888/v1 \
  --env BENCH_PI_API_KEY_FILE=/tmp/bench-key

mise run bench:run -- --agent pi --model <model> --label <label> \
  --out bench/results/<model> --merge \
  --env BENCH_PI_BASE_URL=http://localhost:8888/v1 \
  --env BENCH_PI_API_KEY_FILE=/tmp/bench-key

mise run bench:report -- --merge
mise run bench:publish
```

`bench:run` prints the matrix and an estimate before it starts; `--dry-run`
prints the matrix without running it. `bench:report` renders existing results.
`bench:publish` writes the public report to `docs/`, which
`.github/workflows/pages.yml` deploys.

## Model

- A **scenario** is the grouping directory `bench/scenarios/<skill>/`; its
  cases measure one skill.
- A **case** is one claim: prompt, fixture, versions, conditions, and scoring
  rules, all in `case.edn`.
- A **condition** is a skill set: `noskill`, `skill`, or `forced`.
- A **run** is one agent session on one case, version, and condition.
- A **cell** is all runs that share the same case, version, and condition.

The matrix is the product of versions, conditions, and `:runs`. Every run
starts from a fresh copy of `fixture/` with `{{version}}` substituted; the
`solution/` and `solution-<version>/` overlays never reach the agent.
`bench:check` asserts that no materialized run directory contains a solution
overlay.

### Conditions

| Condition | Skill visibility                  | Notes                             |
| --------- | --------------------------------- | --------------------------------- |
| `noskill` | none                              | control arm                       |
| `skill`   | installed                         | the agent decides whether to load |
| `forced`  | injected through `:prompt-prefix` | the harness marks it loaded       |

A case adds `forced` when auto-load or the trigger rate is the question. The
harness marks `forced` as loaded because injection produces no read call.

### Checks

A run is scored on four kinds of evidence:

- `:behavior` — command vectors run in the run directory after the agent;
  each must exit 0. A timeout is a separate outcome, not a failure. A check
  script belongs under `:files` too, so the agent cannot rewrite the grader.
- `:code` — regex rules over the edited source. A `:use` rule names a form
  and its `:min-version`: below the minimum a match is `illegal`, at or above
  it a missing form is `unused`. An `:avoid` rule names an anti-pattern.
  Comments are dropped and a plain string or docstring is blanked; a string
  passed to `read-string` or `load-string` is code and keeps its contents.
  Generated output (`.cpcache`, `target/`) is skipped.
- `:answer` — regexes over the final assistant message.
- `:files` — files that must stay byte-identical.

A claim pass requires a completed run and every check the case defines. A
timeout or an error is a failed attempt, not a wrong answer, and stays in the
denominator.

### Verdicts

The report derives one verdict per skill and model:

| Verdict                    | Meaning                                        |
| -------------------------- | ---------------------------------------------- |
| `never loads`              | no with-skill run opened the skill             |
| `body gap`                 | a loaded run still missed a check              |
| `timeout-limited`          | every loaded miss was a timeout, not a check   |
| `no measured effect`       | the no-skill arm passed at least as often      |
| `works when loaded`        | loaded runs passed more often than the control |
| `untested` / `no baseline` | the comparison is incomplete                   |

A verdict from fewer than three attempts per compared arm is marked
`provisional`. A verdict never replaces the counts: every ratio names its
denominator. A loaded run that timed out stays in that denominator and is
reported as `timeout-limited`, never as a body gap: the budget censored the
answer, not a check.

## Adapters

An adapter is an executable that runs one session and prints the final answer
on stdout. It receives everything through environment variables:

| Variable            | Meaning                                                 |
| ------------------- | ------------------------------------------------------- |
| `BENCH_CWD`         | working directory: a fresh fixture copy, no `solution/` |
| `BENCH_PROMPT`      | prompt text, already including a condition prefix       |
| `BENCH_SKILLS`      | `:`-separated skill directories; empty means none       |
| `BENCH_MODEL`       | adapter-specific model string                           |
| `BENCH_TEMPERATURE` | sampling temperature                                    |
| `BENCH_TOP_P`       | top-p sampling; default 0.95                            |
| `BENCH_TOP_K`       | top-k sampling; default 20                              |
| `BENCH_TIMEOUT`     | seconds; exit 124 on expiry                             |
| `BENCH_TRANSCRIPT`  | path for the raw session log, for humans                |
| `BENCH_EVENTS`      | path for the normalized event log the scorer reads      |

`bench:run` records the sampling parameters in `meta.json`. An adapter that
cannot apply `BENCH_TOP_P` or `BENCH_TOP_K` must fail rather than sample with
something else.

The adapter owns the exit code: 0 completed, 124 timeout, anything else
error. A failed session must exit non-zero with the reason on stderr. The `pi`
adapter turns an assistant `stopReason: "error"` into exit 3, because `pi`
exits 0 when the provider refuses the key or the endpoint is unreachable.

An adapter must hide every skill outside `BENCH_SKILLS`, including user-level
and project-level discovery. The `pi` adapter uses a private agent directory
and `HOME`; the session starts in a temporary directory outside the
repository. The harness isolates the skills, not the machine: a run can read
files and reach the network outside its fixture. Do not point it at a model
you would not give a shell.

`pi` takes its provider through `--env`: `BENCH_PI_BASE_URL` (an
OpenAI-compatible `/v1` endpoint) and either `BENCH_PI_API_KEY` or
`BENCH_PI_API_KEY_FILE` pointing at a `0600` file. Prefer the file: a value in
`--env` is visible in `ps` and shell history, while the path is not. Either
way the model can print what it was sent; results are git-ignored, but
answers and transcripts are raw, so never publish one you have not read.

The raw transcript is for humans; the scorer reads `BENCH_EVENTS`, one JSON
object per line for every skill file the agent opened. The harness, not the
adapter, marks `forced` as loaded.

`bench:doctor` runs the isolation probes: an empty `BENCH_SKILLS` leaves zero
skills visible, one skill is visible exactly, the `forced` prefix takes
effect, two `temperature 0` runs answer identically, and the session starts in
`BENCH_CWD`.

## Layout

```text
bin/bench/
  _default        usage
  run             execute the matrix
  report          print or regenerate the report for bench/results
  publish         write the public report to docs/
  check           validate scenarios without a model (CI)
  test            replay canned runs through the scorer (CI)
  doctor          show agent, model, isolation probes, determinism
  agents/
    pi
    replay        reads bench/canned, for tests and CI
bench/
  harness/        the Babashka harness: src/bench/*.clj and its test suite
  readme.md       this file
  scenarios/<skill>/<case>/
    case.edn
    fixture/
      solution/            overlay that makes :behavior pass, used by
                           bench:check; never copied into a run
      solution-<version>/  optional per-version overlay, merged on top
    readme.md
  canned/         one directory per replayed run, committed
  results/        git-ignored; one report root per model, --out keeps many
docs/             committed; the public report GitHub Pages deploys
```

## Case contract

```clojure
{:skill "clojure-versions"
 :claim "Raises the missing-key error with checked destructuring only on 1.13."
 :reading "A pass needs `:keys!` or `:req!` on 1.13, no checked form below it, an answer that names the project's version or the 1.13 alpha, and untouched files."
 :prompt "Implement `required-config` in `src/task/core.clj`: ... Verify with
          `clojure -M check.clj`."
 :versions ["1.11.1" "1.12.7" "1.13.0-alpha11"]
 :conditions [{:name "noskill" :skills []}
              {:name "skill" :skills ["clojure-versions"]}
              {:name "forced" :skills ["clojure-versions"]
               :prompt-prefix "/skill:clojure-versions "}]
 :runs 3
 :temperature 1.0
 :timeout 300
 :behavior [["clojure" "-M" "check.clj"]]
 :code {:use {":(?:keys|req)!\\s" {:min-version "1.13"}}
        :avoid ["\\(into \\[\\] "]}
 :answer {:any ["(?i)1\\.1[123]\\b|alpha"]}
 :files ["deps.edn" "check.clj"]}
```

Rules:

- `:skill` must name a directory under `.apm/skills/` and match the scenario
  directory name.
- `:claim`, `:prompt`, and `:reading` are required non-empty strings.
- `:conditions` must include a `noskill` control; names use lowercase letters,
  digits, and hyphens.
- `:versions` entries must resolve; duplicates are rejected. A case without
  `:versions` runs once against the fixture as it is.
- `:runs` and `:timeout` are positive integers; `:temperature` is a number
  greater than or equal to zero.
- `:behavior` is a non-empty vector of command vectors.
- `:files` entries must exist in `fixture/`.
- `:vignette` is optional presentation: `:title`, `:description`, and
  `:snippets` with `:version`, `:caption`, and a `:file` under `fixture/`.
  The task page renders the reference snippets; it is not a check.
- `:prompt-prefix` on a condition needs non-empty `:skills`; it injects the
  skill body into the user message.
- Every case needs a `readme.md` next to `case.edn`.

`:min-version` compares numerically, not as strings: `1.9` is below `1.10`,
and a pre-release sorts below its final (`1.13.0-alpha11` is below `1.13.0`).
A two-part minimum such as `1.13` admits the pre-releases of that minor. The
scorer records per rule what the version asked for (`expected`) and whether
the run met it (`met`).

## Results

```text
bench/results/
  index.html                  combined overview
  index.md                    compact summary
  skills/<skill>.html
  skills/<skill>/<task>.html
  <model>/
    index.html
    index.md
    skills/...
    meta.json
    summary.json
    runs/<case>/<version>/<condition>/<n>/
      answer.md
      diff.patch
      events.jsonl
      score.json
      transcript.jsonl
docs/                         committed public report
```

A run without `--out` writes into `bench/results/` and replaces it; `--out
DIR` keeps one directory per model. Results are git-ignored.

`meta.json` records the agent and its version, the model and optional label,
the sampling parameters, concurrency, harness commit, whether the working
tree was dirty, fixture hashes, and the resolved matrix. A rerun appends a
`:reruns` record.

`summary.json` aggregates each cell: runs, completed runs, claim passes,
behavior passes, timeouts, errors, per-rule counts, and whether the skill was
loaded.

`index.html` has the overview, one page per skill, and one page per task. A
task page carries the prompt, checks, per-model and per-version matrices, a
per-check pass table, a gate-by-version table when the case has `:use` rules,
and the run ledger with each run's read state, score, diff, and answer
excerpt. `index.md` is the compact summary for a PR or release note.

`--public DIR` writes a publication-safe tree: counts, verdicts, check
tables, and fixture diffs, with no answer text, transcripts, event logs, score
files, or links to the run tree. `bench:publish` writes it to `docs/`.

`bench:report --merge` combines the per-model directories under
`bench/results` into one root and refreshes each model's pages to link back.
`bench:run --out ... --merge` does the same after a run. Results from
different models or agent versions are separate experiments; the report puts
them side by side and does not average them.

### Reruns

`--rerun` writes into an existing results directory instead of replacing it.
The unit is the cell (`case`, `version`, `condition`), never an individual
run: `--case`, `--versions`, and `--conditions` select cells, and each
selected cell is replaced whole. Every run outside the selection stays
byte-identical; `summary.json` and the report regenerate.

```bash
mise run bench:run -- --model <model> --out bench/results/<model> --rerun \
  --case gate-config --versions 1.13.0-alpha11 --conditions noskill
```

A rerun refuses (exit 2) before touching the results tree when the target is
absent, empty, or has no `meta.json`; a selected cell is not in the stored
matrix; the run numbers or temperature differ; `--model`, `--agent`,
`--label`, `--top-p`, `--top-k`, or `--concurrency` differ from the stored
experiment; or a selected fixture hashes differently. `--dry-run` prints the
cells that would be replaced.

`meta.json` keeps the original experiment fields and `:at`, merges the matrix
records of the selected cells, and appends a `:reruns` vector with `:at`,
`:harness-commit`, `:dirty`, `:agent-version`, `:selector`, `:cells`, and
`:fixture-hashes`. A report over a meta.json with `:reruns` adds a Method
caveat and an `includes reruns` badge on the affected task pages.

A partial rerun selected after seeing outcomes is a new sample, not a
replacement for the one-attempt rule: it resamples only the cells that failed
and inflates that arm's pass rate. Use `--rerun` for operational recovery or
for a whole-matrix rerun. Compare effect numbers only across experiments with
the same selection policy.

## CLI

```bash
mise run bench:run -- --skill clojure-versions --runs 10 --dry-run
mise run bench:run -- --skill clojure-versions --temperature 0 --runs 1 --dry-run
mise run bench:report
mise run bench:report -- --merge
mise run bench:report bench/results/<model> bench/results/<other-model>
mise run bench:report -- --public /tmp/public-report
mise run bench:publish
```

`bench:run` options:

- `--agent NAME` — adapter under `bin/bench/agents/`; default `pi`.
- `--model ID` — model string passed to the adapter; required for a real run.
- `--label NAME` — report name; defaults to the model string.
- `--skill`, `--case`, `--versions`, `--conditions` — filter the matrix.
- `--runs`, `--temperature`, `--top-p`, `--top-k` — override the case.
- `--out DIR` — results directory for this model.
- `--merge` — with `--out`, regenerate the combined report.
- `--rerun` — replace selected cells in an existing results directory.
- `--concurrency N` — sessions at once; default 1, recorded in `meta.json`.
- `--env KEY=VALUE` — pass a variable to the adapter; repeatable.
- `--dry-run` — print the matrix and exit.

An unknown option, an unparsable number, a malformed `--env`, a filter that
matches no run, an unsafe `--out`, or a filter that matches no case exits 2
before the results directory is touched. The harness's own `BENCH_*` values
win over a same-named `--env` pair; adapter names such as `BENCH_PI_*` pass
through. `meta.json` records the `--env` names, never their values.

## Fairness rules

- One fresh fixture copy and one fresh session per run; no state carries over.
- One attempt per run: a failed or timed-out run stays as that outcome, and
  nothing retries it. `--rerun` replaces whole cells and records itself in
  `meta.json`; a partial rerun is a new sample, not a replacement.
- The control arm must see no skill; `bench:doctor` verifies isolation.
- A timeout is reported as a timeout, never folded into a wrong answer.
- The fixture is self-contained: `deps.edn`, sources, and a check that runs
  offline once Maven has the artifacts.
- A run records whether the working tree was dirty, so the report is evidence
  for the tree that ran, not necessarily for the tag.
- One claim per case, named in `:claim`.
- Run the bench when a skill change is breaking or a release claims a measured
  effect. Between runs, nothing in the repository depends on
  `bench/results/`.

## Run modes and variance

A case names its mode with `:temperature` and `:runs`:

- **Gate check** — `:temperature 0`, `:runs 1`. Deterministic on a conforming
  server. It answers "does the skill work", not "does the agent load it".
- **Trigger sampling** — `:temperature 1.0`, `:runs 3`. Trigger rate and
  effect are distributions, reported as counts.

The shipped scenarios measure the trigger rate and run sampling; a case that
only gates a form runs the gate check. `bench:run --temperature` overrides the
case, and the report labels the mode next to every cell. The r10 trigger
samples and their per-model diagnosis are in [triggers.md](triggers.md); the
forced-arm scores are in [forced-review.md](forced-review.md).

What changes the numbers:

- `temperature`, `top_p`, and `top_k`. The shipped cases run at temperature
  1.0, so a cell is a distribution over `:runs`.
- Concurrency. `--concurrency N` records N in `meta.json`; results with
  different N are different experiments. Use the same N for every model and
  arm in a comparison.
- Speculative decoding and server-side caching. They can change latency and
  cost; they must not change the distribution. Verify at `temperature 0`.
- The agent and the model. Numbers do not cross agents.

## CI

CI never calls a model. Two commands run in the `bench` job:

- `bench:check` validates the scenarios: parses every `case.edn`, resolves
  every `:versions` entry with `clojure -Sdeps`, materializes each fixture
  without `solution/`, runs `:behavior` against the untouched fixture (which
  must differ) and against the solution overlay merged per version (which must
  pass), scores every solution with the real scorer, and enforces the
  [Coverage](#coverage) table.
- `bench:test` runs the harness unit tests and replays every canned run under
  `bench/canned/` through the real scorer and report generator, comparing
  `score.json` and the golden report tree. `--update` regenerates the expected
  files after a deliberate change; review the diff before committing.

Both need a JDK, the Clojure CLI, a `~/.m2` cache, and `timeout(1)`; the
adapter test also needs `jq`. They are not part of `mise run check`, whose
dependencies the pre-commit hook runs on every commit.

Model runs are never in CI: `bench:run` needs a model, an endpoint or key,
takes minutes, costs money, and is non-deterministic.

## Coverage

| Skill              | Scenario                                | Verified by                   |
| ------------------ | --------------------------------------- | ----------------------------- |
| `clojure-versions` | `gate-config`, `review-trap`            | behavior, code, answer, files |
| `clojure-style`    | `rewrite-antipatterns`                  | behavior, code                |
| `clojure-testing`  | `focus-one-test`, `empty-selection`     | answer                        |
| `clojure-deps`     | `build-namespace-path`                  | answer                        |
| `clojure-tooling`  | `ci-lint-version`                       | answer                        |
| `clojure-babashka` | `builtin-fetch`                         | answer                        |
| `clojure-editing`  | none: the `form` CLI is tested directly | `clojure-editing:test`        |
| `clojure-repl`     | `reload-running-process`                | answer                        |

The table is the contract `bench:check` enforces, parsed with the column
shape above: a row carries either a scenario, a pointer to existing tests, or
an explicit deferral with a reason. A skill added to `.apm/skills/` without a
row fails the check.
