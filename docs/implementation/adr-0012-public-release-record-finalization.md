# ADR 0012 public release-record ordering

Status: implemented plan for the 2026-08-07 amendment to [ADR 0012](../adr/0012-shared-prerelease-channel-policy.md)

Amended: 2026-11-29 (local availability proof, published-pending REL-1 handoff and approved read-only recovery)

Issues: [#488](https://github.com/klum-dsl/klum-ast/issues/488) and [#456](https://github.com/klum-dsl/klum-ast/issues/456)

## Decision and trust boundary

`release.yml` publishes an exact candidate/final only after the #456 pending documentation handoff and the
[ADR 0030](../adr/0030-exact-sha-ci-proof-reuse.md) exact-SHA CI/Sonar preflight/recheck. Under the 2026-11-29
amendment, protected publication ends with a `published; public availability proof pending` receipt and no runner
polling. The original 2026-08-07 implementation ran two unprivileged post-publish jobs; that execution placement is
superseded, while their complete product boundary and release-record ordering are preserved.

A credential-free foreground local command, documented in [RELEASING.md](../../RELEASING.md#local-public-availability-proof),
uses the exact committed wrapper/fixtures: `release/plugin-consumer` resolves the three Portal markers once, then
`release/maven-consumer` polls Maven Central for the full eight-coordinate product. Explicit stage/version/SHA must
match the successful REL-1 receipt and clean checkout. Local prerequisite checks verify the effective JDK 17 before any registry attempt. The unchanged wrapper prepares
its exact configured distribution once with `--version` in an isolated project/home. Only its `wrapper/dists`
cache is linked into each fresh attempt home; dependency caches, properties, init state and outputs are never
shared. The consumer remains the complete-product authority. One finite deadline covers preflight, preparation,
execution and waits, kills stuck consumer process groups, and produces a local success or phase-specific failure
record with logs/evidence. An identity-bound incomplete record and absolute deadline are retained before preparation. No local credential, GitHub write or publication operation is added.

The maintainer-approved observation-recovery policy distinguishes immutable publication/product failures (burned
version) from local prerequisite/toolchain, process/host or temporary-connectivity failures (no automatic burn).
An authorized agent or maintainer uses the **existing command interface** for a controlled read-only restart: identical
successful REL-1 receipt/stage/version/full SHA, exact committed fixtures, retained old records/logs, new output and
fresh public-resolution state for both channels. The first identity-bound record's original `deadlineAt` includes
preflight/preparation; argument/receipt rejection creates no new window and erases no earlier window. Set a positive
relative timeout below the original remaining time with launch margin, then verify the new recorded deadline and
successful completion do not exceed the authorized absolute deadline. An expired, exhausted or unprovable window
requires explicit maintainer/Hive reject-or-specified-additional-bounded-window disposition before further observation.
Record the reason, operator/authorization, deadlines and old/new evidence paths in the release audit. Policy approval
alone grants no additional time. No automatic resume engine, publication retry, registry repair, artifact overwrite or
identity change is added. An unexplained failure remains blocked; no tag/release without complete successful proof
inside its authorized window. See [controlled proof recovery](../../RELEASING.md#controlled-read-only-proof-recovery)
for the operational procedure; REL-2/Pages and independent external-consumer qualification remain unchanged.

After those checks succeed, the maintainer explicitly creates the annotated `v<version>` tag at the authorized SHA and a
matching non-draft GitHub release (`prerelease` for a candidate). This is intentionally not an environment gate inside a
running workflow: approvals remain approvals, and the separately visible release-record action cannot be forgotten while
a job is waiting.

`verify-public-release.yml` is the normal manual post-publication entry point. It accepts only stage, version, and SHA;
it first validates the existing annotated tag and exact release record, rejecting lightweight tags, wrong targets, drafts,
and wrong prerelease flags. Its credential-free clean-cache proof retains an immutable run/attempt identity and passes it
internally to the proof-gated #456 documentation promotion. The Pages writer remains the only protected documentation
credential boundary and receives no publishing or release-record credentials.

The exceptional `recover-public-release-record.yml` is read-only. It accepts a failed historical verification run only
when its proof, promotion, deployment, and immutable ledger evidence match exactly, then validates the manually created
annotated tag and release. It has no release-record environment and no repository-write authority.

## Experimental milestone amendment (2026-11-30)

Related: #488. The maintainer approved KlumAST-local preparation for `4.3.0-m.1`, Maven Central plus Plugin Portal,
with no publication authority in this preparation. The same REL-1 workflow/publisher/receipt and existing offline
controls are extended; no second release pipeline, Gradle fixture suite or product manifest is introduced.

- Add `milestone` / positive immutable `X.Y.Z-m.N`, master only, with identical merged source/workflow SHA.
  Reuse the existing `release-candidate` protected approval/credential environment, no wider token permission.
- Preserve ordinary exact-SHA push CI/Sonar, preflight and evidence freshness. At each protected Gradle operation,
  milestone ancestry retains full local `check`/renderer, version authorization and the sole complete-product entry,
  plus a live same-evidence recheck of claimed workflow/source and the exact active stage/version publish job.
  Public metadata does not authenticate this caller or grant approval/credential access. Protected environments remain
  the credential authority. The matrix-reuse goal is unimplemented pending a separately reviewed binding/policy decision.
- Skip milestone pending Pages/handoff only; retain complete signed Central
  staging/close/release, classified JARs, metadata and all Portal markers. Receipt remains published-pending.
- Extend the existing credential-free local resolve-back command for milestone identity; retain both real registry
  consumers, fresh dependency state, bounded off-runner waiting, proof-before-record and accepted read-only recovery.
  The matching annotated tag/non-draft experimental prerelease follows complete proof. No milestone REL-2/Pages,
  branding, freeze, stable/latest aliases or RC promotion; RC/final and ordinary CI rules remain unchanged.

Commit boundaries: (1) bounded protected admission/publisher and existing offline controls; (2) policy/runbook/plan.
Coverage roles are regression for trust/failure containment and artifact qualification for disposable packaging and
fixture application. Reuse existing setup and product declarations; retain distinct RC/final prerequisite controls.
Final qualification is root `check`, focused release regressions, local packaging/consumer rehearsal, YAML/shell,
Markdown/link and diff checks. No hosted sampling, secret values, protected execution or real publication is permitted.
Tracker impact: none; no new issue, closure, milestone or curation change. Hive must review the preparation candidate
before push/PR, and separately authorize any later publication. ScHelm consumption is separately owned and does not
gate this preparation. The later operator must complete the publication audit; no persistent orchestration evidence
stream is supplied here. Environment/approval prerequisites are listed in the runbook, without settings mutation.

### Independent review remediation

The reviewed `babe51c84` shortcut inferred invocation authentication from an active same-SHA dispatch. That
inference was insufficient: read-only metadata does not prove caller identity or protected approval. The remediation
restores full local milestone prerequisites, treats the verifier as context/CI validation, and requires an exact
active stage/version publish job during the inner recheck. Wrong stage/version, missing/waiting jobs and mixed attempts
have negative controls. No new grant/service is introduced; reducing local prerequisites remains a Hive design/policy
choice. RC/final ancestry and publisher ordering remain unchanged.

The existing fixture now executes the actual configured Gradle Exec action through a disposable controlled `node`:
exact argv and relevant environment are checked, including exclusion of simulated signing/registry/Portal values;
a controlled verifier failure blocks all protected actions. Malformed/stage-mismatch versions separately assert
failure at version validation with CI nonblocking. The workflow's additional handoff is restricted to milestone,
and a controlled publisher shell proves RC/final process exclusion. Synthetic credentials are inert test sentinels,
never actual keys or production values. These controls do not claim live approval or registry qualification.

## RC.14 recovery

For the prior finalizer failure, first create the exact annotated `v4.0.0-rc.14` tag at
`9bfd5100233149c83d30ef6027528f4fd60a76ec` and the matching non-draft prerelease. Then dispatch **Recover incomplete
public release record** with `candidate`, `4.0.0-rc.14`, that SHA, verification run `31175000628`, and proof attempt `1`.
The workflow verifies the retained successful proof and already-promoted documentation but does not mutate GitHub state.

## Validation

The original 2026-08-07 implementation used renderer/workflow checks. For the 2026-11-29 executable tooling
and release topology change, follow the current release-risk tier: full root `./gradlew check`, focused
`ReleaseCiWorkflowTest`, `node --test .github/scripts/prove-public-availability.test.cjs`, workflow YAML/shell
checks and `git diff --check`. These use harmless fixtures only; never rehearse or dispatch a real release.
