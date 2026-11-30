# #1132 R3: source-free RawData artifacts

Date: 2026-11-30. Worktree: `/private/tmp/klum-1132-r3`; branch: `codex/1132-r3-raw-data-artifacts`.
Scope: [R3](issue-1132-bounded-raw-data.md#r3--source-free-artifacts-jpms-documentation-and-adoption-qualification).
Status: **[PR #1161](https://github.com/klum-dsl/klum-ast/pull/1161) is a review-only stacked draft; final integration,
hosted qualification and delivery remain gated.** Related: #1132; 4.3 QoL is a planning target, not a release blocker.

## Contract and recurring evidence

This is a test/qualification/documentation slice: no production API, compiler/runtime behavior, metadata protocol,
dependency, module descriptor, YAML/Jackson or reconstruction change. [R1](issue-1132-r1-evidence.md) and
[R2](issue-1132-r2-evidence.md) retain the value, declaration, lifecycle, Template/copy and corruption corpus.

`CompiledConverterJsonSchemaTest#'packaged RawData hierarchy supports root body and independent consumers with Groovy #lane'`
compiles a transitive domain annotation JAR, a keyed abstract parent JAR and a descendant Schema JAR against actual JAR
boundaries. All producer source/class directories are removed before projection and independent Java/static/dynamic
Groovy clients. Each G3/G4/G5 row exercises inherited configuration/settings and direct local-data in existing consumer
invocations, FromStruct and active applyStruct, literal keys, nested null/exact zero and empty method replacement.
Projection generates actual root/body documents without Schema initialization; outer Required/prose remain isolated and
all RawData uses share one recursive definition. The Java runtime-only absence controls use the same class-name constants
as positive entry checks in the current compiler JAR classpath and packaged plugin JAR; obsolete names cannot satisfy them.

`JpmsPackageBoundaryTest` retains Java/static consumers in its real Schema fixture. Dynamic inherited RawData and rejection
assertions are consolidated into the existing property-assignment helper's **inherited** scenario. It retains classpath
execution in all lanes and named-module execution in G4/G5, `$setInstanceAttribute` linkage, generated-class scanning for
runtime-internal references, source/class removal before execution, and invalid source/pointer diagnostics. There is no
new scenario launch, export/open/patch, shared fixture framework or cross-lane cache. This removes one Schema compilation
per lane and five application JVM launches overall; it is a structural cost reduction, not a measured wall-clock saving.
The artifact/compatibility role and distinct execution dimensions follow
[durable evidence policy](../agents/testing.md#evidence-roles-and-durable-coverage) and the
[#1148 cost audit](evidence/test-artifact-value-audit.md#cost-driven-follow-up).

## Immutable qualification checkpoints

| Checkpoint | Exact identity | Actual result / limit |
| --- | --- | --- |
| Original master base | `42576f2719715ba9db32895836f4e9cc87aa0e3e` | R1/R2 merged; initial R3 admission had no open PR. |
| Original R3 commits | `a636c512c1b489df3ed99760469bcd90b8dae48c`, `22be45397e256a86ed438c93ecf198be7ca1e914` | Preserved without rewriting. |
| Pre-V2 full root check | `b2006ba145d95731b4b9aa9e2336a84e618ef60f`, tree `b198dc4459fe77608e22a1dd75ca56a6d01e76f1` | `./gradlew check --no-parallel --max-workers=2`: exit 0, 34m 49s. Not qualification of the refined head. |
| V2 base | `e734ff413cc89b6340f076f24fbad5c178d8fc4d`, `codex/1151-v2-validation-origins`, PR #1160 | Pinned stacked base; no independent retarget/merge authority. |
| Reviewed additive integration | `6aa6486bc04e3f559d5f234960c0380e2a5bc072`, tree `9d01d2d50f5e971faaf78d1b449d511172568344` | Parents are the original R3 tip and pinned V2 tip; only CHANGES overlaps, both entries retained. |
| Combined-tree preflight | staged tree `2dc32de0aae083f12c57546d6d89e64dc3d30f28`, before result-only evidence | 82 focused tests, exit 0, 1m 56s; dirty integration-derived versions. Not full qualification of later revisions. |
| Review refinement | code commit `8f83543807fcddad3691e361556ccb0330285d0c`, tree `fc2aa480e23a252760749c6a75fd0d5d4dc08399` | 15 focused tests, exit 0, 2m 33s; tests ran on this source tree before commit. Final evidence-only commit preserves these executable inputs. |

Pre-V2 full-root JUnit counts below have zero failures/errors. Skips were existing suppressions; R3 added none.
Local build: `4.3.0-dev.132+codex.1132.r3.raw.data.artifacts.b2006ba`.

| Module | G3 tests | G4 tests | G5 tests | Skips G3/G4/G5 |
| --- | ---: | ---: | ---: | --- |
| klum-ast | 3599 | 3603 | 3603 | 16 / 15 / 15 |
| annotations | 20 | — | — | 0 / — / — |
| Bean Validation | 154 | 154 | 154 | 0 / 0 / 0 |
| Gradle plugin | 729 | — | — | 0 / — / — |
| Jackson | 162 | 160 | 160 | 0 / 0 / 0 |
| runtime | 117 | 117 | 117 | 1 / 1 / 1 |
| test support | 8 | 6 | 6 | 0 / 0 / 0 |

The original focused checkpoint passed 3 artifact rows and 2 JPMS features per lane; converter/schema regressions passed
14 tests. The combined preflight passed runtime validation-result 12, G3 RawData/origin/context/JPMS 63, G4 JPMS 2,
G5 JPMS 2 and packaged rows 3. Exact earlier commands remain recoverable in the
[reviewed integration record](https://github.com/klum-dsl/klum-ast/blob/6aa6486bc04e3f559d5f234960c0380e2a5bc072/docs/implementation/issue-1132-r3-evidence.md).
Logs: `/private/tmp/klum-1132-r3-root-check.log`, `klum-1132-r3-root-summary.json`,
`klum-1132-r3-v2-integration.log` and `klum-1132-r3-v2-integration-summary.json` (same `/private/tmp/` prefix).

Material earlier failed attempts: fixture interpolation/Required-order assertions were corrected without production
changes; an incorrectly scoped multi-task selector started the full G3 suite and was canceled (exit 130, no pass claim).
A documentation repeat exited 1 after a daemon heap failure; a concurrent link check hit a buildSrc class-loading race.
Disposable-JVM rendering and sequential link checks subsequently passed. Render/crawl checkpoint
`33596de32354f6e6c268278120b51686fc6c35d2`: exit 0, 30s. These failures remain failures, not qualification evidence.
Operational details remain in worker logs. No full root check is repeated for this review-only refinement.

## Artifact identities, matched/mismatched and historical controls

Initial matched candidate: `4.3.0-dev.130.uncommitted+codex.1132.r3.raw.data.artifacts.42576f2`, Java 17.0.17,
Groovy 3.0.25 / 4.0.32 / 5.0.6, AnnoDocimal 1.0.1. These are local identities, not published coordinates.
Retained artifacts are under `/private/tmp/klum-1132-r3-artifacts/`; regenerated schemas/JARs use
`klum-ast-gradle-plugin/build/schema-validation/raw-artifacts-{3,4,5}/`.

| Artifact / source | SHA-256 |
| --- | --- |
| Matched runtime | `47403ee2f5fe34487da3a8021ee934bbb342016cd0a30654efb659b333543ba0` |
| Matched plugin/projector | `408912f705e21a2ff6060031197c71ac8b476191e954fbb9ca83e2f5a4f3b55b` |
| Matched annotations | `c209956593c7c42d21b396777fa84ed973d9bfe4357deed49031a692943fcbad` |
| Pre-RawData runtime (`ea61e53c70514580c5f8063b673095ec9a28de21`, dev.76) | `a28219d1a5e71e95e73fb22ed6417f26bdaffedb5dee70d35916d609d955b453` |
| Pre-RawData plugin (same source/version) | `945e2e2f9b6ec024c0caabe89092bb39290f4a8593a4a71dd408b39eadf255b6` |
| Historical G3 Schema (`d91110749618a6fdb4fa605e128236a57758d3db`) | `731876432315be7a00f3910f995bb0bc5a5cb67eeb3bc5df367b14d13cb7a0ed` |
| Historical G4 Schema (same source) | `17c07ca3f153e0c1baeb39b61230606eb2e13269da838e7076734aa998317d76` |
| Historical G5 Schema (same source) | `02c24456ba2fa4f65ebc3050bd96dcbde02ece6a581b151f0277628e9089e613` |

Initial retained producer JAR identities:

| Groovy | Domain JAR SHA-256 | Parent JAR SHA-256 | Schema JAR SHA-256 |
| --- | --- | --- | --- |
| 3 | `1b428d98f3e86f3334beb17431dfc3025c8fbdae688fb49853c2980cf08c08f8` | `2e17e9a8edf826ccbc0687e7af33241254a098fcb1dc81e89d9637faf2d879cb` | `b795d3a3663b1b566c8363ff7f6dd057b00539b8d36f8c2dc47f94a36938d9bc` |
| 4 | `57acca4cae35a02699fc3d1fd52ab5b8c65ed0a348d63b0dc6f991e82acb4106` | `54457fd44fe1fc8b94eadd1c3d5047cd4570a24efcf21189bd554e2b4c3e52fd` | `e457b881cd9137d26c0263764c1abfc9fce759e4280597c94912f3c162ec5ef0` |
| 5 | `54826f088db36feb7f0b26bfc414d53e89609251902e7b6184aef0ca3e11eb59` | `5e0de0a7819ca890caf251ad4b3611cc8a83a87a62aa7c14735f3c7d8965f11d` | `395a5e22d330ceed3fb88eb707face40aea2444ea5df0b0a7954812f1c738c97` |

Fresh JVM probes passed matched runtime/projector for each G3/G4/G5 producer. Replacing only the runtime with the actual
pre-RawData JAR rejected `Unknown field fact rawData` with Schema/Builder/artifact and recompile/classpath guidance.
Replacing only the projector rejected with root/key-position guidance and `IncompatibleClassChangeError`; no weaker
document was returned. Those twelve outcomes and JAR hashes are in `/private/tmp/klum-1132-r3-mismatch.log`.
The unchanged historical selected String route still constructs/projects in all three generations (six outcomes,
`/private/tmp/klum-1132-r3-historical.log`); fixtures are never regenerated by R3. See the existing
[historical recipe](../../klum-ast-gradle-plugin/src/test/resources/scalar-alternative-artifacts/README.md).
R1 retains method-only mismatch controls; R1/R2 and `StructuredScalarAlternativeConsumerTest` retain wider corruption and
ordinary-contract coverage. These older controls were not reclassified as fresh qualification of the refined head.

Supplemental probe reproduction, retained from the existing R1 reflection/BiFunction pattern:

```shell
java17=/Users/stephan/.sdkman/candidates/java/17.0.17-tem/bin
"$java17/javac" -d /private/tmp/klum-1132-r3-artifacts /private/tmp/klum-1132-r3-artifacts/R3MixedRawDataProbe.java
python3 /private/tmp/klum-1132-r3-artifacts/mismatch.py
```

## Current refinement reproduction

Run the existing packaged and original-schema features, then the affected JPMS features in each independent lane:

```shell
./gradlew :klum-ast-gradle-plugin:test --tests '*CompiledConverterJsonSchemaTest.packaged RawData*' --tests '*KlumJsonSchemaGenerationTest.projects one recursive RawData*' :klum-ast:test --tests '*JpmsPackageBoundaryTest.generated property assignment*' --tests '*JpmsPackageBoundaryTest.ordinary numeric converters*' --tests '*JpmsPackageBoundaryTest.a real schema*' :klum-ast:groovy4Tests --tests '*JpmsPackageBoundaryTest.generated property assignment*' --tests '*JpmsPackageBoundaryTest.ordinary numeric converters*' --tests '*JpmsPackageBoundaryTest.a real schema*' :klum-ast:groovy5Tests --tests '*JpmsPackageBoundaryTest.generated property assignment*' --tests '*JpmsPackageBoundaryTest.ordinary numeric converters*' --tests '*JpmsPackageBoundaryTest.a real schema*' --no-daemon '-Dorg.gradle.jvmargs=-Xmx1024m -XX:MaxMetaspaceSize=512m' --no-parallel --max-workers=2
/private/tmp/klum-1132-r3-oracle/bin/python klum-ast-gradle-plugin/src/test/resources/validate_raw_data_schema.py klum-ast-gradle-plugin/build/schema-validation --require-packaged
```

Results: plugin 6, G3 JPMS 3, G4 JPMS 3, G5 JPMS 3: **15 passed, no failures/errors/skips**. The shared-helper scan is also
exercised by the numeric-converter case. Log/counts: `/private/tmp/klum-1132-r3-review-refinement.log` and
`klum-1132-r3-review-refinement-summary.json` (same prefix).

The pinned jsonschema 4.23.0 Draft 2020-12 oracle validates **9 actual emitted schemas, 27 accepted / 78 rejected inputs**,
including local-data in accepted packaged root/body input. `--require-packaged` requires all six packaged documents
(G3/G4/G5 root and caller-pre-keyed body) before validation; the all-missing case and each individual missing document were checked
in temporary copies and rejected. Without the flag, standalone R1-only input still validates **3 schemas, 9 accepted /
24 rejected inputs**. No new validator script or configuration framework is introduced. Markdown/local-link and diff
checks cover the final evidence update; historical CHANGES/Migration link exceptions remain explicitly scoped in the
existing checker recipe. No new user page or Sidebar change is needed.

## Review-only publication and remaining gates

The authorized review-only draft uses `codex/1151-v2-validation-origins` at
`e734ff413cc89b6340f076f24fbad5c178d8fc4d`; reviewed commits and V2 ancestry are preserved additively. The diff is R3-only:
three test/oracle and seven documentation/evidence files. No tracker closure, milestone, release, ready transition,
retarget or merge is authorized by this worker assignment.

Initial draft run [46397658594](https://github.com/klum-dsl/klum-ast/actions/runs/46397658594), attempt 1, workflow
`PR qualification` / `.github/workflows/pr-qualification.yml` (433512052), `pull_request`, head
`6aa6486bc04e3f559d5f234960c0380e2a5bc072`: ordinary cancellation was accepted once, but the run remained
`in_progress` with null conclusion when refreshed at refinement admission. It is **not cancelled or passing evidence**;
no force-cancel or retry was used. A job-level `always()` condition can continue under
[ordinary cancellation](https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-cancellation).

The refinement push is separately authorized, with immediate ordinary cancellation only of its new automatic #1161
qualification run after verifying repository, PR, workflow, event, branch and exact newly pushed SHA. Actual run identity,
request result and observed status are recorded in the consolidated PR follow-up and visible worker/Hive handoff;
no PR metadata edit or further push is used merely to record transient CI. Cancellation is intentional deferral,
not success, D1 evidence admission or a merge waiver. Unrelated, #1160, master-push and later final runs are excluded.

Final authoritative qualification waits for #1160 merge, history-preserving alignment with current master, retargeting
and Hive reconciliation of overlap/integration. Fresh normal full PR qualification, including authentic SonarCloud, is
required against that result and must not be canceled under this exception. ScHelm #88 still owns actual loader/CLI and
intended-output adoption using matched, recompiled domain/parent/Schema and compiler/runtime/plugin artifacts. R3 adds
no downstream integration or reconstruction claim. Hive owns subsequent delivery and archive decisions.
