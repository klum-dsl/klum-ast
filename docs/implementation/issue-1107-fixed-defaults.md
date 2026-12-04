# Fixed defaults

[#1107](https://github.com/klum-dsl/klum-ast/issues/1107) combines typed defaults, completed-Model validation, and JSON Schema projection for classes and owning fields.

## Construction and validation

A runtime-retained domain annotation marked `@DefaultValues(fixed = true)` targets a DSL class. Each member designates a stored scalar Model field, including inherited fields and values supplied as annotation-member defaults. A primitive member can target its boxed field type. Construction keys and required Struct fields are incompatible with fixed values.

At the start of each Default visit, replace an earlier different value and record a warning on the Builder's validation result. Equal values are left in place. Boxed null and the JVM initial value of a primitive count as unset for warnings. Model validation reports an error if a mutation after defaulting leaves a different completed value. Type-level fixed declarations are inherited. Equal fixed values for one field coalesce, while conflicting values raise a Schema error during construction with both declaration origins.

Enforce fixed values before type-level Default participants, owner-provided defaults, containing-field and type annotation defaults, direct field defaults and field participants, and Default callbacks. These steps can read the fixed value. The ordinary fallback mechanisms skip fixed fields and keep their relative precedence for all other fields. The phase applies the fixed value once. A subsequent conflicting mutation remains subject to completed-Model validation. The ordinary Groovy Builder and Struct input routes remain callable. YAML decoded into Struct follows those same rules.

## Projection and binary contract

The compiler emits exact declaring-field identities as optional facts on the subtype's generated Builder contract. The classfile reader accepts existing protocol contracts without the optional array. JSON Schema omits the selected field property under its effective external spelling. The shared input contract retains the admitted entry for interpreter execution. Existing readers treat the new array as unknown and fail with their recompilation guidance. Runtime reads the original typed values for validation and defaulting. Projection reads the compiler-folded identity facts without running Schema code or reading values from annotation instances.

## Owning-field placement

Resolve the annotation against the declared concrete child type. At runtime, use the authoritative incoming Schema relationship on the Builder and completed Model. A fixed value from this field combines with the child's class-level fixed values. Equal values coalesce and a conflict reports both origins. Aggregation cannot acquire the attaching field's policy, and an absent child is unaffected. Each owned collection element or map value uses the same field declaration.

The existing generated Builder field fact carries optional child field identities. The classfile reader supplies those identities to projection for the admitted ownership position. The projector distinguishes a fixed ownership definition by the owning field identity, child type, and key position. Ordinary references share the usual child definition. Recursive ownership continues to resolve against the field declarations rather than individual instance paths. Struct route selection uses its existing entries.

### Literal-alternative Maps

An owning-field fixed default requires a concrete **declared** child type in
[`FixedDefaultDeclarations.prepareOwnerPlacements`](../../klum-ast/src/main/java/com/blackbuild/klum/ast/compiler/internal/ast/FixedDefaultDeclarations.java).
A `LITERAL_ALTERNATIVE_MAP` requires an abstract declared map value type in
[`StructuredInputAdmissionPlan.recordLiteralAlternative`](../../klum-ast/src/main/java/com/blackbuild/klum/ast/compiler/internal/ast/StructuredInputAdmissionPlan.java).
Concrete alias targets do not satisfy the owning-field constraint. The
[`LiteralAlternativeMetadataTest`](../../klum-ast/src/test/groovy/com/blackbuild/klum/ast/runtime/internal/LiteralAlternativeMetadataTest.groovy)
reads both generated contracts from classfiles. It uses the same concrete child and inherited scalar field through a
literal-alternative Map and a concrete keyed Map, verifies the fixed identity only on the latter, and exercises both
Struct routes before asserting compiler rejection of the annotation on the abstract declaration.

## Inherited field identity

[`DSLASTTransformation.rejectShadowedInstanceStorage`](../../klum-ast/src/main/java/com/blackbuild/klum/ast/compiler/internal/ast/DSLASTTransformation.java) rejects redeclaring an instance field, including across separately compiled DSL ancestors. [`DslPropertyShadowingTest`](../../klum-ast/src/test/groovy/com/blackbuild/klum/ast/DslPropertyShadowingTest.groovy) covers both source orders and binary ancestors.

Static state is outside that rule. A descendant can declare a private static field with the inherited member's name. Runtime resolves the field from the class that uses the fixed-default annotation and validates that declaring field directly on the completed Model. The packaged static-shadow regression confirms that the inherited instance value changes, the static value stays intact, and JSON Schema still omits the inherited property.

## Domain annotation access

Ordinary Layer 3 defaults use standard reflective method access in [`AnnotationHelper.getNonDefaultMembers`](../../klum-ast-runtime/src/main/java/com/blackbuild/klum/ast/runtime/internal/AnnotationHelper.java). Fixed defaults also use standard method access and additionally consume values equal to the annotation member's own default. The compiler rejects non-public fixed-default domain annotations. If a public annotation's package is inaccessible from the runtime in a named module, construction reports a Schema error naming the annotation and the Schema class. The packaged access regression uses the same class files on the classpath and in a named module with an inaccessible annotation package.
