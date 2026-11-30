# Shared prerelease-channel policy

Date: 2026-07-19

Amended: 2026-08-07 (public release-record ordering and availability proof)

Amended: 2026-11-29 (local public availability proof; no runner wait after protected publication; approved read-only proof recovery)

Amended: 2026-11-30 (KlumAST-local experimental immutable milestones)

Status: Accepted

Related work: [#488 — Audit, document, and improve the release and publishing process](https://github.com/klum-dsl/klum-ast/issues/488),
[KlumCast #38 — Codify release and prerelease procedures](https://github.com/klum-dsl/klum-cast/issues/38), and
[AnnoDocimal #44](https://github.com/blackbuild/anno-docimal/issues/44),
[#45](https://github.com/blackbuild/anno-docimal/issues/45), and
[#47](https://github.com/blackbuild/anno-docimal/issues/47).

## Context

KlumAST 4.0 needs validation from clean, external consumers after KlumCast 0.4 and AnnoDocimal 1.0 are available.
The three repositories publish different artifact sets and retain local release machinery, but an incompatible vocabulary
for prereleases would make a claimed consumer validation result ambiguous. The earlier 4.0 release-plan record made the
same policy locally; this ADR is the durable shared baseline.

## Decision

### Channel roles

| Channel | Shared role |
| --- | --- |
| Snapshot, development snapshot, immutable snapshot | Developer integration only; never the named remote consumer-validation result. |
| Central/Nexus staging | Signing and repository-acceptance gate; not an external-consumer channel. |
| Experimental milestone (KlumAST only) | Immutable opt-in integration experiment, beginning with `4.3.0-m.1`; no RC/final completeness or compatibility claim. |
| Release candidate (RC) | The supported public release-validation prerelease channel. Every published product coordinate and applicable plugin marker is publicly resolvable, immutable, and validated by a clean external consumer. |
| Final | The formal release, published and independently re-verified. |
| Alpha / beta | Unsupported unless a later, explicit cross-repository decision defines their purpose and recovery rules. |

An RC validates its source commit and release configuration; it does not prove that differently versioned final artifacts
are byte-identical. RCs are short-lived validation artifacts, normally only a small number per release. There is no hard
cap: an unusually complex release such as KlumAST 4.0 may need more. They are not a long-term production release channel.

### KlumAST experimental milestone stage

The maintainer-approved KlumAST-local stage is `milestone`, with exact `X.Y.Z-m.N` versions and a positive,
strictly increasing `N` (no zero or leading zero). The intended first version is `4.3.0-m.1`. Select one full
merged `master` SHA, identical to the trusted REL-1 workflow revision. Successful ordinary same-repository
exact-SHA master push CI and authentic Sonar are genuine required inputs, under ADR 0030's unchanged newest-run,
latest-attempt, complete-evidence and immediate protected-recheck policy. The existing protected `release-candidate`
environment separately approves the explicitly named milestone/version/SHA; this never authorizes an RC or final.

Reuse the existing complete signed Maven Central staging/close/release and three-marker Plugin Portal publisher
and published-pending receipt. Milestones retain the full local `check`/renderer prerequisites at every
protected operation, plus a live same-evidence CI recheck. The inner recheck validates the claimed master
workflow/source SHA and exact run attempt's active `Publish milestone <version>` job. The reviewed job name
reflects stage/version inputs; absent, waiting, completed or differently named jobs reject that context.

These are consistency checks, not authentication of the invoking process or proof that it received protected
credentials. GitHub's [job metadata API](https://docs.github.com/en/rest/actions/workflow-jobs#list-jobs-for-a-workflow-run-attempt)
can be publicly readable. A read token and caller-supplied run/job context cannot independently bind this caller
to that job or its approval. Protected environments remain the credential authority. Local flags, successful
checks and public metadata never grant that authority. No new privilege, identity service or token grant is added.
The proposed omission of the release-side matrix is therefore not implemented: removing these stronger local
prerequisites requires a separately reviewed invocation-binding design or explicit policy decision from Hive.
Site deployment alone is omitted for milestones. Every actual protected action still requires the sole complete-product
entry, exact version authorization and successful prerequisite ancestry. RC/final dependencies, pending documentation,
branding and REL-2 remain unchanged, as do ordinary master/PR qualification and the full matrix.

Milestones have no release or docs-site freeze, pending Pages snapshot, branding gate, REL-2 Pages promotion or
stable/latest/preview/line alias change. Applicable source, Javadoc and other classified JARs and signatures remain
part of the real Central product. Only site deployment is omitted. Credential-free local public availability proof
still resolves the complete exact-version BOM/Maven product and all three Portal markers from real repositories in
fresh isolated dependency state, off the hosted runner. Only after success may a maintainer create the exact annotated
tag and matching non-draft GitHub prerelease, explicitly labelled experimental. There is no RC/final feature-completeness
or compatibility claim, floating selector, overwrite, registry repair or promotion of milestone artifacts into an RC.
A later RC/final is independently authorized and qualified under its unchanged gates. ScHelm consumption is separately
owned and does not gate this KlumAST preparation; no cross-repository milestone policy is established.

Publication failure versus observation failure follows the recovery policy below without a silent extra window.
Partial/inconsistent/invalid milestone publication burns that `m.N`; retain the failed identity and use the next
increasing number. A successful immutable publication may receive only authorized read-only observation recovery,
with the same receipt/stage/version/full SHA, every prior record/log and original absolute deadline retained.
Expired/exhausted/unprovable windows require explicit disposition before another bounded read-only window.

### Version, promotion, and recovery

Nebula Release's monotonic candidate identity is the shared model: `X.Y.Z-rc.N` uses an immutable tag and a strictly
increasing `N`. RCs are never relabelled, replaced, or promoted. A final `X.Y.Z` is a distinct publication from the exact
commit accepted for the last RC. A substantive source or release-configuration change requires the next RC; a
documentation-only change may proceed without another RC. Any other exception requires an explicit recorded decision
stating the changed validation claim and compensating evidence.

Publication must make the complete product available as atomically as each registry permits; no partial artifact set or
plugin-marker set is a successful candidate. Used artifact versions cannot be republished or repaired. Partial,
inconsistent or invalid publication and confirmed published-product identity mismatch or incompatibility burn the
version: a rejected or partial RC remains immutable, is recorded as failed or superseded, and the next publication
attempt uses `rc.N+1`. A final's remote tag may exceptionally be deleted only by an explicit human decision when no
artifact was ever published. Local runbooks must state the registry-specific staging, abort, and retry mechanics
without weakening these rules.

Publication immutability and local observation failures are distinct. Local prerequisite/toolchain failure, process
interruption, host failure or temporary connectivity failure alone does not invalidate a published version. An
authorized agent or maintainer may restart a credential-free read-only availability proof using the identical successful
publication receipt, stage, version and full source SHA. Retain every earlier record/log and use a new output directory,
the exact committed consumers and fresh public-resolution state for both channels. The original absolute deadline
starts with the first identity-bound record, including local preflight/preparation; argument/receipt rejection before
that record creates no new window and erases no earlier one. Recovery must fit within that original remaining window.
An expired, exhausted or unprovable window requires explicit maintainer/Hive disposition before further observation:
reject the version or authorize a specified additional bounded read-only window. Record the reason, authorization,
original/additional deadline and all evidence paths in the release audit. This policy approval does not itself grant
additional time for any release. No observation recovery authorizes publication, registry repair, artifact overwrite or
release-identity changes. An unexplained proof failure remains blocked pending diagnosis; no tag/release is permitted
without complete successful proof inside its authorized window. REL-2 and independent external-consumer qualification
remain separate requirements. Local runbooks implement this as a controlled manual restart, not an automatic engine.

### Authorization and validation

Every public milestone, RC and final release requires explicit human authorization through a protected release path. Ordinary CI
performs unprivileged validation. After authorization it may automate release steps, but signing and publishing credentials
exist only in protected environments and must never be exposed to pull-request/fork workflows or logs. Final authorization
is separate from RC authorization.

External consumers pin the exact published version, use clean caches and no composite build, `mavenLocal`, local
repository, or unpublished included build, and resolve each repository's complete public product from its real consumer
repositories. KlumCast additionally proves its Groovy 3/4/5, classpath, and JPMS consumer contracts; AnnoDocimal proves
its six artifacts and two plugin markers; KlumAST proves all Maven artifacts and its three declared plugin markers.

### Public release-record ordering

Every version that reaches Maven Central, the Plugin Portal, or another public product registry must have an immutable
annotated Git tag and a matching GitHub release record. The record is created only after public availability proof has
resolved the complete product, never before publication and never after the independent external-consumer check. For
an RC or experimental milestone the GitHub release is a prerelease.

For RC/final the required order is: protected artifact publication ending with a published-pending receipt; a credential-free
local agent or maintainer Plugin Portal marker check; bounded local Maven Central resolve-back polling; maintainer
creation of the exact annotated tag and matching GitHub release; a manually dispatched verification workflow that
validates that record before its credential-free proof and protected documentation promotion; then independent external-consumer validation against that normal public surface.
REL-1 ends after publication without public polling or an idle runner. Its truthful state is
`published; public availability proof pending`, not a completed release. The local command binds the exact version,
stage and source SHA to that publication receipt, uses fresh dependency-resolution state and public-only consumer
fixtures, and retains both channels' evidence. Only the exact committed wrapper distribution is prepared once
inside the disposable workspace and shared across attempts; no user cache or dependency state is reused. Local
prerequisite checks, source export and wrapper preparation count toward the same bounded execution deadline. The Portal check is isolated from Maven Central; the Maven polling has an explicit finite
wall-clock timeout and interval, including consumer execution. Failure or timeout blocks record creation; disposition
follows the publication-versus-observation rules above. This monitor has no credentials, GitHub write, tag/release or
publication authority. REL-2 remains
an independent exact-source-line clean public proof and protected Pages promotion gate. The maintainer
supplies only stage, version, and source SHA to verification; it does not copy a proof identity into another dispatch.
The record is deliberately a visible human action, not a hidden obligation inside an environment approval. A failed
availability proof creates neither a tag, a release record, nor public documentation/aliases; it never promotes a
candidate to stable.

This amends the earlier automated-finalizer design. It does not weaken immutable versions, burns, rejection records,
or final-versus-RC authorization. Verification rejects a lightweight tag, a tag targeting another commit, or a wrong
release flag before documentation promotion. Existing historical public versions require a separate human-reviewed
evidence reconciliation before any backfill and are not silently repaired by a release workflow.

## Ownership

This ADR defines only the shared vocabulary and safety boundary. It does not standardize Gradle commands, credentials,
release branches, documentation hosting, or registry implementation.

- KlumAST #488 owns its `RELEASING.md`, protected publication path, consumer fixtures, and recovery procedure.
- KlumCast #38 owns `docs/agents/releases.md`, the three-artifact procedure, and its public consumer evidence.
- AnnoDocimal #44, #45, and #47 own publication smoke tests, the rehearsed runbook, and its 1.0 release gate.

Each local record links here rather than reproducing this policy.
