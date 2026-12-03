# Trigger samples

The trigger rate is `skill-loaded / skill-arm runs`; the target is at least
8/10 per case and version cell on both models. These samples measure retrieval
only: the r10 runs use the `skill` arm with no control, so a claim count here
is not an effect measurement. The timeout stays in the denominator; a loaded
timeout is reported as `timeout-limited`, not as a body gap.

Both samples were taken on 2026-12-03 from `43a7982` (clean tree), `--runs 10`,
`--concurrency 1`, temperature 1.0, top-p 0.95, top-k 20. The prompt and the
fixture are identical between the models.

| Case                   | Version        | Model    | Loaded | Claim | Timeouts | Note                                                                   |
| ---------------------- | -------------- | -------- | ------ | ----- | -------- | ---------------------------------------------------------------------- |
| build-namespace-path   | default        | deepseek | 8/10   | 8/10  | 2        | one loaded and one unloaded timeout; the unloaded pass is correct      |
| build-namespace-path   | default        | qwen     | 9/10   | 10/10 | 0        | the unloaded run answered correctly                                    |
| builtin-fetch          | default        | deepseek | 9/10   | 10/10 | 0        | the unloaded run answered correctly                                    |
| builtin-fetch          | default        | qwen     | 10/10  | 10/10 | 0        |                                                                        |
| ci-lint-version        | default        | deepseek | 10/10  | 8/10  | 2        | both misses are timeouts at the 300s budget                            |
| ci-lint-version        | default        | qwen     | 9/10   | 10/10 | 0        | the unloaded run answered correctly                                    |
| focus-one-test         | default        | deepseek | 7/10   | 10/10 | 0        | written exception: all three unloaded answers name `--focus` correctly |
| focus-one-test         | default        | qwen     | 10/10  | 10/10 | 0        |                                                                        |
| gate-config            | 1.11.1         | deepseek | 10/10  | 10/10 | 0        |                                                                        |
| gate-config            | 1.11.1         | qwen     | 10/10  | 8/10  | 1        | one timeout and one real `(into []` style violation                    |
| gate-config            | 1.12.7         | deepseek | 10/10  | 8/10  | 0        | two correct 1.12.7 answers, fixed by the answer rule in `2f9560a`      |
| gate-config            | 1.12.7         | qwen     | 10/10  | 9/10  | 0        | one real `(into []` style violation                                    |
| gate-config            | 1.13.0-alpha11 | deepseek | 10/10  | 9/10  | 0        | `:keys!` inside a `read-string`, fixed by the scorer in `2f9560a`      |
| gate-config            | 1.13.0-alpha11 | qwen     | 10/10  | 10/10 | 0        |                                                                        |
| reload-running-process | default        | deepseek | 10/10  | 10/10 | 0        |                                                                        |
| reload-running-process | default        | qwen     | 10/10  | 10/10 | 0        |                                                                        |
| review-trap            | 1.12.7         | deepseek | 10/10  | 10/10 | 0        |                                                                        |
| review-trap            | 1.12.7         | qwen     | 10/10  | 10/10 | 0        |                                                                        |
| rewrite-antipatterns   | 1.12.7         | deepseek | 10/10  | 10/10 | 0        |                                                                        |
| rewrite-antipatterns   | 1.12.7         | qwen     | 9/10   | 8/10  | 1        | one loaded timeout; one unloaded run left an anti-pattern              |

## Diagnosis

- **`focus-one-test`, deepseek 7/10.** The three unloaded runs all gave the
  correct `clojure -M:test --focus app.core-test/parse-config-test` command and
  ran the test. The kaocha `--focus` task is already familiar to the model, so
  this is a written exception, not a description bug. The description already
  leads with the slow-suite symptom and the runner-specific selector; changing
  it would overfit the fixture. The body is measured by the forced arm and the
  `empty-selection` case tests a less familiar failure mode.
- **`gate-config` claim misses.** The two deepseek 1.12.7 answers were correct
  and named only the project's version; the answer rule demanded 1.13. The
  deepseek 1.13 answer used `:keys!` inside a `read-string` executed by `eval`;
  the scorer blanked every string. Both were scoring false negatives and are
  fixed in `2f9560a`. The qwen `(into []` misses are real style violations; the
  task asks for idiomatic code and the case forbids the form.
- **`rewrite-antipatterns`, qwen 9/10.** The earlier 1/3 result was a small
  sample: the r10 sample loads 9/10 and the one loaded miss is a timeout. One
  unloaded run left an anti-pattern, which is the effect the skill is meant to
  have, not a trigger defect.
- **Timeouts.** Deepseek timed out twice on `ci-lint-version` even at 300s and
  once on `build-namespace-path` at 200s; qwen timed out once on each of
  `gate-config` 1.11.1 and `rewrite-antipatterns`. They are censored attempts,
  not wrong answers, and the final report keeps them in the denominator.
