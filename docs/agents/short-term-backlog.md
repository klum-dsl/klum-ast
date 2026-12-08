# Short-term backlog and task boundaries

Conversations often surface worthwhile work outside the current objective. Keep that work visible without silently
expanding the active task.

## Prefer a separate user-visible task

When a side note or separate idea warrants follow-up and task creation is supported, create a separate user-visible task.
That task is the short-term backlog entry: it owns the follow-up questions and the formulation of the corresponding issue.
Remote issue creation still follows the repository's normal issue-tracker workflow and authorization.

Before creating a task, recommend an appropriate model and reasoning level and briefly state why they fit. When that
recommendation is lower than or equivalent to the current model and reasoning level, configure the new task with the
recommendation directly. Ask for confirmation only when the choice is unclear or the recommendation has unusually high
expected cost, such as Sol at very-high (`xhigh`) reasoning or `ultra`.

If a task starts with a model or reasoning level different from the recommendation, its initial instructions must require
it to ask for confirmation before substantive work begins. If the task-creation surface cannot set the recommendation,
include it and the confirmation requirement in the task context. Do not substitute a hidden sub-agent for the user-visible
backlog task.

Every spawned task must state its completion status clearly in its final response. When its work is complete, say that the
task is finished. When the task's work is complete but an external condition remains, use a conditional completion
statement that names and, when possible, links the condition, for example: "This task is finished, with final merge of PR
#123 pending." Do not declare completion while substantive work assigned to the task remains.

Agent-configuration work normally warrants its own task because it changes how later work is performed.

## Small sidetracks may stay in the current task

Keep a sidetrack in the current task when that is prudent for its size or cost. Clearly announce the sidetrack before
starting it, then explicitly announce the return to the main topic when it is complete. Do not let the sidetrack silently
replace or broaden the main objective.

When a separate task would be disproportionate or unavailable, a temporary ignored or otherwise uncommitted file may hold
the short-term backlog. Identify the file and its temporary status so it is not mistaken for durable project policy or a
committed deliverable.

## Reflect reusable agent policy upstream

When changing agent configuration, inspect the repository's `AGENTS.md`, `CONTEXT.md`, repository-local skills, and related
configuration to locate the authoritative project file. Keep operational instructions out of `CONTEXT.md` unless they
define project domain language or architecture.

Also check whether the change is reusable across Blackbuild/Klum repositories and should be reflected in
[`blackbuild/engineering-baseline`](https://github.com/blackbuild/engineering-baseline). Keep project-specific overlays
local and avoid duplicating the canonical rule across files or skills. Record exactly one auditable outcome: when upstream
work is needed, link its baseline issue or pull request; otherwise, record a brief rationale for keeping the change local.
Do not invent a baseline location or modify a separate checkout or remote repository without the required authorization.

The reusable worker draft-pull-request authorization and the broader reusable portion of this policy are tracked
upstream in
[`blackbuild/engineering-baseline#2`](https://github.com/blackbuild/engineering-baseline/issues/2). The KlumAST-specific
issue-tracker and authorization wording above remains local.

The reusable AFK-window and Mobile Mode protocols, commit-addressable handoff, and safe evidence-context contract are
also proposals for that same baseline issue. Its KlumAST overlay remains local: the exact burst/capacity limits,
resource-sensitive concurrency reduction, license-policy hard stops, peer-Hive classification, and human ownership of
uncertain classification. GitHub writes follow the [repository publication policy](pull-requests.md).

When a KlumAST worker completes, apply the generic `work-orchestrator` completion-handoff protocol. Continue covered work
under [the approved-feature mandate](#execute-approved-features); a handoff grants no new scope or delivery authority.
A worker that reaches `(ready:PR)` provides the generic review/change brief in its final callback, then requests rather than self-applies
archive reconciliation. The Hive alone performs the explicit final check for root `AGENTS.md`'s `(arch)` state.

## Execute approved features

Authorization to implement a feature whose design and plan are reviewed and approved covers the whole approved feature,
whether it uses one PR or a stack. Hive continues through planned slice dispatch, isolated worktrees, implementation,
local history cleanup, applicable independent review, validation, [draft publication](pull-requests.md#worker-draft-pull-request-authorization),
routine restacking and revalidation, reviewed-slice promotion, and current-head CI and in-scope remediation. Continue
until ready for final acceptance, or through an already authorized delivery step, without asking again at routine checkpoints. An individual worker
handoff, review finding, draft PR, or ordinary CI failure is not a feature stop.

When coordination across slices warrants a feature driver, assigning one under an approved feature plan conveys the
bounded mandate for planned slice admission and dispatch, direct communication with assigned workers, review coordination
and routing of findings, dependency management and coordination of native restacks and revalidation, reviewed-slice
promotion, and qualification supervision. The assignment identifies the approved feature, scope, and any restrictions
or other deviations from this mandate. The driver acts within it without waiting for routine Hive acknowledgement.
Hive remains the authoritative worker record and uses existing handoffs at consequential transitions.

Hive and the maintainer retain final acceptance, merge, tracker decisions, cross-feature scheduling, and material
architecture, compatibility, security, product, or scope decisions. Escalate a changed or uncertain dependency contract,
an unresolved in-scope blocker, or missing access or authority. Keep independent review, qualification, evidence freshness,
and remote-channel requirements binding. The mandate applies to ordinary approved-feature work. AFK dispatch and
local-only authority follow the [AFK overlay](#afk-adv-dec-local-overlay).

Feature scope determines what may be implemented. Stack admission determines when planned successors may start, including
bounded early work inside that feature. Publication rules govern remote operations. Speculative work on other feature
candidates requires a separate grant. An [AFK grant](#afk-adv-dec-local-overlay) can cover additional assignments while
the maintainer is unavailable, within its existing limits. Normal feature work needs neither grant and expands neither one.

## Owner-private project-memory adapter

The Hive may use an owner-private project-memory root attached as an auxiliary Codex Project directory. It is a
local operational aid, never part of this checkout: do not commit the root, its path, current ledger state, prompts,
transcripts, raw task logs, credentials, or private evidence. The source repository and GitHub remain authoritative.

- Resolve the root only when ordinary Codex Project discovery identifies one attached directory unambiguously. Otherwise
  record project memory as unavailable and continue ordinary source work; do not guess a path or make memory availability a
  blocker.
- Read the root `README.md` before any current-state artifact, including `state/executions.md`. Recover only the smallest
  useful set of current artifacts. Do not broad-search task history, callbacks, or transcripts.
- The Hive is the normal sole writer of the active-execution ledger. It updates the ledger only at meaningful execution or
  delivery transitions; workers may write there only under an explicit grant. This adapter creates no permanent polling or
  monitor.

The read-only recovery path needs no task inventory or listing that exposes task-summary or transcript previews. Use the
resolved root, its README, the current ledger, and consequential authoritative source facts; report unavailable or
conflicting facts rather than inferring them.

## KlumAST worktree overlay

Maintain a stable, user-owned IDE-main checkout for ordinary KlumAST development. Every agent assignment uses a
separate isolated worktree; a pull-request review uses a detached `review-<PR>` worktree at the reviewed PR head.
Never run `gh pr checkout` in the IDE-main checkout. Review handoffs must state the review worktree path, the PR, its
reviewed head commit, and the comparison base or range; implementation handoffs must state the isolated worktree path,
branch, and final commit. Apply the generic skill's explicit, non-forced cleanup rules, while retaining worktrees when
their delivery condition or investigation value remains active.

Parallel-worker publication follows the [S1 overlap procedure](../implementation/issue-1127-s1-manual-admission.md#before-pr-creation-o1-overlap-and-d2-validation-proposal).
It does not extend AFK publication authority.

### Multi-slice implementation stacks

- **Approve the plan before starting.** Follow the [approved-feature mandate](#execute-approved-features). Plans normally
  live in the vault. A planning PR may be part of the same native GitHub stack and may remain unmerged once approved.
  Pin the approved revision or reference in the
  assignment. Keep private vault artifacts and paths out of public PRs unless their disclosure is authorized. Ordinary
  small fixes outside this workflow follow the usual issue and PR guidance without a separate planning document.
- **Assign and base each slice.** Use one user-visible worker, one dedicated branch and isolated worktree, and one
  reviewable native GitHub stacked draft PR per implementation slice. Hive or its assigned driver may admit the next slice
  on the exact corrected parent draft head as soon as the first round of review fixes is committed. Re-review, ready status, and
  full CI can follow. The same admission authority may use the initial draft tip when the approved dependency contract
  is stable and downstream restacking is likely routine. An unresolved public contract goes back to Hive for a decision.
  Record the pinned base SHA and dependency assumptions on admission. When the parent moves, the child worker owns
  routine restacking with native `gh stack` and revalidation within the assignment. Follow the
  [commit policy](commits.md#preserve-reviewed-history). Stack admission does not extend AFK or
  [remote-publication authority](pull-requests.md#worker-draft-pull-request-authorization).
- **Flag corrections that affect downstream work.** When a worker identifies a planned correction that may affect an
  active downstream slice, tell the feature driver early which contracts, shared files, fixtures, or assumptions may
  change. The driver alerts affected workers through authorized channels. Hive handles the handoff when no driver is
  assigned. Slice-local fixes need no downstream notice.
  The downstream worker continues independent work and checkpoints or pauses affected work as needed to avoid material
  rework. Escalate material changes to the approved dependency contract to Hive. Once the corrections are committed,
  share the exact corrected parent head and any material change from the expected scope so affected workers can
  restack and revalidate under the existing admission rules. Full parent CI can follow.
- **Review dependencies and the combined feature.** Slice workers own implementation, remediation, qualification, and
  arranging independent review on all applicable axes. The driver substantively reviews each slice for dependency effects
  and contract fit, routes findings to the owning workers, and separately reviews the combined feature. Rely on
  independent slice reviews where their scope and evidence still apply.
- **Own qualification after promotion.** Give the slice worker bounded authority in the assignment to fix, push, and
  monitor as appropriate. Once the PR is marked ready, the worker verifies that authoritative CI starts for the exact
  current head under the [draft readiness rules](pull-requests.md#draft-readiness-and-qualification). The worker investigates
  missing starts and failed builds, addresses in-scope build failures and authentic SonarCloud findings with additive
  commits, and follows each updated head until the required checks pass or a concrete blocker remains. Use genuine
  current results and diagnosis-driven retries under the existing checks. Synthetic results, fabricated statuses, blind reruns,
  retry-to-green, unrelated fixes, weaker checks, and automated keepalive are outside this authority. Pre-existing issues
  and shared gates stay with their owners. Hand Hive concise evidence for the final green head or blocker, with the
  relevant run and attempt links. Routine polling stays with the worker. When known review fixes are imminent, batch
  them before requesting another authoritative run where practical. Successor admission still follows the pinned draft rules.
  Each ready slice needs accepted review, passing applicable authoritative CI and authentic SonarCloud results, and
  findings resolved or explicitly accepted.
- **Review each slice. Merge the feature.** Hive holds every slice unmerged until all agreed slices are implemented,
  reviewed, and accepted, and the applicable combined-stack qualification against current
  `master` is verified under the existing [exact-identity and O1/D1/D2 rules](../implementation/issue-1127-s1-manual-admission.md)
  and [hosted Sonar rules](../implementation/issue-1127-docs-qualification.md#authentic-sonar-and-full-workflow-synchronization).
  A later change that invalidates a predecessor requires correction and revalidation before the feature lands. Hive
  retains final acceptance, merge, tracker, and authorization decisions even when individual slices are ready and green.
  Once the combined feature is accepted and qualified, Hive chooses one cumulative merge or consecutive bottom-up
  merges. During bottom-up landing, proceed without waiting for duplicate runs only when the actual integration tree
  and qualification-relevant inputs are unchanged, retained proof is already successful, and the existing D1
  evidence rules and required checks permit its use. A changed tree or context requires applicable fresh qualification.
  Use existing handoffs and PR evidence to record the exact head and base at admission, then the live head and base,
  tested merge commit and tree, and run and attempt at final qualification and landing-time reuse. Use those same
  records for intermediate restacks when their evidence is needed. Landing-time reuse requires the full D1 record.

Candidates for [Engineering Baseline #2](https://github.com/blackbuild/engineering-baseline/issues/2) include the
approved-feature mandate, bounded feature-driver delegation, impact-based downstream notification, worker-owned
superseded-run cancellation, proportionate driver review and evidence retention, feature-level delivery, and review
traceability. KlumAST's qualification, SonarCloud, publication, and AFK constraints stay local.

## AFK-ADV-DEC local overlay

The Hive is KlumAST's only dispatcher and authoritative record during an AFK burst. It may admit one non-renewing,
90-minute window with at most three active tasks overall, at most two in this repository, and at most one
heavy local process (for example, a full build or compatibility lane) at a time. The ceiling is GPT-5.6 Terra at
`high` reasoning; a lower-cost model may be selected when it fits. A new window needs new explicit authorization;
neither a heartbeat nor an early completion renews the burst.

Admission is fresh and candidate-specific: the Hive must have a fully specified contract, evidence source, base revision,
bounded local-commit output, and validation/rebase plan. It stops admission on the deadline, a capacity limit, unavailable
quota/capacity visibility, an unexpected decision or exception, ambiguous or stale evidence, a failed check, a license
policy conflict, or any request for remote state. It records the stop as `unavailable` or a safe evidence reference rather
than estimating hidden quota or process state.

Work relying on AFK authority remains local only: within its declared scope a worker may use an isolated worktree and branch,
edit, validate, review local history, and create a local commit. It never authorizes credentials, push, GitHub changes,
merge, release, workflow dispatch, or external evidence storage. The only children are declared two-axis local-review
children. Before each child starts, the Hive records its name, both review axes, capacity count, local scope, and audit
return; all other delegation is prohibited.

Keep research candidates visible in the horizon with their evidence sources and human decision owner. AFK research is
evidence-only only when the question and sources are fully specified, the result cannot decide product/compatibility/
architecture/classification/scope/publication, and its stopping boundary is a safe local report or commit. Otherwise it
waits in the human queue. At every AFK return, the Hive first produces the full refreshed overview and reconciled matrix;
it does not use the return as authority to dispatch another task.

If a KlumAST worker stops at a safe boundary under the applicable `re` policy, title it `(paused)` and state that it is
waiting for an explicit resume. Its callback preserves the safe branch/commit/validation boundary and the precise resume
precondition; a pause is not completion, cancellation, or cleanup authorization. When entering another authorized AFK
window, the Hive refreshes and considers eligible paused workers before new candidates. It may resume one only after the
normal fresh-admission and capacity checks still pass.

## MOBILE-POL cross-Hive local overlay

Mobile Mode is explicit, time-bounded interaction context, independent from AFK Mode and combinable with it. It never
authorizes work, changes AFK admission/capacity, or substitutes for desktop review, safety gates, or release gates. Do
not infer it from remote access, device state, location, availability, or activity. The only safe observed context is
active status, explicit expiry, and an optional desktop-review follow-up, recorded through the reusable evidence schema
when evidence recording is authorized.

While Mobile Mode is active, the Hive prioritizes short-confirmation work with contained diffs and no expected long
maintainer answer. A task can remain mobile-friendly while its full diff review waits for desktop use. Broad design
grillings, large/manual comparisons, and IDE-heavy review are deprioritized. Lead with the outcome; use compact vertical
sections; do not render Mermaid, logs, or raw long diffs unless requested; and surface at most one material decision at a
time. When Mobile Mode begins, a worker with a pending PR, issue, or other user interaction repeats the request when it
would help the maintainer act, stating the outcome/status, one needed action, and any desktop-review caveat in that same
format. A mobile-oriented `(ready:PR)` brief must state behavior, key file groups, validation, risks, and the exact
desktop-review focus in structured, skimmable sections rather than pointing at the app diff. Full desktop review and all
normal safety/release gates remain required.

For routine cross-Hive coordination, Asgard Support is a separate project, not a peer Hive; do not broadcast to it or
include it in peer-Hive discovery. It may contact the KlumAST Hive for KlumAST-specific questions. Treat a future task as
a Hive candidate only when it is named `Hive` and/or is the persistent orchestration task for a project in the
`blackbuild` or `klum-dsl` GitHub organizations. If coordination is needed or classification is uncertain, ask the
maintainer before treating it as a peer. The future persistent Baseline/Policy Hive owns and refines this classification
rule after it exists.

## Post-release orchestration evidence overlay

For KlumAST 4.0, every cross-orchestrator evidence stream must carry stable `release_id` `klum-ast-4.0` and a distinct
`run_id` (for example, the release-orchestrator run or AFK-window identifier). The reusable event contract, including its
privacy boundary and AFK decision record, lives in the authoritative
[`work-orchestrator` skill](../../.agents/skills/work-orchestrator/SKILL.md) and its linked schema; do not copy the schema
into this overlay.

Keep runtime records outside the KlumAST checkout, organized by release/run. A release-close result is only a proposed,
sanitized human-reviewable report plus machine-readable summary for the engineering-baseline/release-governance location.
This policy does not authorize creating that store, automating collection, or mutating this product repository, its
tracker, or its remotes to gather evidence. Preserve KlumAST's normal human ownership of classification, GitHub changes,
and publication authority. When a per-run store is explicitly authorized, use the reusable schema's safe append-only
policy context for mode, window, deadline, capacity, admission stop, explicit Mobile Mode active/until context, optional
desktop-review follow-up, and contract/base/rebase/validation references; do not add prompts, secrets, credentials, raw
command output, device/access state, inferred quota, or inferred cognition.
