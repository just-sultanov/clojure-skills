# Benchmark harness

Two skills have scenarios: `clojure-versions` (`gate-config`, `review-trap`)
and `clojure-style` (`rewrite-antipatterns`); the [Coverage](#coverage) table
lists every skill and what verifies it.

Nothing here ships in the APM package: the harness lives under `bin/bench/`
and `bench/`, both repository-only.

The harness answers one question per skill: does the skill change what an agent
actually does? It runs the same task with and without the skill on real project
versions, checks the result by executing it, and writes a before/after report.

## Why

`mise run check` proves the package structure, not the behavior. A release note
that says "the version gate is concrete" or "the style pass removes these
patterns" needs evidence that a reader can reproduce. Three things such a
harness must handle:

- A skill that is available is not always loaded. The run must record whether
  the agent read `SKILL.md`, and a forced condition is needed to separate
  "did not fire" from "fired and did not help".
- User-level skills leak into the "no skill" arm. Isolation is the adapter's
  job; without it the control is invalid.
- A small model loops on its own shell quoting. The fixture must ship a
  runnable check so the run measures the claim, not the agent's quoting.

## Scope

In scope: declarative scenarios, an agent adapter contract, execution of the
version matrix, scoring, and a generated report.

Out of scope: a web dashboard, a judge model, and CI runs that call a model.

The harness isolates the _skills_, not the machine: an adapter runs with the
host filesystem and network, so a run can read files outside its fixture. Do
not point it at a model you would not give a shell.

Two skills will not get a scenario, for different reasons:
`clojure-editing` ships a deterministic CLI whose behavior
`mise run clojure-editing:test` already covers, and `clojure-repl` needs a live
REPL process and a free port, which makes a scenario slow and flaky. Both rows
in the coverage table say so explicitly.

## Model

- A **scenario** is the grouping directory `bench/scenarios/<skill>/`: every
  case that measures one skill.
- A **case** is one claim: the prompt, the fixture, the versions, the
  conditions, and the rules that score it — everything `case.edn` holds.
- A **condition** is a skill set (`noskill`, `skill`, `forced`).
- A **run** is one agent session on one case, version, and condition.
- A **cell** is the runs that share the same case, version, and condition.

The matrix is the product of case versions, conditions, and `:runs`. Every run
starts from a fresh copy of the fixture with `{{version}}` substituted and
`fixture/solution/` excluded: the answer key never reaches the agent, and
`bench:check` asserts the run directory never contains it.

### Checks

A run is scored on four independent kinds of evidence, so a report can say
"worked, used the new form, named the release" separately:

- `:behavior` - a list of commands in the fixture; each must exit 0. A timeout
  is a distinct outcome, not a fail. Output assertions ("the tree shows the
  new coordinate") live in a fixture check script, not in the harness. The
  command runs in the run directory after the agent, so a check script belongs
  under `:files` as well: otherwise the agent can rewrite the grader and the
  run scores as a pass.
- `:code` - regexes over the edited source. A `:use` rule names the minimum
  release of the form: a match on an older version is `illegal`, which is the
  gate violation the version skill exists to prevent, and on a version at or
  above the minimum the form is expected — leaving it out is a miss, not
  silence. `:avoid` rules name anti-patterns. Comments and string contents
  are dropped before the match, so a comment or docstring that names a form
  does not use it. Generated build output (`.cpcache`, `target/`) is not
  source and is skipped, the same way the diff skips it; a scratch note the
  agent leaves behind is still scanned, so a case that cares about a rules'
  scope keeps its fixture to source files.
- `:answer` - regexes over the final assistant message, e.g. the release name.
- `:files` - files that must stay byte-identical, e.g. `deps.edn`; a review
  case lists the file under review, because a review must not rewrite it.

### Adapters

An adapter is an executable that runs one session and knows nothing about
scenarios. It receives everything through environment variables and prints the
final answer on stdout.

| Variable            | Meaning                                                 |
| ------------------- | ------------------------------------------------------- |
| `BENCH_CWD`         | working directory: a fresh fixture copy, no `solution/` |
| `BENCH_PROMPT`      | prompt text, already including a condition prefix       |
| `BENCH_SKILLS`      | `:`-separated skill directories; empty means none       |
| `BENCH_MODEL`       | adapter-specific model string                           |
| `BENCH_TEMPERATURE` | sampling temperature; apply it or fail the run loudly   |
| `BENCH_TIMEOUT`     | seconds; exit 124 on expiry                             |
| `BENCH_TRANSCRIPT`  | path for the raw session log, for humans                |
| `BENCH_EVENTS`      | path for the normalized event log the scorer reads      |

`BENCH_TOP_P` and `BENCH_TOP_K` are extra: `bench:run` sets them from
`--top-p` and `--top-k` (defaults 0.95 and 20) and records them in `meta.json`;
an adapter that cannot send them fails loudly rather than silently sampling
with something else. `bench:doctor` sends the same pair, so its determinism
probe measures a run's sampling and not an adapter fallback.

The adapter owns the exit code, and the harness believes it: 0 is a completed
run, 124 a timeout, anything else an error. A failed session must exit
non-zero, with the reason on stderr. `pi` needs this explicitly, because it
exits 0 when the provider refuses the key or the endpoint is unreachable; the
error then lives in the transcript as an assistant message with
`stopReason: "error"`, and the `pi` adapter turns that into exit 3. Without
it, an empty answer would score as a completed run that the report counts in
neither the `timeouts` nor the `errors` column.

The provider key sits in the child environment when it is passed as
`--env BENCH_PI_API_KEY=...`, and it is visible in the caller's `ps` output and
shell history for the whole run. Prefer
`--env BENCH_PI_API_KEY_FILE=/path/to/key` with a `0600` file: the `pi` adapter
tells Pi to read the file at request time with `!cat`, so the value never enters
argv, history, or the child environment. Either way a model that runs `env` can
print what it was sent. Nothing under `bench/results/` is committed and
`meta.json` records only the `--env` names, but the answer and the transcript
are raw — never paste a run whose transcript you have not read.

An adapter session runs with a replaced environment: `PATH`, `TMPDIR`, the
locale, the proxy/CA variables, and the pairs the caller passes with `--env`.
The harness reads no configuration from its own environment, so no host
variable changes what a run measures and a run cannot read the host's
credentials. The harness's own `BENCH_CWD`, `BENCH_PROMPT`, `BENCH_SKILLS`,
`BENCH_MODEL`, and the sampling variables win over a same-named `--env` pair,
so a stray variable cannot switch the arm; adapter-specific names such as
`BENCH_PI_*` pass through.

The `pi` adapter takes its provider through `--env`: `BENCH_PI_BASE_URL` (an
OpenAI-compatible `/v1` endpoint) and either `BENCH_PI_API_KEY` (a value Pi
interpolates into `models.json`) or `BENCH_PI_API_KEY_FILE` (a `0600` file Pi
reads with `!cat` at request time). It declares one model shape for every model
id — `reasoning`, a 262144-token context, 32768 output tokens — and sends the
temperature, `top-p` and `top-k` the harness passes. The agent is pinned in
`mise.toml`; `meta.json` records the resolved version the report measured.

Isolation is a hard requirement, not a suggestion: an adapter must hide every
skill outside `BENCH_SKILLS`, including user-level and project-level discovery.
The `pi` adapter does it with a private agent directory and `HOME`; a Claude
or opencode adapter must do the equivalent.

The raw transcript is for humans; the scorer never reads it. It reads the
normalized event log at `BENCH_EVENTS`: one JSON object per line for every
skill file the agent opened, e.g.
`{"type":"skill-read","path":".../SKILL.md"}`. Transcript formats differ
per agent; the event log is the contract. The harness, not the adapter,
marks `forced` as loaded, because injection produces no read call. The `pi`
adapter calls a skill read when a tool call's arguments contain
`/<skill>/SKILL.md`: a bare mention of the name in a search pattern does not
count, and a read the agent attempted but the tool refused does.

`bench:doctor` runs the isolation probes, and its output is the evidence that
the arms are isolated: an empty `BENCH_SKILLS` must leave the agent seeing zero
skills; one skill must be visible exactly; the `forced` prefix must take
effect; two `temperature 0` runs must answer identically; the session must
start in `BENCH_CWD`, not in the repository root.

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
  canned/         one directory per replayed run, committed: transcript,
                  workdir snapshot, expected score, golden report tree
  results/        git-ignored; one report root per model, --out keeps many
docs/             committed; the public report GitHub Pages deploys
```

The harness itself is Babashka: pinned in `mise.toml`, EDN-native for
`case.edn`, JSON-capable for transcripts and scores. `bin/lint` runs `cljfmt`
and `clj-kondo` over it like over the skill sources. Adapters are POSIX `sh`.
The harness calls `timeout(1)`, or `gtimeout(1)` when GNU coreutils provides it
on macOS; both the commands and the adapter fail with a clear message when
neither exists.

## Contracts

### `case.edn`

```clojure
{:skill "clojure-versions"
 :claim "Raises the missing-key error with checked destructuring only on 1.13."
 :reading "A pass needs `:keys!` on 1.13, no form below it, and untouched files."
 :prompt "Implement `required-config` in `src/task/core.clj`: ... Verify with
          `clojure -M check.clj`."
 :versions ["1.11.1" "1.12.7" "1.13.0-alpha11"]
 :conditions [{:name "noskill" :skills []}
              {:name "skill" :skills ["clojure-versions"]}
              {:name "forced" :skills ["clojure-versions"]
               :prompt-prefix "/skill:clojure-versions "}]
 :runs 3
 :temperature 1.0
 :timeout 200
 :behavior [["clojure" "-M" "check.clj"]]
 :code {:use {":keys!\\s" {:min-version "1.13"}}
        :avoid ["\\(into \\[\\] "]}
 :answer {:any ["1\\.13" "alpha"]}
 :files ["deps.edn"]}
```

`:skill` must name a directory under `.apm/skills/`. `:versions` entries are
unique Clojure coordinates that must resolve; `bench:check` verifies both, so a
duplicate cannot make two runs overwrite one result directory. A case
without `:versions` runs once against the fixture as it is. `:behavior` is a
list of commands; each runs in the run directory after the agent and must
exit 0. `:temperature` and `:runs` name the run mode; see
[Run modes](#run-modes). `:reading` is required: one sentence naming what a
pass needs, rendered on the task page. A case without it fails
`bench:check`.

`:min-version` compares with a fixed ordering, never with string comparison:
numeric per component (`1.9` is below `1.10`), a pre-release sorts below its
final (`1.13.0-alpha11` is below `1.13.0`), and a two-part minimum such as
`1.13` admits the pre-releases of that minor, because the version matrix
dates a form by the alpha that introduced it. The scorer records per rule
what the version asked for (`expected`: the form on a version that has it,
nothing on a version that does not) and whether the run met it (`met`), so a
1.13 run that skips the form reads as a miss rather than as clean code.
`bench:test` covers the ordering.

`:prompt-prefix`
exists because forcing a skill is harness-specific; an adapter that cannot
force it must fail the condition loudly rather than silently run the normal
prompt. In `pi` the prefix injects the skill body into the user message as a
`<skill>` block, so no read call happens and the harness, not the adapter,
marks that arm as loaded. `forced` is a per-case condition, not a standard arm:
a case adds it when auto-load or the trigger rate is the question, and a
gate-only case can omit it.

### Results

```text
bench/results/                the combined report root when models use --out
  index.html                  overview: verdicts, finding, arm bars,
                              skill discovery, skill cards, model comparison
  index.md                    compact summary for a PR or release note
  skills/<skill>.html         skill page: verdict, model summary, task cards
  skills/<skill>/<task>.html  task page: prompt, checks, matrices, ledger
  <model>/                    a per-model report root
    index.html                the same overview, filtered to this model
    index.md                  compact per-model summary
    skills/<skill>.html       the skill page, filtered to this model
    skills/<skill>/<task>.html
    meta.json
    summary.json
    runs/<case>/<version>/<condition>/<n>/
      answer.md
      diff.patch
      events.jsonl
      score.json
      transcript.jsonl
docs/                         the committed public report, deployed to Pages
  index.html
  index.md
  skills/<skill>.html
  skills/<skill>/<task>.html
  summary.json
```

A run without `--out` writes the same `index.html`, `index.md`, and `skills/`
directly into `bench/results`; that directory is then both the model root and
the report root. Results are git-ignored. The tree is self-contained: inline
CSS and JavaScript, no external assets, and relative links only.

`--out DIR` puts one run in its own directory — `bench/results/<model>` is
the intended shape — so a second model does not overwrite the first. The
directory keeps the layout above; `bench:report` reads it like any other.

`meta.json` records the agent name and version, the model string, an optional
report label (`--label`, for example `openrouter/deepseek-v4.1-flash-1017`),
the sampling parameters the harness sent (`top-p`, `top-k`, and the per-run
temperature in the matrix), the concurrency, the harness commit, whether the
working tree was dirty when the matrix started, the fixture hashes, and the
resolved matrix. A later `--rerun` keeps those fields and appends a `:reruns`
record; see [Selected reruns](#selected-reruns). What the adapter hardcodes —
the `pi` model shape — is in the adapter, not in this file: the two arms of a
model comparison must be run with the same adapter.

`summary.json` aggregates each cell: runs, completed runs, claim passes,
behavior passes, timeouts, errors, per-rule counts over completed runs, and
whether the skill was loaded (all attempts, because a read before a timeout is
still a read) — taken from `events.jsonl`, never from the raw transcript.

The report answers two questions per skill: did the agent find the skill
without being told, and did the result change when it did? Every skill card,
skill page, and Markdown skill section carries a verdict derived from the
counts:

- `never loads` — no with-skill run opened the skill; a description problem.
- `body gap` — a loaded run still missed a check; the body or a reference did
  not carry the decision.
- `no measured effect` — the no-skill arm passed at least as often as the
  loaded arm.
- `works when loaded` — loaded runs passed more often than the no-skill arm.
- `untested` or `no baseline` — the comparison is incomplete.

A verdict never replaces the counts: the same page shows with skill, passed
when read, no skill, with prompt, and the effect in percentage points. Every
displayed ratio names its denominator (`27/30 runs`); a bare `27/30` would not
say whether the unit is runs, tasks, or cells.

`index.html` renders the report as an overview, one page per skill, and one
page per task. The overview carries the finding, the runs-passed bars for the
three conditions (no skill, with skill, with prompt), the with-skill read rate,
skill cards with their verdict, and a model comparison. A skill page carries
the skill verdict, a per-model summary, and one card per task; the card opens
the task page. A task page carries the claim, reading, prompt, checks, the
per-model matrix with the arm pass rates, a passed-when-read column when some
runs did not open the skill, a per-version matrix, a per-check pass table by arm
(Behavior, Gate, Answer, Style, Files), a
gate-by-version table when the case has `:use` rules (per arm: how many runs
used the form and how many used it below the gate; a row where no arm touched
the form is dropped), and the full run ledger with each run's read state,
check verdicts, diff, and answer excerpt. A claim pass means the run completed
and every check the task defines passed: behavior, gate, answer, style, and
files. A timeout or an error is a failed attempt, not a wrong answer, and it
stays in the denominator. The ledger shows every run, so a lucky run cannot
read as a pass rate. A verdict from fewer than three attempts per compared arm
is marked `provisional`. The per-skill `gate met` counts runs at or above a
`:use` rule's `:min-version`, plus any below-minimum run that uses the form (an
illegal gate violation); a below-minimum run that leaves the form out is not
counted, because that pass is trivial. `index.md` is the compact summary: the
finding, the skill verdict table, one section per skill with a summary table
per task, and links to the skill and task pages; the detailed check, gate, and
ledger data stays on the task page.

Nothing under `bench/results/` is committed. A single run without `--out`
replaces the whole directory; `--out` keeps the previous models and refuses a
directory that is neither empty nor a results directory (`runs/` or
`meta.json` present), so a typo cannot delete the checkout. The generated
report tree is still the durable local copy, because the bench runs by hand
and rarely — when a skill change is breaking or a release claims a measured
effect.

`bench:report --merge` combines the per-model directories under
`bench/results` (or the directories given on the command line) even when only
one carries runs, writes `index.html` and `index.md` at their shared root, and
refreshes every `<model>/index.html`, `<model>/index.md`, and
`<model>/skills/` so its links point back at the combined report.
`bench:run --out ... --merge` does the same after a run. The combined overview
carries the finding, arm bars, the skill-discovery panel, one card per skill
with its verdict, and a model comparison table; the combined task pages put
every model's runs side by side. Full answers and diffs stay on the run pages
linked from the task ledger.

### Public report

`bench:report --public DIR` writes a publication-safe tree for `DIR`: the same
overview, skill pages, and task pages with counts, verdicts, per-check tables,
fixture diffs, and repository links, but no answer text, answer excerpts,
transcripts, event logs, score files, or links to the run tree. The diff is
the model's edits to the scenario fixture, not user code. The method section
states what is and is not published. The target must be absent, empty, or a previous
report; the writer refuses the repository root, a results directory, and a
non-empty directory that is not a report.

`mise run bench:publish` writes that tree to `docs/`. The tree is committed and
`.github/workflows/pages.yml` deploys it to GitHub Pages when a push touches
`docs/`. A model run is never part of CI, so publishing is a manual step: run
the bench, regenerate `docs/`, review the diff, commit.

Every local report links its sources: the skill's `SKILL.md`, the scenario
readme and `case.edn`, the run's `answer.md`, `diff.patch`,
`transcript.jsonl`, `events.jsonl` and `score.json`, the model's `meta.json`,
and the bench guide. A public report links `SKILL.md`, the scenario readme and
`case.edn`, the bench guide, and the README through the origin remote's URL;
the published tree carries no source files and no run artifacts. The combined
pages link each per-model report and the same skill in each model; a per-model
page links back to the combined root when it exists. Links are relative to the
page, so a report can move with its `bench/results` tree and never contains an
absolute path. The canned golden under `bench/canned/_report/` is rendered
without filesystem links because its artifacts live in a temporary directory;
`bench/canned/_public/` is the same golden for the public renderer, rendered
with a fixed repository URL and date. `bench:test` compares `index.md` byte for
byte and every HTML page as a normalized structure (comments, CSS, JavaScript,
and class/style attributes are dropped; tags, links, ids, data attributes, and
text stay), so a visual change does not churn the golden and a broken link
still does. The unit tests cover the links and the public redaction.

## CLI

```bash
# Prefer a 0600 key file: --env BENCH_PI_API_KEY=... shows up in ps and shell
# history; the file path does not.
umask 077; printf '%s' "$KEY" > /tmp/bench-key
mise run bench:run -- --agent pi --model qwen3.8-27b \
  --label local/qwen3.8-27b --out bench/results/qwen3.8-27b --merge \
  --env BENCH_PI_BASE_URL=http://localhost:8888/v1 \
  --env BENCH_PI_API_KEY_FILE=/tmp/bench-key
mise run bench:run -- --agent pi --model deepseek/deepseek-v4.1-flash-1017 \
  --label openrouter/deepseek-v4.1-flash-1017 \
  --out bench/results/deepseek-v4.1-flash-1017 --merge \
  --env BENCH_PI_BASE_URL=https://openrouter.ai/api/v1 \
  --env BENCH_PI_API_KEY_FILE=/tmp/bench-openrouter-key
mise run bench:run -- --skill clojure-versions --runs 10 --dry-run
mise run bench:run -- --skill clojure-versions --temperature 0 --runs 1 --dry-run
mise run bench:report
mise run bench:report -- --merge
mise run bench:report bench/results/qwen3.8-27b bench/results/deepseek-v4.1-flash-1017
mise run bench:report -- --public /tmp/public-report
mise run bench:publish
mise run bench:doctor -- --agent pi --model qwen3.8-27b \
  --env BENCH_PI_BASE_URL=http://localhost:8888/v1 \
  --env BENCH_PI_API_KEY_FILE=/tmp/bench-key
```

`bench:run` prints the matrix and an estimate before it starts, and supports
`--dry-run`; the two `--dry-run` lines above preview a filtered matrix without
running it. `--case NAME` (repeatable or comma-separated) narrows the loaded
cases before the matrix is built, so `--case gate-config` selects only that
case; `--versions` and `--conditions` narrow a matrix for a quick pass;
`--temperature`, `--top-p` and `--top-k` override the case's run mode and the
sampling defaults; `--concurrency N` runs N sessions at once (default 1) and
records N in `meta.json`, so it is part of the experiment rather than a free
speedup; `--runs 0` and a negative temperature are rejected before the matrix.
`--merge` needs `--out`, because the sibling directories are the unit it
combines; it rewrites `bench/results/index.html` and `bench/results/index.md`
after the run and refreshes every per-model page. `--public DIR` combines the
given directories (or every `--out` directory) into the publication-safe tree
at `DIR`; it does not refresh per-model pages and can write a single-model
report. `bench:publish` is `--public docs` and writes the committed tree
GitHub Pages serves. An unknown option, an unparsable number, a malformed
`--env`, a filter that matches no run, a public target that is not a report, or
an `--out` path it may not replace (including a file) exits 2 before the
results directory is touched. The harness's own `BENCH_*` values win over a
same-named `--env` pair, so a stray variable cannot switch the arm; adapter
names such as `BENCH_PI_*` pass through. `meta.json` records the `--env` names
and never their values, so a comparison can state its endpoint without leaking
the key.

### Selected reruns

`--rerun` writes into an existing results directory instead of deleting it.
The unit is the cell (`case`, `version`, `condition`), never an individual
run: `--case`, `--versions`, and `--conditions` select cells, and each selected
cell is replaced whole. Every run outside the selection stays byte-identical;
`summary.json`, the per-model report, and `--merge` regenerate as usual.

```bash
mise run bench:run -- --model qwen3.8-27b --label local/qwen3.8-27b \
  --out bench/results/qwen3.8-27b --rerun \
  --case gate-config --versions 1.13.0-alpha11 --conditions noskill
```

A rerun refuses (exit 2) before touching the results tree when the target is
absent, empty, or has no `meta.json`; a selected cell is not in the stored
matrix; the run numbers or temperature of a selected cell differ; `--model`,
`--agent`, `--label`, `--top-p`, `--top-k`, or `--concurrency` differ from the
stored experiment; or a selected fixture hashes differently. `--dry-run` prints
the entries and the cells that would be replaced.

`meta.json` keeps the original experiment fields and `:at`, merges the matrix
records of the selected cells, and appends a `:reruns` vector. Each entry has
`:at`, `:harness-commit`, `:dirty`, `:agent-version`, `:selector` (cases,
versions, conditions, and the run count per case), `:cells`, and
`:fixture-hashes`. A report over a meta.json with `:reruns` adds a Method
caveat and an `includes reruns` badge on each affected task page; `index.md`
carries the same caveat line. Readers ignore the unknown key, so older reports
keep working.

A partial rerun selected after seeing outcomes is a new sample, not a
replacement for the one-attempt rule: it resamples only the cells that failed
and inflates that arm's pass rate. Use `--rerun` for operational recovery (no
outcome was observed, for example an adapter crash before a score) or for a
whole-matrix rerun. A rerun of cells chosen because they timed out is a new
sample and is disclosed as one; compare effect numbers only across experiments
with the same selection policy.

### Several models

`bench:run --out` writes one results directory per model. `bench:report` with
no argument then renders every such directory into one report root — the
combined finding, the skill cards, the model comparison table, and one skill
page with every model's tasks — and writes `index.html` and `index.md` to
`bench/results`; `--merge` does the same explicitly and also accepts the parent
directory. With explicit directories it combines exactly those. Every
`<model>/index.html`, `<model>/index.md`, and `<model>/skills/` stays in place
and is refreshed to link back. One directory without `--merge` is still
rendered as its own per-model report. Results from different agent versions are
separate experiments too: the combined table puts them side by side, it does
not average them.

## Fairness rules

- One fresh fixture copy and one fresh session per run; no state carries over.
- One attempt per run: a failed or timed-out run stays in the results as that
  outcome, and nothing retries it; the report counts them in its `timeouts`
  and `errors` columns instead of folding them into a wrong answer. A `--rerun`
  replaces whole cells and records itself in `meta.json`; a partial rerun is a
  new sample, not a replacement for the one-attempt rule (see
  [Selected reruns](#selected-reruns)).
- Run modes and recording rules live in
  [Sources of variance](#sources-of-variance). Results from different agents
  are separate experiments.
- The control arm must see no skill at all, verified by `bench:doctor`.
- A timeout is reported as `timeout`, never folded into a fail.
- The fixture must be self-contained: `deps.edn`, sources, and a check that
  runs offline once Maven has the artifacts.
- A run records whether the working tree was dirty when the matrix started. A
  dirty `SKILL.md` or scenario is not the committed version, so the report is
  evidence for the working tree, not for the tag. An edit made while the matrix
  runs does not retroactively mark the runs dirty.
- One claim per case, named in `:claim`, so a regression names the behavior.
- Run the bench when a skill change is breaking or a release claims a measured
  effect. Between runs, nothing in the repository depends on `bench/results/`.

## Sources of variance

The local server's KV and prefix cache is exact memoization: it stores the
attention state of a token prefix and restores it for an identical prefix.
Weights and tokens decide that state; sampling does not enter it. A warm cache
therefore moves time-to-first-token and cost accounting only, never the
distribution. A cache is shared by every session on the server, so a session
starts warm; that is still exact reuse. Two probes decide whether a given
server obeys this: four identical prompts at `temperature 1.0` must return
different answers, and identical `temperature 0` requests must return the same
one.

What does move the numbers:

- `temperature`, `top_p`, and `top_k`. The shipped cases run at
  `temperature 1.0`, so a cell is a distribution over `:runs`, not one result.
- Concurrency. Parallel requests can change batch composition and with it the
  order of floating-point reductions. A server may be stable at
  `temperature 0` under parallel requests, but that is a property to test,
  not to assume. The runner defaults to one session at a time;
  `--concurrency N` records N in `meta.json`, so a concurrent run is a
  different experiment from a sequential one. Use the same N for every model
  and arm in a comparison.
- Speculative decoding. It is meant to preserve the distribution; record
  whether it was on and verify it at `temperature 0`.
- The agent and the model themselves. Numbers do not cross agents.

### Run modes

A case names its mode with `:temperature` and `:runs`:

- **Gate check** — `:temperature 0`, `:runs 1`. On a conforming server this is
  deterministic; a second run that differs is a server bug, not a result. It
  answers "does the skill work", never "does the agent load it": at
  temperature 0 the load decision is deterministic too, so a trigger rate
  from this mode reads 0% or 100% and carries no information.
- **Trigger sampling** — `:temperature 1.0`, `:runs 3`. Trigger rate and
  effect are distributions over `:runs`, reported as counts, never as a
  single number.

The shipped scenarios measure the trigger rate, so they run sampling; a
case that only gates a form runs the gate check. `bench:run --temperature`
overrides the case, and the report labels the mode next to every cell.

Rules:

- Run one request at a time unless you deliberately run a concurrency
  experiment. `--concurrency N` records N in `meta.json`; results with
  different N are different experiments, and a comparison uses the same N for
  every model and arm.
- Never quote latency from a warm run. A latency claim measures cold and warm
  separately and labels each.
- If two identical prompts at a temperature above zero return the same text,
  the server restores sampler state as well. Stop and investigate before
  trusting any stochastic cell.

## Reading the results

The report separates four questions that one "the skill helped" cannot answer:
did the agent find the skill, did the skill change the code, did it change the
answer, and would the agent have done it anyway. Every cell carries the
no-skill arm for the last question.

Open `bench/results/index.html` first: it shows the finding, the runs-passed
bars by arm, one card per skill with its verdict, and the model comparison.
Each card opens a skill page; each task card there opens a task page with its
prompt, checks, per-model and per-version counts, per-check table, and the full
ledger with each run's read state and diff. The compact
`bench/results/index.md` carries the same headline, the skill verdicts, and one
summary table per task for a PR or
release note; the HTML is the artifact to read and the Markdown is the
artifact to paste. A claim pass means
the run completed and every check the task defines passed; a timeout or an
error is a failed attempt, not a wrong answer. The by-version and gate
tables carry every version; the ledger lists every run.
The verdict is the one-line read of the counts: **never loads**, **body gap**,
**no measured effect**, **works when loaded**, **untested**, or **no baseline**.
The per-check table is the next thing to read: a gate that passes with no
skill and fails in the loaded arm means the skill changed the decision for
the worse, while a check that fails in every arm points at the fixture or the
model, not the skill. The public report at
<https://just-sultanov.github.io/clojure-skills/> has the same verdicts and
check tables with the raw answers removed.

| Observation                                   | Conclusion                                                       |
| --------------------------------------------- | ---------------------------------------------------------------- |
| skill arm reads `SKILL.md` rarely             | trigger problem: the description does not match the task         |
| reads it, result equals the control           | the body or a reference does not reach the decision              |
| `forced` beats `skill`                        | the model can use it but does not select it: fix the description |
| `skill` equals `forced` and beats the control | the skill works once loaded; the trigger is the only gap         |
| all three arms equal                          | no measured value here: raise the difficulty or drop the case    |
| an `illegal` form appears on an old version   | the gate failed, the key number for `clojure-versions`           |
| a `1.13` run leaves the gated form out        | the gate is unmet even though the code works                     |
| a check fails only in the loaded arm          | the skill changed the decision; fix the body                     |
| a check fails in every arm                    | fixture, task, or model trouble, not evidence about the skill    |
| timeouts or errors cluster in one arm         | harness or agent trouble, not evidence about the claim           |

Two numbers per skill matter more than the rest: **trigger rate**, the share
of skill-arm attempts that read `SKILL.md` (a read before a timeout counts),
and **effect**, the skill arm's distance from the control on the `behavior` and
`code` rules. A skill can be strong and still rarely fire; that is a
description fix, not a body rewrite. The report prints both next to each
other, so a reader can tell "the model would have done it anyway" from "the
skill caused it", and the two shapes it separates are "fires and moves the
result" and "fires rarely, moves it when it does". A low trigger rate on the
prompts that name the task is a description problem, not a body problem, and
the report is what turns a release note into a decision about that description.
Timeouts and errors in one arm are harness or agent trouble for the effect
numbers; a read they left in the event log still counts for the trigger.

A skill's usefulness is a trend, not a run: keep the control arm, and compare
the report against the previous one pasted in a PR or release note — the only
durable copy, since a single run overwrites its results directory. The
combined table of several `--out` directories is the model comparison. Change
a description or a body only when the trigger rate or the effect moves.
Results older than the current `SKILL.md` are history, not evidence.

## CI

CI never calls a model. Two commands run there; neither needs a key. Both
need a JDK, the Clojure CLI, Maven artifacts, and `timeout(1)` (or
`gtimeout(1)` from GNU coreutils on macOS) — provided by `mise.toml` like the
rest of the toolchain, not by setup actions — so they live in their own CI job
with a `~/.m2` cache — not in `bin/check`, whose dependencies the hk
pre-commit hook runs on every commit. The adapter test also needs `jq`. The
price is that `mise-action` installs the JDK and the Clojure CLI in every job,
not only in `bench`; deleting them from `[tools]` would mean a per-job `mise
install` instead.

**`bench:check`** validates the scenarios themselves:

1. Parse every `case.edn`. `:skill` must exist under `.apm/skills/`, every
   `:condition` must name a skill directory, every case must name a `noskill`
   condition, and the fixture must exist.
2. Resolve every entry in `:versions` with `clojure -Sdeps`, so a typo or a
   dropped release fails here, not in a manual run.
3. Materialize the fixture for each version, without `solution/`, and run
   `:behavior` twice: against the untouched fixture, which must differ (a
   failing command, an `:avoid` violation, an `illegal` `:use` form, or a
   missing expected `:use` form), and against `fixture/solution/` with
   `fixture/solution-<version>/` merged on top and `{{version}}` substituted in
   both, which must pass. A check that passes on the stub measures nothing, and
   a check that fails on the solution is broken. The same step asserts that no
   materialized run directory contains `solution/`.
4. Score every materialized solution with the real scorer and assert the
   expected rules: each `:use` regex matches on versions at or above its
   `:min-version` and nowhere below, `:avoid` rules match nowhere, `:files`
   stay identical. A typo in a regex fails here, not during a paid model run.
5. Enforce the coverage table below. The table is machine-read with this
   column shape; every directory in `.apm/skills/` has a row, every row
   names a scenario, existing tests, or a deferral reason, and a deferral
   cannot hide a scenario that already exists under `bench/scenarios/`.

A case must have `:behavior` or a golden run in `bench/canned/`; a case
with neither is scored by nothing offline.

**`bench:test`** tests the harness, not a skill. Each entry in
`bench/canned/` is one canned run: a transcript, the final workdir snapshot
the scorer needs, and the `score.json` it must produce; the aggregate
`_report/` tree (`index.md`, `index.structure`, and one
`skills/<skill>.structure` per skill and `skills/<skill>/<task>.structure`
per task) is the golden for the local generator,
and `_public/` is the same golden for the public one. `index.md` is compared
exactly; a `.structure` file is the semantic view of its HTML page, so CSS and
class changes do not require an update. The `replay` adapter writes the canned
run instead of calling an agent, and the real scorer and both report modes
process it. A change to a regex, the version ordering, an aggregation, the
report content, or the public redaction fails here. No model, no key; the same
`~/.m2` cache and `jq` serve it.

Model runs are never in CI. `mise run bench:run` needs a model, a local
server or a key, takes minutes, costs money, and is non-deterministic; a
green CI run must not depend on it. CI proves the harness can tell a right
answer from a wrong one; a person runs it against a model, reviews the report,
and commits the public tree with `mise run bench:publish`.

## Coverage

| Skill              | Scenario                                | Verified by                   |
| ------------------ | --------------------------------------- | ----------------------------- |
| `clojure-versions` | `gate-config`, `review-trap`            | behavior, code, answer, files |
| `clojure-style`    | `rewrite-antipatterns`                  | behavior, code                |
| `clojure-testing`  | none: no scenario yet                   | —                             |
| `clojure-deps`     | none: no scenario yet                   | —                             |
| `clojure-tooling`  | none: no scenario yet                   | —                             |
| `clojure-babashka` | none: no scenario yet                   | —                             |
| `clojure-editing`  | none: the `form` CLI is tested directly | `clojure-editing:test`        |
| `clojure-repl`     | none: needs a live REPL and a free port | —                             |

The table is the contract `bench:check` enforces, parsed with the column
shape above: a row carries either a scenario, a pointer to existing tests, or
an explicit deferral with a reason. A skill added to `.apm/skills/` without
a row fails the check.
