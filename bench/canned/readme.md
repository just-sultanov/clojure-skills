# Canned runs

One directory per replayed run: the `replay` adapter writes the canned run
instead of calling an agent, and the real scorer and report generator
process it. `bench:test` compares each produced `score.json` with
`expected/score.json` and the aggregate report with `_report/report.md`
(both regenerated and reviewed with `bench:test -- --update`).

An entry holds `entry.edn` (`:case`, `:version`, `:condition`, `:run`), an
optional `snapshot/` copied onto the materialized fixture (the agent's
edits), `answer.md` printed on stdout, optional `events.jsonl` and
`transcript.jsonl` (the adapter copies them to the log paths), and an
optional `exit-code` (124 simulates a timeout).
