# Project Workflow

## Guiding Principles
1. **The Plan is the Source of Truth:** All work is tracked in `conductor/master-plan.md` and each track's `plan.md`.
2. **Tech Stack Discipline:** Any stack change must be recorded in `conductor/tech-stack.md` before implementation.
3. **Test-Driven & Verified:** Write unit and integration tests for every backend/frontend feature. Never claim a build or test passed unless executed after the final edit.
4. **Non-Interactive Commands:** Use `mvn test`, `pnpm vitest run`, `pnpm lint`, `pnpm build` (no blocking watch modes).
5. **Permission-Gated Git & Cloud:** Never push, open a PR, merge, or provision AWS resources without explicit user approval.

## Track Lifecycle
1. Branch from `main` (`feat/track-N-<slug>`).
2. Mark track `[~]` in `conductor/tracks.md` and `conductor/master-plan.md`.
3. Execute tasks in `plan.md`, marking `[x]` upon verification.
4. Run self-verification gates (`rg -i commercehub`, `mvn test`, `pnpm lint/test/build`).
5. Commit on feature branch, mark track `[x]`, and request user review before pushing/merging.
6. After user approval to push and open a PR, verify GitHub Actions CI passes cleanly on the PR, merge into `main`, and verify `main` CI passes without any issue before proceeding to the next track.
