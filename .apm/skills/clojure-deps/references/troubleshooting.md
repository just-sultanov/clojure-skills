# Dependency troubleshooting

Diagnosing classpath, resolution, repository, tool, and build failures.
Format rules are in [deps-edn.md](deps-edn.md); commands are in
[cli.md](cli.md).

## First moves

```bash
clj --version                 # CLI version, not the language version
clj -Spath                    # final classpath
clj -Stree                    # selected versions and why
clj -Sverbose                 # config dir, cache dir, deps sources
clj -X:deps list              # libs with versions and licenses
```

Read the error before changing `deps.edn`: a missing namespace, a selected
version, and a download failure have different fixes.

## The classpath is stale

Symptom: a dep was added, removed, or changed, but the run behaves as before.

- The CLI caches the classpath in `./.cpcache` (or the config directory's
  `.cpcache`). It should notice a changed `deps.edn`; when it does not, delete
  the cache or run `clj -Sforce -Spath`.
- `-Spath` prints the current result; `-Sverbose` names the cache file in use.
- Never commit `.cpcache/`; never edit it by hand.

## The wrong version is selected

Symptom: `-Stree` shows a version other than the one declared.

- A top-level `:deps` version always wins over a transitive one. Add the
  version there rather than fighting resolution.
- Otherwise the newest selected version wins. Use `-Stree` to find which lib
  pulls the other version, then add an `:exclusions` entry there, or an
  `:override-deps` in an alias when a whole run must pin it.
- `clj -X:deps tree :aliases '[:test]'` shows the tree with that alias, which
  often differs from the default tree.
- Two versions of one lib on the classpath mean a `-Scp` or a hand-built
  classpath is in play; remove it.

## A Maven artifact cannot be downloaded

- Confirm the coordinate: `group/artifact`, `:mvn/version`, and any
  `$classifier` in the lib name.
- A private repo must be declared in the top-level `:mvn/repos`; repositories
  inside dependency poms are ignored.
- Credentials, proxies, and headers come from `~/.m2/settings.xml`, keyed by
  the same id as the repo name.
- `http://` repos are refused unless `CLOJURE_CLI_ALLOW_HTTP_REPO` is set;
  prefer https.
- A partial download stays in `~/.m2/repository`; delete that artifact's
  directory and retry. Check `:checksum` policy if a checksum fails.
- `clj -X:deps find-versions :lib group/artifact` lists what the repositories
  actually publish.

## A git dep fails to resolve

- Without `:git/tag`, `:git/sha` is the full 40-character sha. With a tag, a
  short sha is allowed but the tag and sha must name the same commit.
- A branch, `HEAD`, or a moving ref is not supported; use a sha.
- The lib prefix infers the URL only for the documented hosts; otherwise set
  `:git/url` explicitly.
- Private repos use your ssh identity. `GITLIBS_DEBUG=true` shows the git
  commands; `GITLIBS` moves the `~/.gitlibs` cache.
- A monorepo dep needs `:deps/root` to point at the directory holding its
  manifest.

## The classpath stops on a prep error

Message: `The following libs must be prepared before use: [...]`.

- Run `clj -X:deps prep`; it invokes each lib's `:deps/prep-lib` alias and
  function and checks the `:ensure` directory.
- Prep is once per lib version per machine. If it keeps reappearing, the
  `:ensure` path is wrong or the prep function does not create it.

## A local dep resolves to the wrong root

- `:local/root` is relative to the project directory, not to the shell's
  current directory after a `cd`.
- A directory dep needs `deps.edn` or `pom.xml`; a jar dep is a single file.
- Use `:deps/manifest` only when auto-detection picks the wrong manifest, and
  `:deps/root` for a subdirectory.

## `-T` cannot see the project

Symptom: a tool function cannot require a project namespace or read a project
dep.

- By design: `-T` removes the project `:deps` and replaces paths with `.`. Pass
  the paths or data the tool needs, or use `-X` for a function that belongs to
  the project.
- `:exec-fn` in a tool alias is ignored; name the function on the command
  line.
- An installed tool is not updated when `deps.edn` changes; reinstall or use a
  project tool alias.

## `-X` fails before the function runs

- No function: pass `a/fn` or set `:exec-fn` in the alias.
- Unqualified symbol with no `:ns-default`: add it, or qualify the symbol.
- Arguments look wrong: after `-X`, edn rules apply. Quote strings, vectors,
  maps, sets, and lists; use key paths for nested keys and put a trailing map
  last.
- A `-S` or `-J` option after `-X` is passed to the function, not the CLI.
  Move it before `-X`.

## `-M` runs the wrong main

- `:main-opts` takes the last alias's value; it does not accumulate.
- Args after `-M` append to the alias's `:main-opts`. If both name a
  namespace, the later one wins.
- Running `clj script.clj` without `-M` uses the deprecated implicit main;
  write `clj -M script.clj`.

## Java or the CLI is not found

- The CLI looks for `$JAVA_CMD`, then `java` on `PATH`, then
  `$JAVA_HOME/bin/java`. `clj -h` succeeding means Java was found.
- The CLI version is not the language version. `clj --version` prints the CLI;
  the language comes from the `org.clojure/clojure` dep and the root deps.
- `CLJ_CONFIG` and `XDG_CONFIG_HOME` move the user config; `CLJ_CACHE` and
  `XDG_CACHE_HOME` move the non-project cache.

## `add-lib` changed the REPL but not the project

- `add-lib`, `add-libs`, and `sync-deps` change the running basis only. Copy
  the coordinate into `deps.edn` when it must survive; the REPL workflow is in
  `clojure-repl`.
- After a restart the project `deps.edn` is authoritative again.

## A path outside the project warns

- `:paths` entries must stay under the `deps.edn` root. A sibling project is a
  `:local/root` dependency. Absolute paths work but are deprecated for source
  paths.
