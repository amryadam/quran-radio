# Development

How to set up and build the app, the sequential `feature -> dev -> main` workflow, the guardrails, and what GitHub does not check.

## Prerequisites

These tools must be installed:

| Tool | Minimum version / requirement | Purpose |
| --- | --- | --- |
| JDK | 21 | Gradle, the app and its tests |
| Android SDK | Platform 37.1 and build tools 37.0.0 | Compiling, lint, and the release |
| `git` | 2.38 or newer | Worktrees and `--path-format=absolute --git-common-dir` |
| `gh` | Authenticated with `repo` and `workflow` scopes | Pull requests, labels, `tools/publish.sh`, and workflow runs |
| `python3` | 3.10 or newer | `scripts/comment-standards-check.py` and `tools/update_json.py` |
| `jq` | Current stable | `scripts/guard`, `scripts/after-the-fact`, `scripts/github-settings.sh` |
| `shellcheck` | Current stable | Local and CI linting of shell scripts and hooks |

Set `JAVA_HOME` to the JDK, and `ANDROID_HOME` to the folder of the Android SDK.
The hook before a push to `dev` needs both too.
Android Studio, or the `sdkmanager` of the "Android SDK Command-line Tools", installs the two packages of the SDK.
If one is missing and the licences of the SDK are accepted, Gradle loads it by itself.

## Build

| Command | Result |
| --- | --- |
| `bash scripts/lint.sh` | Compiles the app and its unit tests, as GitHub does |
| `./gradlew :app:assembleDebug` | `app/build/outputs/apk/debug/app-debug.apk`, which never looks for updates |
| `./gradlew :app:assembleRelease` | The small release APK, signed only on the computer with the signing key |
| `scripts/verify` | All checks before a push to `dev` |

A debug APK cannot replace an installed release, because its key is another one.
The tests are described in [testing.md](testing.md), and a release in [release.md](release.md).

## First-clone setup

Git does not clone local repository configuration.
Run `install-hooks` once after cloning:

```bash
bash scripts/install-hooks
```

`scripts/install-hooks` is safe to run again and configures three local settings across the main checkout and all linked worktrees:

```bash
git config --local core.hooksPath "<main-checkout>/.githooks"
git config --local branch.dev.mergeoptions "--no-ff"
git config --local pull.ff "only"
```

Setting `pull.ff` to `only` ensures `git pull` on a stale `dev` fast-forwards cleanly instead of creating a merge commit because of `branch.dev.mergeoptions`.
`install-hooks` also restores execute permissions on every file under `.githooks/`.

For AI agent sessions, `.claude/settings.json` registers two hooks automatically:

- `SessionStart`: runs `bash "$CLAUDE_PROJECT_DIR/scripts/install-hooks" --quiet`.
- `PreToolUse` (`Bash`): runs `bash "$CLAUDE_PROJECT_DIR/scripts/guard"` before any Bash command executes.

## Sequential branching workflow

```text
worktree (feature/fix/chore/docs)
  --[--no-ff merge or PR]--> dev
    --[merge-commit PR]--> main --[owner v* tag]--> release

hotfix/* (from newest v* tag, or main if none)
  --[merge-commit PR]--> main --[owner v* tag]--> release
                           |
                           +--[--no-ff back-merge]--> dev
```

The main checkout stays on `dev`.
Git refuses to check out `dev` in a second worktree, so work happens in linked worktrees and integrations into `dev` happen in the main checkout.

### Allowed branch names

Every work branch must match `^(feature|fix|chore|docs|hotfix)/([0-9]+-)?[a-z0-9]+(-[a-z0-9]+)*$`.

| Prefix | Cut from | Merged into | Purpose |
| --- | --- | --- | --- |
| `feature/` | `origin/dev` | `dev` (`--no-ff`) | New behaviour |
| `fix/` | `origin/dev` | `dev` (`--no-ff`) | Bug fix or revert |
| `chore/` | `origin/dev` | `dev` (`--no-ff`) | Refactor, CI, tooling, deps |
| `docs/` | `origin/dev` | `dev` (`--no-ff`) | Reference docs |
| `hotfix/` | Newest stable `v*` tag (or `origin/main` before first tag) | `main` (merge-commit PR), then `main` back-merged into `dev` (`--no-ff`) | Urgent production fix |

### 1. Start a work branch in a worktree

Never edit files directly on `dev` or `main`.
Create a linked worktree off `origin/dev`:

```bash
git fetch origin
git worktree add ../quran-radio-<slug> -b <type>/<issue>-<slug> origin/dev
```

Commit small, focused changes inside the worktree.
Include `Refs #<issue>` in commit bodies, and `Closes #<issue>` on the final commit when closing an issue.

### 2. Integrate into `dev`

From the main checkout on `dev`, fast-forward `dev` to `origin/dev` first, then merge with `--no-ff` and push:

```bash
git fetch origin
git merge --ff-only origin/dev
git merge --no-ff <branch> -m "Merge branch '<branch>' into dev"
git push origin dev
```

Never fast-forward a work branch into `dev`, never squash-merge, and never rebase-merge.
`.githooks/pre-push` runs `scripts/verify` before it allows `git push origin dev`, and [testing.md](testing.md#the-check-before-a-push) says what that does.

### 3. Clean up the worktree and branch

Once merged into `dev`, remove the worktree and delete the local (and any remote) work branch:

```bash
git worktree remove ../quran-radio-<slug>
git branch -d <branch>
git push origin --delete <branch>   # only if the branch was pushed to origin
```

To archive an abandoned unmerged branch before deleting it, push a ref under `refs/archive/<branch>` first.

### 4. Promote `dev` to `main`

Open a pull request from `dev` into `main`, wait for the `checks` job in `flow.yml` to succeed, and merge using **Create a merge commit** only:

```bash
gh pr merge <number> --merge
```

Agents promote `dev -> main` only when explicitly asked by the user.
Promote only what should be released, because every release is built from the tip of `main`.
Never pass `-d` or `--delete-branch` to `gh pr merge`: doing so on a `dev -> main` pull request deletes `dev`.
Merged work-branch PRs (`feature/*`, `fix/*`, `chore/*`, `docs/*`, `hotfix/*`) are cleaned up automatically by `.github/workflows/cleanup-merged-branch.yml` without deleting `dev` or `main`.

### 5. Hotfix workflow

Use `hotfix/*` only when production needs an urgent fix while `dev` or `main` holds unreleased work:

1. Cut the branch from the newest stable `v*` tag (or `origin/main` if no `v*` tag exists yet):

```bash
git fetch origin --tags
git worktree add ../quran-radio-hotfix-<slug> -b hotfix/<issue>-<slug> <newest-stable-tag>
```

2. Never merge or cherry-pick `dev` into a `hotfix/*` branch; `scripts/flow-check` and `.githooks/pre-merge-commit` reject it.
3. Push `hotfix/<issue>-<slug>`, open a pull request into `main`, wait for `checks`, and merge with `gh pr merge <number> --merge`.
4. Release the tip of `main` as described in [release.md](release.md#a-hotfix-release).
   The hotfix branch itself is never tagged.
5. Back-merge `origin/main` into `dev` with `--no-ff` from the main checkout so `dev` receives the fix:

```bash
git fetch origin
git merge --ff-only origin/dev
git merge --no-ff origin/main -m "Merge branch 'origin/main' into dev"
git push origin dev
```

### 6. Reverting changes

Never run `git revert` directly on `dev` or `main`:

- Cut `fix/revert-<slug>` from `origin/dev`, run `git revert -m 1 <merge-sha>`, and integrate it normally.
- On a `hotfix/revert-<slug>` branch, revert the feature's own merge commit, never a `dev -> main` promotion merge; back-merging `main` into `dev` would otherwise remove every feature in that promotion from `dev`.
- To re-land a reverted branch later, revert the revert commit; merging the original branch again does nothing because Git already considers it merged.

### 7. Restoring a deleted `dev`

If someone accidentally deletes `dev` on GitHub after a `dev -> main` promotion PR, `dev`'s last commit is the second parent of that promotion merge commit:

```bash
git push origin <promotion-merge-sha>^2:refs/heads/dev
```

### 8. `.github/flow-exceptions`

Because `dev` is never rewritten, `.github/flow-exceptions` is the recorded escape hatch if a direct non-merge commit accidentally reaches remote `dev`.
Add one line containing the full 40-character commit SHA and a plain reason, only with explicit owner approval, through a normal work branch.
It is a visible audit record, not access control.

## Guardrail layers

| Layer | File(s) | What it enforces |
| --- | --- | --- |
| Agent guard | `.claude/settings.json`, `scripts/guard` | Blocks `push-main`, `direct-commit`, `merge-main`, `no-ff`, `squash-merge`, `pr-merge`, `pr-delete-branch`, `force-push`, `delete-main-dev`, `version-tag`, `no-verify`, `hooks-path`, and mutating `gh-api-write` calls on this repo |
| Local git hooks | `.githooks/*` | Blocks direct commits on `main`/`dev`, merges into `main`, `dev` merges into `hotfix/*`, non-merge pushes to `dev`, rewrites, and `flow-check` failures; warns when a work branch starts from `main` behind `dev` |
| PR and branch gate | `.github/workflows/flow.yml`, `scripts/flow-check` | Checks branch names, PR targets, `dev` merge commits, `hotfix/*` base, absence of `dev` in `hotfix/*`, non-empty alarm files, comment standards, `shellcheck`, and that the app and its tests compile |
| Repo settings | `scripts/github-settings.sh` | Sets `default_branch=main`, `allow_merge_commit=true`, `allow_squash_merge=false`, `allow_rebase_merge=false`, `delete_branch_on_merge=false` |
| Safe branch cleanup | `.github/workflows/cleanup-merged-branch.yml` | Deletes merged work branches (`feature/*`, `fix/*`, `chore/*`, `docs/*`, `hotfix/*`) only if unchanged and unused as a base; never touches `dev` or `main` |
| Check before `dev` | `scripts/verify` | Runs the search for private things, all unit tests, the picture check and Android lint |
| Rulesets | Settings of the repository on GitHub | `main` changes only by a pull request with green `checks`, `main` and `dev` are never deleted or rewritten, and a `v*` tag never moves or disappears |
| Post-push alarm | `.github/workflows/after-the-fact.yml`, `scripts/after-the-fact` | Opens or updates a `priority:p0` issue if any commit reaches `main` outside a checked PR from `dev` or `hotfix/*` |

## What GitHub does not check

- **Tests:** GitHub only compiles the tests.
  The tests, the pictures and Android lint run on a computer, with `scripts/verify`.
- **Private things:** GitHub does not run `tools/check-public.sh`, and everything that is pushed is public at once.
- **Skipped hooks:** GitHub cannot see that a person pushed without the local hooks.
- **Rules that are not switched on:** without the rulesets, GitHub refuses no direct push, force-push or moved tag.
  They are available for public repositories, but somebody must create them after the repository exists.
- **New tags:** the rulesets keep a `v*` tag from moving, but not a person with write access from making a wrong one.
- **A removed alarm:** GitHub runs the workflow file of the pushed commit itself.
  A direct push to `main` that deletes `.github/workflows/after-the-fact.yml` raises no alarm at that moment.
  The first run after the file is back finds the missing range.
- **Releases:** no workflow builds, signs or publishes the app, as described in [release.md](release.md#what-github-does-not-check).
