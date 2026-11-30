# #1132 R3: source-free RawData artifacts

Date: 2026-11-30. Base: `42576f2719715ba9db32895836f4e9cc87aa0e3e` (freshly verified origin/master).
Worktree: `/private/tmp/klum-1132-r3`; branch: `codex/1132-r3-raw-data-artifacts`.
Scope: [R3](issue-1132-bounded-raw-data.md#r3--source-free-artifacts-jpms-documentation-and-adoption-qualification).
Status: **Local R3 qualification passed; ready:PR with V2/Hive publication gate; no push or PR.**

The accepted RawData contract is unchanged. This slice adds tests and qualification records only: no runtime/compiler,
metadata protocol, public API, module descriptor, dependency, parser or projection behavior changes. The planning target
is 4.3 QoL, not a release blocker or a claim of release/adoption. Tracker relationship is Related #1132; no tracker mutation.

## Packaged boundaries

`CompiledConverterJsonSchemaTest#'packaged RawData hierarchy supports root body and independent consumers with Groovy #lane'`
reuses the existing domain/parent/Schema TestKit harness. The domain JAR carries a transitively composed RawData marker;
the keyed abstract parent carries the annotated field and one-payload Builder method; the descendant applies kebab-case
naming and a direct local RawData field. Each hierarchy boundary compiles against JARs. All three producer source and
class directories are deleted before JSON Schema generation or independent client compilation.

Projection checks actual root and caller-pre-keyed body files, inherited field/method prose, local prose, outer Required
and positional keys, and one shared recursive definition. A Schema initialization marker remains absent during generation.
Independent Java, static Groovy and dynamic Groovy clients then compile against the same JARs plus matched runtime
artifacts, exercise FromStruct and active applyStruct, retain literal dotted keys/nested null/exact zero and clear a
previous value with an empty authored-method Map. Sources/classes remain absent. This is a bounded packaging check;
[R1](issue-1132-r1-evidence.md)/[R2](issue-1132-r2-evidence.md) retain the detailed value/declaration/lifecycle/copy corpus.

`JpmsPackageBoundaryTest` reuses its real Schema and Java/static consumers plus its existing packaged dynamic helper
harness. RawData adds no exports or opens. Groovy 3 remains classpath-only; Groovy 4/5 use the ordinary named compiler,
Schema and consumer paths. Helper sources/classes are removed before application execution; the existing scanner checks
that generated classes do not name runtime internals. No add-reads/add-exports/add-opens or patching is introduced.

## Artifact and historical controls

The local candidate artifacts are `4.3.0-dev.130.uncommitted+codex.1132.r3.raw.data.artifacts.42576f2`, Java 17.0.17,
Groovy 3.0.25 / 4.0.32 / 5.0.6 and AnnoDocimal 1.0.1. These are local build identities, not published coordinates.
The first focused checkpoint artifacts are retained independently under
`/private/tmp/klum-1132-r3-artifacts/candidate/` and `g{3,4,5}/`, with JAR hashes in the mismatch log.
Test-generated domain/parent/Schema JARs and actual root/body documents are under
`klum-ast-gradle-plugin/build/schema-validation/raw-artifacts-{3,4,5}/`.

The actual pre-RawData runtime/plugin are built from `ea61e53c70514580c5f8063b673095ec9a28de21`, retained by R1.
Their SHA-256 values remain:

- runtime: `a28219d1a5e71e95e73fb22ed6417f26bdaffedb5dee70d35916d609d955b453`
- plugin: `945e2e2f9b6ec024c0caabe89092bb39290f4a8593a4a71dd408b39eadf255b6`

Fresh Java 17 processes reuse R1's reflection/BiFunction probe with the keyed packaged RawService and both projection
root positions. For each Groovy producer, matched runtime and projector pass; replacing only the runtime with the actual
old JAR rejects `Unknown field fact rawData`, naming the Schema/public Builder/artifact and recompile/complete-classpath
remedy. Replacing only the projector with the old JAR rejects with its root/key-position recompile/classpath diagnostic
and `IncompatibleClassChangeError`; no weaker document is returned. The R1 method-only mismatch and R1/R2 required-fact
controls remain applicable, rather than being duplicated as another full matrix. No mixed-toolchain compatibility is claimed.

The unchanged `historical-g{3,4,5}.jar` fixtures from
[the existing scalar-artifact recipe](../../klum-ast-gradle-plugin/src/test/resources/scalar-alternative-artifacts/README.md)
were compiled at `d91110749618a6fdb4fa605e128236a57758d3db`. The selected String route still constructs the expected value
and projects with the matched current runtime/plugin in all three generations. These historical inputs are never regenerated
by R3. Existing `StructuredScalarAlternativeConsumerTest` owns the wider historical and corrupt-hierarchy controls.

The local probe is adapted from `/private/tmp/MixedRawDataProbe.java` into
`/private/tmp/klum-1132-r3-artifacts/R3MixedRawDataProbe.java`. Commands and results:

```shell
java17=/Users/stephan/.sdkman/candidates/java/17.0.17-tem/bin
"$java17/javac" -d /private/tmp/klum-1132-r3-artifacts /private/tmp/klum-1132-r3-artifacts/R3MixedRawDataProbe.java
python3 /private/tmp/klum-1132-r3-artifacts/mismatch.py
```

The driver changes only the selected runtime/projector JAR and matching Groovy runtime; its classpaths contain JARs plus
the standalone probe classes. The cleaned fixture's empty initialization-marker directory is recreated for the later
runtime probe; producer source/classes stay absent. `/private/tmp/klum-1132-r3-mismatch.log` records all twelve outcomes
and actual JAR hashes; `/private/tmp/klum-1132-r3-historical.log` records the six historical outcomes. These local assets
are supplemental reproductions, not a new production or test framework.

## Validation

Focused artifact command:

```shell
./gradlew :klum-ast-gradle-plugin:test --tests '*CompiledConverterJsonSchemaTest.packaged RawData*' --no-parallel --max-workers=2
```

Result: **3/3 passed**, each with Java/static/dynamic clients and root/body projection. Early failures were fixture-only
variable/path interpolation and deterministic Required-order assertions; no production correction resulted.

Focused classpath/JPMS passes **2/2 per Groovy lane, no failures/errors/skips** (six feature runs):

```shell
./gradlew :klum-ast:test --tests '*JpmsPackageBoundaryTest.packaged RawData*' --tests '*JpmsPackageBoundaryTest.a real schema*' :klum-ast:groovy4Tests --tests '*JpmsPackageBoundaryTest.packaged RawData*' --tests '*JpmsPackageBoundaryTest.a real schema*' :klum-ast:groovy5Tests --tests '*JpmsPackageBoundaryTest.packaged RawData*' --tests '*JpmsPackageBoundaryTest.a real schema*' --no-parallel --max-workers=2
```

The per-task selectors matter: an earlier command placed selectors after all task names and inadvertently started the
full Groovy-3 suite. That worker-owned invocation was canceled (exit 130), not counted as passed, and replaced by the
scoped command above. No other worker's process was stopped. Corrected log:
`/private/tmp/klum-1132-r3-focused-jpms-corrected.log`.

The shared converter harness regression plus existing RawData generation passes **14/14, no failures/errors/skips**:

```shell
./gradlew :klum-ast-gradle-plugin:test --tests '*CompiledConverterJsonSchemaTest' --tests '*KlumJsonSchemaGenerationTest.projects one recursive RawData*' --no-parallel --max-workers=2
/private/tmp/klum-1132-r3-oracle/bin/python klum-ast-gradle-plugin/src/test/resources/validate_raw_data_schema.py klum-ast-gradle-plugin/build/schema-validation
```

The existing independent oracle, pinned to jsonschema 4.23.0 in a temporary venv, passes **nine actual emitted schemas:
27 valid inputs accepted, 78 invalid inputs rejected**. It adds keyed-root and keyless-body checks to the existing exact
Decimal/recursive-tree corpus; no second production validator is added. Log:
`/private/tmp/klum-1132-r3-plugin-regressions.log`.

Full local qualification:

```shell
./gradlew check --no-parallel --max-workers=2
```

**Passed in 34m 49s, exit 0**, on `b2006ba145d95731b4b9aa9e2336a84e618ef60f`, local build
`4.3.0-dev.132+codex.1132.r3.raw.data.artifacts.b2006ba`. This includes affected full suites, both compatibility lanes,
TestKit, existing binary/historical/JPMS controls, license and lane-isolation checks, and renderer verification.
`/private/tmp/klum-1132-r3-root-check.log` is the complete log; `/private/tmp/klum-1132-r3-root-summary.json` records
JUnit totals. The final evidence-only amendment preserves the tested code; no test or production file changes afterward.

| Module | Lane | Tests | Failures / errors | Skipped |
| --- | --- | ---: | --- | ---: |
| `klum-ast` | `test` | 3599 | 0 / 0 | 16 |
| `klum-ast` | `groovy4Tests` | 3603 | 0 / 0 | 15 |
| `klum-ast` | `groovy5Tests` | 3603 | 0 / 0 | 15 |
| `klum-ast-annotations` | `test` | 20 | 0 / 0 | 0 |
| `klum-ast-bean-validation` | `test` | 154 | 0 / 0 | 0 |
| `klum-ast-bean-validation` | `groovy4Tests` | 154 | 0 / 0 | 0 |
| `klum-ast-bean-validation` | `groovy5Tests` | 154 | 0 / 0 | 0 |
| `klum-ast-gradle-plugin` | `test` | 729 | 0 / 0 | 0 |
| `klum-ast-jackson` | `test` | 162 | 0 / 0 | 0 |
| `klum-ast-jackson` | `groovy4Tests` | 160 | 0 / 0 | 0 |
| `klum-ast-jackson` | `groovy5Tests` | 160 | 0 / 0 | 0 |
| `klum-ast-runtime` | `test` | 117 | 0 / 0 | 1 |
| `klum-ast-runtime` | `groovy4Tests` | 117 | 0 / 0 | 1 |
| `klum-ast-runtime` | `groovy5Tests` | 117 | 0 / 0 | 1 |
| `klum-ast-test-support` | `test` | 8 | 0 / 0 | 0 |
| `klum-ast-test-support` | `groovy4Tests` | 6 | 0 / 0 | 0 |
| `klum-ast-test-support` | `groovy5Tests` | 6 | 0 / 0 | 0 |

The skips are existing baseline/compatibility suppressions; R3 introduces none. The new artifact rows and RawData
module-path feature pass without skips. The root run regenerates the retained schemas, and the independent oracle passes
again with nine documents, 27 accepted inputs and 78 rejected inputs (`/private/tmp/klum-1132-r3-final-oracle.log`).

Documentation checks:

```shell
./gradlew renderLocalDocumentation --no-daemon '-Dorg.gradle.jvmargs=-Xmx1024m -XX:MaxMetaspaceSize=512m' --no-parallel --max-workers=2
python3 /private/tmp/klum-1132-r3-docs.py
git diff --check
```

The local user site renders and crawls successfully at checkpoint
`33596de32354f6e6c268278120b51686fc6c35d2` (**30s, exit 0**). Changed-document CommonMark rendering and local
added/incoming links pass using the existing R1 checker recipe. That recipe renders CHANGES/Migration and explicitly
checks new/inbound destinations while retaining their historical baseline-link exceptions; it does not claim external
URL availability. Final logs: `/private/tmp/klum-1132-r3-final-doc-render-isolated.log` and
`/private/tmp/klum-1132-r3-final-doc-links.log`. The final result-only evidence update changes no user page; its prose,
links and diff are checked again after committing. The first repeated render completed the tasks but
then exited 1 with `Java heap space` in the reused long-lived Gradle daemon; that invocation is not counted as passed.
The parallel direct checker also encountered a `buildSrc` class-loading race during recompilation. Final verification
therefore uses a disposable Gradle JVM, followed by the direct checker sequentially; no shared daemon is stopped and no
shared cache/configuration is changed. The generated heap dump is retained privately under the local artifact directory. No new current user page was added, so Sidebar
navigation is unchanged. Existing Structured Input guidance already distinguishes Template/copy policy from Struct
replacement; no new Template/copy behavior requires another page edit.

Coordination preflight: the direct human authorization needed by the cross-chat messaging channel was unavailable.
The visible optional request remained unanswered; no Hive message was sent. To honor the instruction that this gap must
not stop local work, the worker instead checked Hive read-only (idle; V2 at its decision stop), verified the V2 worktree
was clean at the shared base, and rechecked for competing Gradle before the single sustained run. Only idle compiler
workers were present; no competing wrapper or Test Executor was active. The run used two workers without parallel tasks.
This records the missing direct coordination channel; it does not create a persistent orchestration store.

All applicable local R3 risk-matrix checks are complete. **Hosted CI and Sonar remain pending publication**; this is not
an exact-head hosted result, consumer adoption or release qualification.

## Local review and commit history

Standards and Specification self-reviews compare the branch against the fixed base above and the accepted R3 plan.
No child agent or independent-review claim is made. The review retains the existing framework, issue traceability,
Java 17 and Groovy lane boundaries; no generated/public or dependency change is present. Existing R1/R2 semantics and
historical/corrupt-fact tests are reused rather than expanded into duplicate matrices. No outstanding code finding was
identified. Test commit: `a636c512c1b489df3ed99760469bcd90b8dae48c`.
The documentation/evidence commit is a separate reasoning step, amended only to record final validation and clarify
historical planning wording. History review retains these two focused steps in dependency order. The test commit remains
unchanged. History and delivery remain local and unpublished.

## Delivery and consumer handoff

Explicit delivery gate: **stop locally; no push, PR, workflow dispatch or tracker change until #1151 V2 is verified merged
and Hive reconciles fresh master/O1 plus integration and requalification implications. V3 is not this gate.** No open PR
was present at admission. V2's stored/legacy validation-origin seam does not overlap these test paths; shared release/docs
and resource contention must still be reconciled. No persistent orchestration store is authorized or created.

ScHelm #88 owns recompiled real Schemas, actual ModelFileLoader/packaged CLI execution and intended output qualification.
Use matched candidate annotations/compiler/runtime/plugin/domain artifacts, rebuild participating parent/Schema hierarchies,
then feed actual configuration members to ordinary FromStruct and active applyStruct without flattening/type-guess adapters.
R3 supplies neutral packaging evidence, not consumer acceptance, a YAML replacement or completed-Model reconstruction.
No issue closure, milestone/release mutation, self-archive or child dispatch is authorized. This visible ready:PR handoff
requests Hive delivery/requalification reconciliation; the worker does not claim archive safety.
