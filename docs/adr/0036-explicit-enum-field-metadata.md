# Explicit enum field metadata

Date: 2026-12-18

Status: Accepted for declaration, explicit assignment and completed-model lookup

Related issue: [#1111](https://github.com/klum-dsl/klum-ast/issues/1111)

## Context

A Schema Developer can use a domain enum to record a fact about a field independently of its configured value.
The Model Writer sets that fact explicitly, and a Schema-specific Client Developer can read it after completion.
Automatic configured presence has its own consumer decision in [ADR 0033](0033-opt-in-configured-presence.md).

## Decision

A directly applied field annotation opts in through `@FieldMetadata(EnumType)`. The annotation declares an exact
`EnumType value()` member with an explicit default. Its use may override that default on an ordinary scalar, List,
or Map field with simple values in a concrete standalone Schema. A field uses one metadata enum. Its payload may use
the same enum.

Generate `void fieldName$(EnumType)` on the public Builder contract. A one-argument form already callable under that
name is a compilation error, including forms admitted by defaults or varargs. The name and its public enum signature
are available on compiled Schemas and through the existing source mirror. Compiler-emitted classification excludes
the operation from the Named Map catalogs and excludes the name from runtime Named Map dispatch on its declaring
Builder. A child Builder can still use its own helper at the same name. An inherited metadata overload reached on
a child, including through a runtime Named Map, fails the exact-Schema guard before a write. Struct and Jackson
admit their existing property and value routes.

An active ordinary Builder accepts explicit non-null writes on its owning Construction thread. The last write wins
and writing the field's default removes the stored override. Template Builders reject the operation. Completion
transfers an immutable serializable snapshot of overrides into the Model companion.
`KlumObjectSupport.of(model).getMetadata().of(field, type)` reads
the effective enum value by exact declaring Schema, field and enum class identity. An unavailable or unmatched
declaration yields an empty Optional. The compiler emits the effective declaration default and uses the exported
[generated runtime ABI](0015-generated-schema-runtime-linkage.md) for the write.

## Scope

The delivered contract covers explicit writes and same-version serialization. Metadata follows its own declaration
and explicit writes during a value copy. Donor metadata transfer, inheritance, Template metadata and automatic
presence remain outside this decision.
