# Security

## Supported versions

Fixes land on the latest release; use the newest tag.

## Reporting

Report a vulnerability privately through GitHub's
[private vulnerability reporting][advisories].
Do not open a public issue for an unfixed problem.
Include the affected version, the file, and what an agent or user would have
to do to hit it. Please give a reasonable window for a fix before disclosing.

## Scope

The package contains instructions rather than executable code. The risks are
therefore about what those instructions make an agent do: a rule that
encourages destructive shell commands, a reference that leaks credentials, or
a package copy that diverges from the published source. Report those the same
way. Dependency and CI issues (APM, GitHub Actions, the toolchain) are in
scope too.

[advisories]: https://github.com/just-sultanov/clojure-skills/security/advisories/new
