# Project embedding

How a product repo adopts this skill's rules when the skill itself is not
installed there. The commands live in [commands.md](commands.md); the loop in
`SKILL.md`.

## AGENTS.md

One short paragraph:

```text
Structural edits go through the clojure-editing skill's `clj-form` script:
address one form, send the new text. Token edits go through Edit, then run
`bb <skill>/scripts/clj_form.clj check <file>`. A non-zero exit means fix the
address or the payload, not bypass the tool.
```

## Rights and scope

The script edits the path it is given and nothing else. It does not enforce
repository ownership or review rules: the embedding project decides who may
edit which paths and how changes are reviewed. Keep the script and its config
inside the project. When an edit would touch a path outside the project root,
stop and confirm the exception rather than widening the tool's scope.

## Optional hook

An optional `PostToolUse` hook on `Edit` and `Write` for `*.clj`, `*.cljs`,
and `*.cljc` can run `check` on the file. When `bb` or the script is missing,
warn once per session and stay silent afterwards. Do not add parinfer: it
rewrites from indentation and hides the real error.
