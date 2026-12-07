# Step 5: Publish (after you say "commit and push")

No force-push and no deletion at any point.

0. **Keep the private notes safe first.** Copy the worktree's git-ignored `private/` (head-unit-access.md,
   cleanup-log.md) into the main checkout (`~/Projects/car-screen/private/`). Diff it against the main
   checkout's tracked `docs/` copies, which must be identical. Only then switch the main checkout to the
   clean history. Update the memory pointer ("Developer password (car screen)") to `private/head-unit-access.md`.
   The old history in `car-screen-private` stays as a second copy. (Review finding #3.)
1. Rename the current private repo with `gh repo rename car-screen-private`, then check it's still private.
2. Locally, rename `main` to `private-history`, add a remote `private` pointing to
   `car-screen-private`, and push `private-history` there. It's a new branch, so it's a normal push.
3. Make a new orphan branch `main` from the cleaned files. Give it one commit,
   "car-screen 0.1.0: neon launcher (Drive, Media), web remote, docs", by the no-reply address.
4. Run `scripts/privacy-check.sh --history`. It must pass **before** anything public exists.
5. Create the public repo with
   `gh repo create car-screen --public --source=. --remote=origin --push`, with a description and the
   topics `android`, `car`, `launcher`, `head-unit`, `carplay-style` and `java`.
6. Set the repo settings with `gh api`:
   - turn on private vulnerability reporting;
   - turn off the wiki and projects;
   - protect `main`: require the `test` and `build` checks, block force-pushes and deletion, set
     `enforce_admins: false`, and require no reviews.
7. Wait for CI. If it's green, update the "no GitHub test workflow yet" line in `~/.claude/CLAUDE.md`.
8. Report both repo URLs, their visibility, the commit and the CI result.

**Rollback:** if anything private turns up after step 5, I make the repo private at once
(`gh repo edit --visibility private`) and tell you.
