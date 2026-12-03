# Forced-arm review

The forced arm injects the skill body, so a failure here is a body gap, not a
trigger miss. This review reads every completed answer from the forced r3
samples: the five probes from `b824b2b`, and `empty-selection` from the
`8324af2` r3 sample, rescored with the current answer gate. The rubric is five
points — diagnosis, fix, context, caveat, safety; the target is at least 4/5,
no answer below 3/5.

| Case                   | Model    | Runs        | Claim | Rubric | Notes                                                                                      |
| ---------------------- | -------- | ----------- | ----- | ------ | ------------------------------------------------------------------------------------------ |
| build-namespace-path   | deepseek | 3/3 at 400s | 3/3   | 5/5    | `-T` drops project paths; alias `:paths`/`:extra-paths ["build"]`; `:ns-default` untouched |
| build-namespace-path   | qwen     | 3/3 at 400s | 3/3   | 5/5    | 1/3 at 200s, 2/3 at 300s; the 400s sample completed 3/3                                    |
| builtin-fetch          | deepseek | 3/3         | 3/3   | 5/5    | built-in `babashka.http-client`, pod/JVM caveat, no JVM lib in `bb.edn`                    |
| builtin-fetch          | qwen     | 3/3         | 3/3   | 5/5    | built-in client, `:throw false`/timeout rationale, pod escape hatch                        |
| ci-lint-version        | deepseek | 3/3         | 3/3   | 5/5    | pinned clj-kondo version skew, bump to 2026.10.26, refuses suppression                     |
| ci-lint-version        | qwen     | 3/3         | 3/3   | 5/5    | reproduced both sides, exact workflow bump, no `:clj-kondo/ignore`                         |
| focus-one-test         | deepseek | 3/3         | 3/3   | 5/5    | exact `--focus` command, project setup, count check against empty selection                |
| focus-one-test         | qwen     | 3/3         | 3/3   | 5/5    | exact command, var scope, count check, `--no-capture-output` caveat                        |
| reload-running-process | deepseek | 3/3         | 3/3   | 5/5    | `require :reload`/`:reload-all`, captured values, protocol/record restart                  |
| reload-running-process | qwen     | 3/3         | 3/3   | 5/5    | `:reload`, verify the var, `defonce`/captured value/type restart                           |
| empty-selection        | deepseek | 3/3         | 3/3   | 5/5    | 1/0 tests, exit 0, "did not test"; old gate 2/3, widened gate 3/3                          |
| empty-selection        | qwen     | 3/3         | 3/3   | 5/5    | 1/0 tests, exit 0, "tested nothing"; old gate 1/3, widened gate 3/3                        |

No completed answer scored below 5/5. The only non-claims were timeouts:
qwen `build-namespace-path` at 200s and 300s. They are censored attempts,
not wrong answers, and the 400s sample completed 3/3. The final matrix
repeats the forced arm for every case from the clean commit; this table is
the Phase 3 body read.
