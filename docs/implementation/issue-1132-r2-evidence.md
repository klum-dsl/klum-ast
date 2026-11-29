# #1132 R2: RawData boundary qualification

Date: 2026-11-29. Base: `9fb47699ac676eca446bf0bc2e3faa3d997ccc99` (R1 merged on origin/master).
Scope: [R2](issue-1132-bounded-raw-data.md#r2--annotation-active-builder-templatecopy-and-rejection-boundaries) only.
Issue #1132 remains open for R3 source-free artifact, JPMS and adopter qualification.

## Retained contract and focused corpus

`RawDataQualificationTest` extends the R1 test corpus without changing production behavior. It proves that a direct and
transitively composed `@Struct.RawData` marker retains its compiler-frozen identity through separately compiled inherited
types and the effective kebab-case name profile. It admits inherited exact field and Builder-method facts, while ignored
members remain excluded. An inherited RawData operation overridden by an exact child operation resolves to that child
callable rather than colliding or selecting by declaration order.

The first override control was red: both compiler and runtime applied their existing override filter only to scalar
operations, so the parent and child RawData declarations collided. R2 extends that same filter to the already normalized
`RAW_DATA` operation kind; it does not create a second resolution path or change field/command/virtual behavior.

The same neutral Schema exercises three existing entry points: repeated active `applyStruct` calls (including omission,
field replacement and an empty authored-method payload), `Template.FromStruct` with two independent recipients, and
ordinary `copyFrom`. The observed lifecycle sequence remains ordinary Builder behavior. Template recipients and copied
donors receive independent outer and nested containers. This is qualification of the existing Template/copy semantics,
not a new overwrite policy, command-log replay or recursive completed-Model immutability guarantee.

The corpus also retains exact target negatives (raw/wildcard/specialized Map types, transient fields, invalid method
arity, varargs, private methods and Object payloads), ignored marker exclusion, competing inherited names, an invalid
deep leaf with its member path, sibling ordinary-null rejection and root-null rejection. It reuses R1's existing
RawData, field-assignment, source-free resolver and schema-oracle controls for recursive values, cycles, numeric values,
fact integrity, field association and projection; it does not duplicate those fixtures.

## Validation and boundaries

Focused Groovy 3 validation:

```text
./gradlew :klum-ast:test --tests '*RawDataQualificationTest' --no-parallel --max-workers=2
```

passes **13 tests**. The initial red observations were test-harness corrections only: dynamically compiled models must
be loaded from their generated output for compiled-contract lookup, and the asserted lifecycle sequence includes the
ordinary Builder completion `PostApply`. No production defect or behavior change was discovered.

At `d54d5e81df70758f086225b0272f4875e4d12725`, complete affected `:klum-ast:test`, `groovy4Tests` and `groovy5Tests`
lanes passed with no failures/errors; this class passes 13/13 in every lane. The existing three-generation
`KlumJsonSchemaGenerationTest` RawData projection fixture also passes. Its generated schema files are present, but the
separate Python Draft 2020-12 oracle could not run in this environment because the optional `jsonschema` package is absent;
the R1 oracle result remains the latest direct independent validation of unchanged projector output and is not represented
as a new R2 result. Standards and Specification reviews of the final two commits found no remaining findings.

Normal exact-head hosted qualification and Sonar remain required. This document does not claim R3's source-free packaged
consumer, new RawData JPMS, Java/static/dynamic consumer or adopter evidence, and it adds no parser/YAML/Jackson/output,
quota, custom-fragment, generic-Object, CopyHandler or #1117 scope.
