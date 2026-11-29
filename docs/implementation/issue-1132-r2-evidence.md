# #1132 R2: RawData boundary qualification

Date: 2026-11-29. Base: `9fb47699ac676eca446bf0bc2e3faa3d997ccc99` (R1 merged on origin/master).
Scope: [R2](issue-1132-bounded-raw-data.md#r2--annotation-active-builder-templatecopy-and-rejection-boundaries) only.
Issue #1132 remains open for R3 source-free artifact, JPMS and adopter qualification.

## Retained contract and focused corpus

`RawDataQualificationTest` extends the R1 test corpus and corrects one production behavior: a direct and transitively
composed `@Struct.RawData` marker retains its compiler-frozen identity through separately compiled inherited types and
the effective kebab-case name profile. It admits inherited exact field and Builder-method facts, while ignored members
remain excluded. An inherited RawData operation overridden by an exact child operation resolves to that child callable
rather than colliding or selecting by declaration order. The child owns its external name and can explicitly withdraw
Struct admission: the obsolete inherited name is rejected and a parent marker cannot re-admit an ignored child override.

The first override control was red: both compiler and runtime applied their existing override filter only to scalar
operations, so the parent and child RawData declarations collided. R2 extends that same filter to the already normalized
`RAW_DATA` operation kind; it does not create a second resolution path or change field/command/virtual behavior.

The same neutral Schema exercises three existing entry points: repeated active `applyStruct` calls (including an initial
field replacement, omission that preserves that exact Builder value, and a later empty authored-method payload that
replaces it), `Template.FromStruct` with two independent recipients, and ordinary `copyFrom`. The observed lifecycle
sequence remains ordinary Builder behavior. Template recipients are independent from each other and from Template
storage at both outer and nested container levels; copied donors receive independent outer and nested containers. This
is qualification of the existing Template/copy semantics, not a new overwrite policy, command-log replay or recursive
completed-Model immutability guarantee.

The R2-specific declaration matrix retains transient fields, invalid method arity, varargs and Object payloads. It
removes raw/wildcard/specialized Map and private Builder-method rows because R1 already protects those exact compiler
rejections. Its former root/sibling rejection test is likewise removed: R1 already protects invalid nested leaves with
their input path, ordinary Map null rejection and root null rejection. R2 adds the distinct effective inherited-name
and explicit-exclusion controls above instead. It reuses R1's existing RawData, field-assignment, source-free resolver
and schema-oracle controls for recursive values, cycles, numeric values, fact integrity, field association and
projection; it does not duplicate those fixtures.

## Validation and boundaries

Focused Groovy 3 validation:

```text
./gradlew :klum-ast:test --tests '*RawDataQualificationTest' --no-parallel --max-workers=2
```

passes **8 tests**. The initial red observations included one genuine production defect: the shared effective-override
filters treated only scalar operations as overridable, causing exact inherited RawData Builder operations to collide.
R2 corrects that existing compiler/runtime filter for normalized `RAW_DATA`; it does not add a second resolution path.
The separate dynamically compiled-model classpath and `PostApply` sequence corrections were test-harness corrections,
not production defects.

The original production correction at `d54d5e81df70758f086225b0272f4875e4d12725` passed complete affected
`:klum-ast:test`, `groovy4Tests` and `groovy5Tests` lanes with no failures/errors. After the remediation, the focused
Groovy 3/4/5 runs each pass 8/8 and the complete affected three-lane command below passes without failures or errors
in 25m 50s:

```text
./gradlew :klum-ast:test :klum-ast:groovy4Tests :klum-ast:groovy5Tests --no-parallel --max-workers=2
```

The existing three-generation
`KlumJsonSchemaGenerationTest` RawData projection fixture also passes. Its generated schema files are present, but the
separate Python Draft 2020-12 oracle could not run in this environment because the optional `jsonschema` package is absent;
the R1 oracle result remains the latest direct independent validation of unchanged projector output and is not represented
as a new R2 result. The original R2 review found no remaining findings; the independent remediation re-reviews are
recorded with the additive follow-up.

Normal exact-head hosted qualification and Sonar remain required. This document does not claim R3's source-free packaged
consumer, new RawData JPMS, Java/static/dynamic consumer or adopter evidence, and it adds no parser/YAML/Jackson/output,
quota, custom-fragment, generic-Object, CopyHandler or #1117 scope.
