# Canned runs

Test fixtures, not benchmark results to read: one directory per replayed run.
The `replay` adapter writes the canned run instead of calling an agent, and the
real scorer and report generator process it. `bench:test` compares each
produced `score.json` with `expected/score.json` and the aggregate report trees
with `_report/` and `_public/` (`index.md`, `index.structure`, one
`skills/<skill>.structure` per skill, and one
`skills/<skill>/<task>.structure` per task; all regenerated and reviewed with
`bench:test -- --update`). `_report/` is the local renderer and `_public/` the
publication-safe one. `index.md` is compared byte for byte; a `.structure`
file is a normalized view of its HTML page with comments, CSS, JavaScript, and
class/style attributes dropped, so a visual change does not churn the golden.
The golden report is rendered without filesystem links because the replayed
artifacts live in a temporary directory; the public golden uses a fixed
repository URL and date. The report unit tests cover link generation.

An entry holds `entry.edn` (`:case`, `:version`, `:condition`, `:run`), an
optional `snapshot/` copied onto the materialized fixture (the agent's
edits), `answer.md` printed on stdout, optional `events.jsonl` and
`transcript.jsonl` (the adapter copies them to the log paths), and an
optional `exit-code` (124 simulates a timeout).
