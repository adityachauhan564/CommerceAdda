# CommerceAdda Conductor Execution Rules

When executing any CommerceAdda Conductor track:
1. **Project Naming Standard:** Always use `CommerceAdda` (`com.commerceadda.*`, `commerceadda.*`). Never use `CommerceHub`.
2. **Branch-per-Track Isolation (Mandatory at Track Start):**
   - Before writing any code or modifying track deliverables, create and check out a dedicated feature branch from `main` using a descriptive name (e.g., `feat/track-1-architecture-docs`, `feat/track-3-monorepo-bootstrap`, `feat/track-4-identity-gateway`).
   - Commit all track work exclusively on that feature branch.
   - Leave `main` completely untouched until the user reviews and merges the branch.
3. **Continuous Phase Execution:** Work through every phase and task in the track's `plan.md` sequentially without pausing between internal phases.
4. **Self-Verification Gate (Mandatory after every track):**
   - Naming check: Verify zero occurrences of `CommerceHub`.
   - Backend (`services/*`, `contracts/*`): Run `mvn test` independently per module.
   - Frontend (`frontend/`): Run `pnpm lint`, `pnpm test` (`vitest run`), and `pnpm build`.
   - UI Checkpoints: Start the dev server in the background and inspect rendered pages and console logs via browser/DevTools.
   - Fix any failing tests, type errors, or console errors immediately before finishing the track.
5. **Permission-Gated Git & Deployment:**
   - Never commit, push, open a PR, merge, or deploy AWS resources without explicit user permission.
   - Once a track is verified and committed locally on its feature branch, **STOP**, summarize what was built, and ask: *"Ready to push, open a PR, and merge into `main`?"*
   - **CI & Merge Verification Gate:** After user permission to push/PR/merge, verify GitHub Actions CI passes cleanly on the PR before merging, merge into `main`, and verify `main`'s CI passes without any issue before proceeding to the next track.
