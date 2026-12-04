# Issue branches and commit history

Use these rules when implementing an issue.

## Work on a dedicated branch

- Create a new branch dedicated to the current issue before the first commit. Reuse the current branch only when it was newly created for this issue. Follow an established repository naming convention when one exists; otherwise include the issue identifier and a short topic.
- A dedicated issue branch contains only work for that issue and starts from the agreed base revision.
- Create commits on your dedicated issue branch without asking. Clean up its history and follow the review-traceability policy below. Obtain permission before committing on someone else's, shared, or unrelated branch.
- Preserve unrelated worktree changes and keep them out of the issue history.

## Tell the reasoning in small commits

- Make each commit one self-contained reasoning step: a reviewer should be able to understand why the step exists and how it advances the issue without depending on unrelated later work.
- Prefer small vertical or preparatory steps over commits split mechanically by file or layer.
- Write a concise imperative subject that states the change and its reason. Use the body only when the reasoning does not fit clearly in the subject.
- Treat commit subjects and bodies as issue-tracker linking input. For GitHub repositories, do not place `close`,
  `closes`, `closed`, `fix`, `fixes`, `fixed`, `resolve`, `resolves`, or `resolved` before an issue reference unless merging
  that commit is intended to close the issue automatically. Negation, quotation, code formatting, and explanatory context
  do not make the pattern safe; use neutral wording such as `Related: #123`, `Issue #123 remains open`, or `This commit
  leaves the issue state unchanged`.
- Keep tests and the production change that makes them pass together. During TDD, do not commit the initial failing test separately; finish the red-to-green cycle and commit only when that test is green again.
- Before each commit, run the relevant build and tests and normally require them to pass. Outside a TDD cycle, a temporarily non-working intermediate commit is acceptable when it makes the reasoning materially easier to follow; repair it in the immediately following commit and explain the boundary in both messages.
- Documentation need not describe every intermediate commit. It must match the final branch state unless the issue explicitly excludes documentation. A separate, usually final documentation commit is valid.

## Review the history before first publication

After implementation and local code review, inspect the commits from the issue branch base through `HEAD` against the issue and the final diff.

- Check that each commit is focused, ordered by reasoning and dependency, and explained by its message.
- Combine commits whose separation adds no comprehension, split mixed-purpose commits, reorder dependent steps, and reword unclear messages.
- Rewrite the local issue-branch history without asking when these changes improve it. Complete this review before pushing the branch for review or opening the pull request.
- Re-run the appropriate build and tests on the rewritten final tip. The branch is complete only when the final code, tests, and required documentation are mutually consistent and every acceptance criterion still has evidence.

## Preserve reviewed history

Use the [canonical KlumAST traceability policy](../../../docs/agents/commits.md#preserve-reviewed-history) in this repository.
When using this template to set up a different repository, agree its public review, rebase, and publication rules with its maintainers.
