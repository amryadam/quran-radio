# Testing

Definition of Done, why CI runs zero tests, local verification discipline, `scripts/verify`, and where manual test reports live.

## Definition of done

Before merging a work branch into `dev` or claiming a task is complete:

- Run the relevant unit and integration tests locally and confirm every case passes.
- If `scripts/verify` exists and is executable, run it and confirm it passes (`.githooks/pre-push` also executes it automatically on pushes to `dev`).
- Run the comment-standards self-tests and repository scan:

```bash
python3 scripts/test/comment_standards_test.py
python3 scripts/comment-standards-check.py
```

- Run the git flow check and `shellcheck` on any modified shell scripts or hooks:

```bash
bash scripts/flow-check
```

- Update any living documentation under `docs/` or `docs/features/` contradicted or outdated by the change in the same commit.

## Why CI runs zero tests

`.github/workflows/flow.yml` runs a single fast job (`checks` on `pull_request`, `branch-checks` on `push`) designed to finish quickly without downloading heavy test containers or installing `apt-get` packages:

- Git flow validation (`bash scripts/flow-check`)
- Comment-standards self-tests, repository scan, and monotonic baseline ratchet check on PRs
- `shellcheck` across tracked shell scripts and hooks
- Stack manifest detection and fast compile, typecheck, or lint only (no unit or integration tests)

Keeping tests local avoids slow CI queues and test-container resource limits while still catching flow, shell, comment, and compilation errors on every branch push and pull request.

## Local verification and `scripts/verify`

Running the test suite is a local engineering duty.
To enforce local tests or extra checks automatically before anything reaches `origin/dev`, add an executable `scripts/verify` script to the repository.
`.githooks/pre-push` detects an executable `scripts/verify` and runs it on every push to `dev` (stopping the push if it exits non-zero).

## Unit vs. integration test split

Keep fast, isolated unit tests separate from integration tests that start databases, brokers, or external processes so developers and agents can run fast feedback loops continuously and full integration suites before integrating into `dev`.
Report the exact scope and command output when summarizing verification results.

## Manual test runs

Store manual verification reports, API curl transcripts, and browser/UI test-run evidence under `docs/dev/test-runs/` using filenames of the form `YYYY-MM-DD-HHMM-<topic>.md`.
