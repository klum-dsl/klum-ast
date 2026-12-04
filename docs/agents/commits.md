# Issue branches and commit history

Use these rules when implementing an issue.

## Work on a dedicated branch

- Create a new branch dedicated to the current issue before the first commit. Reuse the current branch only when it was newly created for this issue. Follow an established repository naming convention when one exists; otherwise include the issue identifier and a short topic.
- A dedicated issue branch contains only work for that issue and starts from the agreed base revision.
- Create commits on your dedicated issue branch without asking. Clean up its history and preserve review traceability as described below. Obtain permission before committing on someone else's, shared, or unrelated branch.
- Preserve unrelated worktree changes and keep them out of the issue history.

## Integration after neighboring work

Preserve independent commits when no relevant overlap is demonstrated; master movement alone is not a rebase order.
Use the [S1 overlap procedure](../implementation/issue-1127-s1-manual-admission.md#before-pr-creation-o1-overlap-and-d2-validation-proposal)
for integration coordination. Reviewed-history rules below still apply.

## Tell the reasoning in small commits

- Make each commit one self-contained reasoning step: a reviewer should be able to understand why the step exists and how it advances the issue without depending on unrelated later work.
- Prefer small vertical or preparatory steps over commits split mechanically by file or layer.
- Write a concise imperative subject that states the change and its reason. Use the body only when the reasoning does not fit clearly in the subject.
- Treat commit subjects and bodies as GitHub issue-linking input. Do not place a GitHub closing keyword before an issue
  reference unless merging that commit is intended to close the issue automatically; negated wording can still trigger
  GitHub's pattern matching. Use neutral issue references as described in `docs/agents/pull-requests.md`.
- Keep tests and the production change that makes them pass together. During TDD, do not commit the initial failing test separately; finish the red-to-green cycle and commit only when that test is green again.
- Before each commit, run the relevant build and tests and normally require them to pass. Outside a TDD cycle, a temporarily non-working intermediate commit is acceptable when it makes the reasoning materially easier to follow; repair it in the immediately following commit and explain the boundary in both messages.
- Documentation need not describe every intermediate commit. It must match the final branch state unless the issue explicitly excludes documentation. A separate, usually final documentation commit is valid.

## Review the history before first publication

After implementation and local code review, inspect the commits from the issue branch base through `HEAD` against the issue and the final diff.

- Check that each commit is focused, ordered by reasoning and dependency, and explained by its message.
- Squash or fix up commits whose separation adds no comprehension, split mixed-purpose commits, reorder dependent steps, and reword unclear messages.
- Rewrite the local issue-branch history without asking when these changes improve it. Complete this review before pushing the branch for review or opening the pull request.
- Re-run the appropriate build and tests on the rewritten final tip. The branch is complete only when the final code, tests, and required documentation are mutually consistent and every acceptance criterion still has evidence.

## Preserve reviewed history

Preserve the changes and remediation history needed to follow public review, not the Git object IDs.

- Routine rebases and native-stack restacks are permitted, including after review. Changed commit IDs alone do not require
  maintainer approval. Substantive conflict resolutions and changed dependency contracts require reassessment and applicable
  review; mechanical restacking alone does not require another architectural review.
- Internal review in prompts, private conversations, or the vault does not freeze history. Retain revision-addressable review
  evidence and reassess it after material changes.
- When public PR comments address particular changes, keep those changes and subsequent remediation traceable. Prefer focused
  additive commits for public findings, and identify them in the consolidated review response. Do not squash, fix up, or amend
  away history needed to understand those comments without explicit maintainer approval.
- Recheck qualification identity and evidence freshness after rebasing or remediation under the existing
  [verification rules](testing.md). A rebase permits no new remote operation. Follow existing publication and force-push
  boundaries; if authorized to update a non-fast-forward branch, use an explicit expected-head lease and stop if it moved.
