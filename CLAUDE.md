# quran-radio

## What it is

Unofficial Android car app that plays the live Quran radio from Cairo and gives way to calls, directions and CarPlay music (stack: `generic`).

Documentation in this repository has two tiers:

- **Tier 1 (living reference docs)** live in [docs/](docs/README.md) and describe how the system works right now.
  Update living docs in the same commit as the code change they describe; a document that contradicts the code is a defect.
- **Tier 2 (development docs)** live in [docs/dev/](docs/dev/README.md) (`specs/`, `plans/`, `test-runs/`, `adrs/`) and hold point-in-time working artifacts.
  Save Superpowers design specs to `docs/dev/specs/YYYY-MM-DD-<topic>-design.md` and implementation plans to `docs/dev/plans/YYYY-MM-DD-<topic>.md` (never `docs/superpowers/`).

[docs/README.md](docs/README.md) is the index.
[AGENTS.md](AGENTS.md) is a three-line pointer back to this file.

## Posture

- Use the current stable toolchain for `generic`.
- Delete obsolete code rather than deprecating it, and migrate call sites rather than keeping compatibility wrappers.
- Keep configuration explicit and bound rather than reading environment variables ad hoc across modules.

## Where things are

| Folder or file | Holds |
| --- | --- |
| `docs/` | Tier 1 living reference docs (`architecture`, `standards`, `testing`, `development`, `release`, `issues`) |
| `docs/features/` | One doc per feature or module, each opening with `## Invariants` |
| `docs/dev/` | Tier 2 development docs (`specs/`, `plans/`, `test-runs/`, `adrs/`) |
| `.githooks/` | Local git hooks enforcing the sequential `feature -> dev -> main` flow |
| `.claude/settings.json` | Agent `PreToolUse` Bash guard (`scripts/guard`) and `SessionStart` hook setup |
| `.github/workflows/` | CI workflows (`flow.yml`, `after-the-fact.yml`, `cleanup-merged-branch.yml`, `image.yml`, `release.yml`) |
| `.github/ISSUE_TEMPLATE/` | Structured issue forms (`bug`, `feature`, `task`, `docs`) |
| `scripts/` | Flow checks, comment standards scanner, release notes, label setup, and git guard |
| `Dockerfile` | Container image build (`linux/arm64`) |

## Documentation index

| Read it before you | Doc |
| --- | --- |
| Change module boundaries, runtime topology, or layout | [docs/architecture.md](docs/architecture.md) |
| Write code, format comments, or add checks | [docs/standards.md](docs/standards.md) |
| Run tests or claim a task is done | [docs/testing.md](docs/testing.md) |
| Branch, use worktrees, merge into `dev`, or promote `main` | [docs/development.md](docs/development.md) |
| Understand SemVer tags, hotfixes, GHCR images, or releases | [docs/release.md](docs/release.md) |
| Open, label, triage, or close an issue | [docs/issues.md](docs/issues.md) |
| Change a feature or module's internals | [docs/features/](docs/features/) |

## Non-negotiables

- **Sequential `feature -> dev -> main` flow.**
  Keep the main checkout on `dev` and do all work in git worktrees branched off `origin/dev` (`feature/`, `fix/`, `chore/`, `docs/`).
  Merge work branches into `dev` with `git merge --no-ff` (never fast-forward, squash, or rebase-merge).
  Promote `dev -> main` through a pull request merged with a merge commit only (`gh pr merge <n> --merge`), and only when the user explicitly asks to promote.
  Never pass `-d` or `--delete-branch` to `gh pr merge`, never push directly to `main`, never force-push, never use `--no-verify`, and never create, move, or delete `v*` tags.
  See [docs/development.md](docs/development.md) for hotfixes and reverts.
- **Living docs stay truthful.**
  Fix any doc contradicted by your change in the same commit.
  When a feature or module gains its first real code, create its doc under `docs/features/` opening with `## Invariants` in that same commit.
- **Comments pass the standard.**
  Write self-contained, visual, contract-first comments and obey the bans in [docs/standards.md](docs/standards.md#comments).
  Every change must pass `python3 scripts/comment-standards-check.py` with zero new violations.
- **Issues are not opened unasked.**
  Report problems found during work to the user instead of opening GitHub issues unless asked.

## Before you finish

Each requirement is detailed in [docs/testing.md](docs/testing.md#definition-of-done):

- Run relevant unit and integration tests locally and confirm they pass (CI runs zero tests).
- If `scripts/verify` exists and is executable, confirm it passes (it also runs on `pre-push` to `dev`).
- Run `python3 scripts/test/comment_standards_test.py` and `python3 scripts/comment-standards-check.py` with zero new violations.
- Run `bash scripts/flow-check` on your branch and `shellcheck` on any modified shell scripts.
- Update living docs under `docs/` and `docs/features/` in the same commit as the code.
