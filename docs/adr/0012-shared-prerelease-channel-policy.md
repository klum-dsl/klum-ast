# Shared prerelease-channel policy

Date: 2026-07-19

Amended: 2026-08-07 (public release-record ordering and availability proof)

Amended: 2026-11-29 (local public availability proof; no runner wait after protected publication; approved read-only proof recovery)

Amended: 2026-11-30 (KlumAST-local immutable, explicitly unqualified experimental milestones)

Amended: 2026-12-11 (KlumAST-local direct patch finals and hosted initial availability proof)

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
| Experimental milestone (KlumAST only) | Fast, immutable, best-effort downstream integration; explicitly unqualified, beginning with `4.3.0-m.1`. Availability and acceptance belong to the consumer. |
| Release candidate (RC) | The supported public release-validation prerelease channel. Every published product coordinate and applicable plugin marker is publicly resolvable, immutable, and validated by a clean external consumer. |
| Final | The formal release, published and independently re-verified. |
| Alpha / beta | Unsupported unless a later, explicit cross-repository decision defines their purpose and recovery rules. |

An RC validates its source commit and release configuration; it does not prove that differently versioned final artifacts
are byte-identical. RCs are short-lived validation artifacts, normally only a small number per release. There is no hard
cap: an unusually complex release such as KlumAST 4.0 may need more. They are not a long-term production release channel.

### KlumAST experimental milestones

A milestone is an immutable, best-effort distribution of one exact selected merged `master` revision for fast
consumer integration, particularly ScHelm. It offers no guarantee of availability, correctness, compatibility,
completeness or fitness for use. Failing tests, incomplete features, breaking changes and unusable functionality
are permitted. Ordinary qualification of merged work is expected but is never a publication prerequisite.
Milestones may publish while master CI runs, after it fails or without successful CI, PR or Sonar evidence.
This is an explicit channel policy, not an exception, RC or evidence-reuse mechanism.

Use exact `X.Y.Z-m.N` identities with positive, strictly increasing `N` and no leading zero; the intended first
version is `4.3.0-m.1`. Explicit protected publication approval and credentials remain mandatory. Production
prerequisites such as compilation, generated artifacts, packaging, required signatures and metadata remain;
product-quality qualification, test/coverage/check/renderer execution, documentation staging, branding approval,
public availability proof and independent consumer qualification do not. Ordinary PR/master CI and RC/final
qualification remain unchanged. No invocation-binding or alternative qualification authority is introduced.

Publish the complete intended product through the existing protected complete-product entry and registry ordering.
Publication completes when those operations succeed and the registries acknowledge them. Failed, partial or
inconsistent publication burns the version; never overwrite or repair it. A successful milestone remains immutable
when consumers cannot resolve or use it. Consumers own propagation retries, availability checks, integration testing
and acceptance; their failures do not initiate producer observation recovery or invalidate the publication. Correct
defects in source and publish a new milestone when useful. The receipt records exact identity and the acknowledged,
experimental and unqualified publication outcome, with no pending proof or promotion obligation.

With the current Central/Plugin Portal backend, retain an exact annotated version tag and matching non-draft GitHub
prerelease explicitly labelled experimental and unqualified. The maintainer may create these under explicit authority
directly after successful publication. There is no release/docs-site freeze, site promotion, stable/latest/preview/line
alias or promotion of milestone artifacts into an RC. A later RC/final is separately authorized and fully qualified.
Signing, staging and public release records are requirements of this backend, not intrinsic requirements for a future
temporary repository. That possibility is deferred without provider abstractions or new infrastructure.

This policy is KlumAST-local. ScHelm consumption is separately owned; it does not gate producer publication, and
no mandatory cross-repository release-policy change follows. Workflow/task details are in the
[runbook](../../RELEASING.md#experimental-43-milestones) and existing implementation plan.

### Version, promotion, and recovery

For RC/final, Nebula Release's monotonic candidate identity is the shared model: `X.Y.Z-rc.N` uses an immutable tag and a strictly
increasing `N`. RCs are never relabelled, replaced, or promoted. An RC-backed final `X.Y.Z` is a distinct publication from
the exact commit accepted for the last RC. A substantive source or release-configuration change requires the next RC; a
documentation-only change may proceed without another RC. Any other exception requires an explicit recorded decision
stating the changed validation claim and compensating evidence.

For RC/final, publication must make the complete product available as atomically as each registry permits; no partial artifact set or
plugin-marker set is a successful candidate. Used artifact versions cannot be republished or repaired. Partial,
inconsistent or invalid publication and confirmed published-product identity mismatch or incompatibility burn the
version: a rejected or partial RC remains immutable, is recorded as failed or superseded, and the next publication
attempt uses `rc.N+1`. A final's remote tag may exceptionally be deleted only by an explicit human decision when no
artifact was ever published. Local runbooks must state the registry-specific staging, abort, and retry mechanics
without weakening these rules.

For RC/final, publication immutability and observation failures are distinct. Local prerequisite/toolchain failure, process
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

### KlumAST direct patch finals

A genuine bugfix-only `X.Y.Z` patch with positive `Z` on its matching maintenance line may publish directly
when the maintainer explicitly records and approves that exact final version and full source SHA. The default
final path remains an accepted RC. This exception is unavailable for major/minor releases and for a patch with
a published or rejected RC, including partial publication. The maintainer verifies the prior stable release,
bugfix-only scope and release history. REL-1 rejects matching RC tags and immutable public, pending or rejected
Pages entries. Exact-source ordinary CI and trusted SonarCloud, protected final publication, all documentation and
branding gates, immutable versions, complete public proof, REL-2 and independent final consumer qualification
remain mandatory. The exception only waives publishing and accepting the RC. See the [KlumAST runbook](../../RELEASING.md#direct-patch-finals).

### Authorization and validation

Every public milestone, RC and final release requires explicit human authorization through a protected release path. Ordinary CI
performs unprivileged validation. After authorization it may automate release steps, but signing and publishing credentials
exist only in protected environments and must never be exposed to pull-request/fork workflows or logs. Final authorization
is separate from RC authorization.

RC/final external qualification pins the exact published version, uses clean caches and no composite build, `mavenLocal`, local
repository, or unpublished included build, and resolves each repository's complete public product from its real consumer
repositories. KlumCast additionally proves its Groovy 3/4/5, classpath, and JPMS consumer contracts; AnnoDocimal proves
its six artifacts and two plugin markers; KlumAST proves all Maven artifacts and its three declared plugin markers.

### Public release-record ordering

Every version that reaches Maven Central, the Plugin Portal, or another public product registry must have an immutable
annotated Git tag and a matching GitHub release record with the current public backend. Milestone records may follow
successful acknowledged publication immediately, without availability proof or qualification. For RC/final, the record
is created only after public availability proof has resolved the complete product, never before publication and never
after independent external-consumer qualification. RC and milestone records are prereleases; milestone records must
also explicitly state that the artifacts are experimental and unqualified.

For RC/final the required order is: protected artifact publication ending with a published-pending receipt; a credential-free
Plugin Portal marker check; bounded Maven Central resolve-back polling; maintainer
creation of the exact annotated tag and matching GitHub release; a manually dispatched verification workflow that
validates that record before its credential-free proof and protected documentation promotion; then independent external-consumer validation against that normal public surface.
When REL-1 ends after publication, its state is `published; public availability proof pending`, and the local
agent or maintainer performs the first observation. The availability verifier binds the exact version,
stage and source SHA to that publication receipt, uses fresh dependency-resolution state and public-only consumer
fixtures, and retains both channels' evidence. Only the exact committed wrapper distribution is prepared once
inside the disposable workspace and shared across attempts; no user cache or dependency state is reused.
Prerequisite checks, source export and wrapper preparation count toward the same bounded execution deadline. The Portal check is isolated from Maven Central; the Maven polling has an explicit finite
wall-clock timeout and interval, including consumer execution. Failure or timeout blocks record creation; disposition
follows the publication-versus-observation rules above. This monitor has no credentials, GitHub write, tag/release or
publication authority. REL-2 remains
an independent exact-source-line clean public proof and protected Pages promotion gate. The maintainer
supplies only stage, version, and source SHA to verification; it does not copy a proof identity into another dispatch.
The record is deliberately a visible human action, not a hidden obligation inside an environment approval. A failed
availability proof creates neither a tag, a release record, nor public documentation/aliases; it never promotes a
candidate to stable.

For KlumAST workflow revisions with the [hosted job](../../RELEASING.md#hosted-public-availability-proof), the same
credential-free verifier performs the first RC/final observation on an unprivileged REL-1 runner, after the
publication receipt is retained. The successful retained proof still precedes manual record creation. Failed or
interrupted observation uses the same controlled local recovery, original absolute deadline and immutable receipt
identity. A legacy workflow that ends at the receipt still uses the local first check. This execution placement
applies only to KlumAST.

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
