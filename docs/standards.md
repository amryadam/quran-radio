# Engineering standards

Posture, stack conventions, the Code Comments Standard, and automated checks for Quran Radio, an Android app in Kotlin.

## Posture

- Target the current stable toolchain for Kotlin and Android; avoid defending obsolete compatibility floors.
- Delete unused code rather than deprecating it, and migrate call sites directly instead of adding compatibility shims or fallback wrappers unless a task explicitly requires one.
- Keep configuration explicit and validated at startup rather than reading ad hoc environment variables across modules.

<!-- STACK_STANDARDS_START -->
## Stack conventions (Kotlin and Android)

### Shape of the code

- **One module, one class that connects:** `AppGraph` makes every part and hands it what it needs.
  There is no dependency injection library.
- **Decide in pure Kotlin, act at the edge:** rules live in classes without Android imports, such as `RadioMachine`, `BootStart` and `CairoTime`.
  Android stays behind a small interface that a test can replace.
- **Clocks are handed in:** use `Clocks` or a function, never `Instant.now()` or `SystemClock` inside a rule.
- **Facts first, words last:** view models and readers give facts, and a plain function turns them into texts through `RadioTexts`.
- **State is a `StateFlow` of an immutable data class**, and only its owner can write it.
- **A new library needs a reason:** use what Android already has, such as `org.json` and `HttpURLConnection`, before adding one.

### Android rules

- **Main thread:** no disk and no network.
  Blocking work runs on `Dispatchers.IO`, and saved values are loaded once and then answered from memory.
- **Broadcasts:** a receiver that starts work holds its broadcast with `holdWhile`.
  `BootReceiver` holds its own, because it may have to wait for the unlock.
- **Before the unlock:** only `BootReceiver` runs, and it touches no normal storage.
- **Android 9 comes first:** `minSdk` is 28.
  Guard a newer API with `Build.VERSION.SDK_INT`, or use the AndroidX version of it.
- **Work only for something shown or heard:** collect flows with the lifecycle of the page, and release players, callbacks and timers when their reason ends.
- **Files:** write to a second file and rename it, because the car can lose power at any moment.
- **Requests:** set timeouts, a size limit and the user agent `QuranRadio/1.0`.
  Never log an address or the message of an exception, only its class name.
- **Texts:** every string is in `values/` and `values-ar/`, and is read through `RadioTexts`, not from the context of the car.
- **Colours:** every colour is in `res/values/colors.xml`, for night and for day.
  Only the icon drawings are plain white.

### Files and style

- Every Kotlin source file starts with `// SPDX-License-Identifier: GPL-3.0-only`.
  XML, Gradle, TOML, properties, shell and Python files carry the same line in their own comment form.
- The code style is `official`, set in `gradle.properties`.
- Versions stand only in `gradle/libs.versions.toml`.
- Limits and times are named constants beside the code that uses them.
- A test name is a sentence in camel case, such as `aStoppedRadioLeavesNothingRunning`.

### Comment syntax and limits

- **KDoc (`/** */`) for types and functions:** one or two plain sentences that say what it does or guarantees now.
  Leave it out where the name says it all.
- **Line comments (`//`) for a reason that the code cannot show**, such as a habit of Android 9 or of a car.
- **Structure:** use a fenced `text` block of at most 68 columns for a diagram, and a Markdown table for a decision matrix.
- **The scanner does not read `.kt` and `.kts` files.**
  All rules below still hold for them, and a reviewer checks them.
<!-- STACK_STANDARDS_END -->

## Comments

Every code comment must be self-contained: a reader with only the code in front of them understands the contract without opening another document or wading through walls of prose.

### 1. Summary first, plain English

Open every doc comment with 1–2 direct sentences stating what the type, function, or module does or enforces right now.
Lead with the contract, not backstory, literary framing, or refactor history.

### 2. ASCII diagrams for flow, pipelines, state machines, and locking

Use ASCII diagrams whenever explaining a request or filter pipeline, lifecycle state machine, transaction sequence, lock hierarchy, or concurrency race.
Use plain ASCII box and arrow characters (`->`, `+--`, `|--`, `|`, `-`) — never Unicode box-drawing glyphs (`U+2500`–`U+257F`, such as `┌`, `─`, `│`).
Keep every content line inside a diagram strictly at most 68 columns (after stripping any comment prefix and one leading space, with tabs expanded to 8-column stops) so diagrams render cleanly without soft-wrapping.

```text
Request  -> auth -> validate -> handler -> serialize
         <- problem mapper    <- domain error
```

### 3. Decision and truth tables for branching rules

Use structured tables (or lists where the language's doc renderer does not support tables) for decision matrices, precedence layers, and state-by-route behaviour instead of multi-paragraph conditionals.
Reserve diagram blocks for flow diagrams, pipelines, lock orders, state machines, and snippets; ASCII `---+---` tables inside code or `<pre>` diagram blocks are rejected where structured tables exist.

### 4. Structured contract headers

On non-trivial services, handlers, filters, repositories, and helpers, place short labeled lines right below the summary when applicable:

```text
Transaction: opens write tx | requires caller tx | outside tx
Locking: row lock acquired before state mutation
Lifecycle: initialized once at startup before serving traffic
Preconditions: caller validates tenant and auth context
Guarantees: atomic state transition before returning
Side effects: mutates session state and emits audit event
Throws: domain validation error when input violates invariant
```

### 5. Coordinator-level overview, not repeated helper essays

Place the module or feature architecture diagram once on the coordinator type, service, or package doc.
Private helpers document only local, non-obvious invariants instead of repeating the surrounding subsystem's architecture.

### 6. Numbered step landmarks in orchestrating methods

In multi-step orchestrating methods (~25+ lines with distinct phases), place brief numbered phase markers (`// 1. ...`, `// 2. ...`, or `# 1. ...` in Python/shell) in the method body so readers can trace execution order directly in the code.

### 7. Concrete input -> output examples for transforms and parsers

For normalizers, formatters, URL/domain matchers, and parsers, show 1–3 concrete `input -> output` examples instead of prose edge-case paragraphs:

```text
Examples: " a@b.com " -> "a@b.com", "   " -> null, null -> null.
```

### 8. Proportional length and explicit bans

| Code complexity | Target comment size |
| --- | --- |
| Self-evident getters, trivial types, 1-line pass-throughs | 0–2 lines (remove noise rather than padding) |
| Small helpers with one non-obvious invariant | 1–5 lines (plus 1-line `Examples:` if transform) |
| Complex coordinators, services, filters, repositories | Concise summary + `<= 68`-col ASCII diagram or structured table + contract labels |

Explicitly banned across all source comments and across every living document under `docs/` (and `CLAUDE.md` / `README.md`):

- **Spec, task, and ADR locators:** never point at another document instead of stating the rule itself — locators such as `spec §4`, `Task 11`, `D16 §3`, `SP4b`, `grilling D7`, `§3 R5`, `ADR-3`, or links to specific dated/numbered files under `docs/dev/` (e.g. `docs/dev/plans/001`) are forbidden. <!-- locator-example -->
  Write the rule or concept the decision protects, never the ticket, task, or design doc that introduced it.
  Naming `docs/dev/` folders or template patterns (such as `docs/dev/plans/YYYY-MM-DD-<topic>.md`) remains allowed, and any documentation line that must quote a banned locator example ends with `<!-- locator-example -->`.
- **Refactor and git history:** do not narrate history (*"Split out of FooService"*, *"added in..."*, *"replaced the placeholder"*); describe the code as it is now.
- **Debugging diaries and deleted-code postmortems:** never write *"Measured, not reasoned"*, *"Measured instead of argued"*, *"was written first"*, *"dead code and is gone"*, or paste test stdout tables into comments.
- **ALL-CAPS emphasis on ordinary words:** never capitalize ordinary prose words (`never`, `always`, `must`, `only`, `before`, `after`, `not`, `would`, `inside`, `both`, `all`, `important`, `warning`) for emphasis.
  Real acronyms, HTTP methods, SQL clauses, and constants (`SQL`, `UTC`, `HTTP`, `JWT`, `UUID`, `GET`, `POST`) remain uppercase.
- **Stale symbol references:** never keep backticked or doc-linked parameter, field, or method names that no longer exist.
- **Zero unrelated code edits during comment rewrites:** do not add, remove, or reorder imports, code statements, or bindings during comment-only commits.

## Automated checks

`python3 scripts/comment-standards-check.py` is a zero-dependency Python 3 scanner that enforces the mechanical comment rules locally and in `.github/workflows/flow.yml`:

```bash
python3 scripts/test/comment_standards_test.py   # run scanner fixture suite
python3 scripts/comment-standards-check.py         # scan all tracked/unignored files
python3 scripts/comment-standards-check.py FILE... # scan specific files
```

Rules have names rather than numbers:

| Rule | Checked surfaces | Mechanical check |
| --- | --- | --- |
| `locator` | Comments in all scanned files, plus living docs (`CLAUDE.md`, `README.md`, `docs/**/*.md` excluding `docs/dev/**`) | Refuses spec, task, ADR, and specific `docs/dev/` file locators |
| `prose-wall` | Doc comments, block comments, and runs of `//` or `#` lines in Java, TS/JS, Python, and Go | Rejects long prose runs lacking diagrams, tables, lists, contract labels, `@param` tags, or docstring sections |
| `diary` | Comments in Java, TS/JS, Python, and Go | Rejects debugging-diary and deleted-code postmortem cliches |
| `doc-structure` | Doc comments in Java, TS/JS, Python, and Go | Enforces `<= 68`-col diagram width, bans Unicode box glyphs (`U+2500..U+257F`), bans ASCII tables inside diagram blocks (except Go), and checks Javadoc HTML tag balance |
| `all-caps` | Comments in TS/JS | Flags uppercase emphasis words (held in review for Java, Python, Go, and shell where SQL/env constants overlap) |

When onboarding an existing repository with pre-existing violations, `python3 scripts/comment-standards-check.py --write-baseline` writes `scripts/comment-standards-baseline.txt` (`<relpath> <rule> <count>`).
Counts form a monotonic shrinking ratchet: `--write-baseline` lowers counts as files are cleaned up and never raises an existing count, and `flow.yml` fails pull requests that increase or add baseline entries compared to the target branch.
