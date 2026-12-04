# Class-level fixed defaults

The class-level slice for [#1107](https://github.com/klum-dsl/klum-ast/issues/1107) combines typed defaults, completed-Model validation, and JSON Schema projection. Owning-member use requires a separate slice.

## Construction and validation

A runtime-retained domain annotation marked `@DefaultValues(fixed = true)` targets a DSL class. Each member designates a stored scalar Model field, including inherited fields and values supplied as annotation-member defaults. A primitive member can target its boxed field type. Construction keys and required Struct fields are incompatible with fixed values.

At the start of each Default visit, replace an earlier different value and record a warning on the Builder's validation result. Equal values are left in place. Boxed null and the JVM initial value of a primitive count as unset for warnings. Model validation reports an error if a mutation after defaulting leaves a different completed value. Type-level fixed declarations are inherited. Equal fixed values for one field coalesce, while conflicting values raise a Schema error during construction with both declaration origins.

Enforce fixed values before type-level Default participants, owner-provided defaults, containing-field and type annotation defaults, direct field defaults and field participants, and Default callbacks. These steps can read the fixed value. The ordinary fallback mechanisms skip fixed fields and keep their relative precedence for all other fields. The phase applies the fixed value once. A subsequent conflicting mutation remains subject to completed-Model validation. The ordinary Groovy Builder and Struct input routes remain callable. YAML decoded into Struct follows those same rules.

## Projection and binary contract

The compiler emits exact declaring-field identities as optional facts on the subtype's generated Builder contract. The classfile reader accepts existing protocol contracts without the optional array. JSON Schema omits the selected field property under its effective external spelling. The shared input contract retains the admitted entry for interpreter execution. Existing readers treat the new array as unknown and fail with their recompilation guidance. Runtime reads the original typed values for validation and defaulting. Projection reads the compiler-folded identity facts without running Schema code or reading values from annotation instances.

Owner placement needs position-specific projection because two relationships to the same concrete child type can have different fixed-value policies. Current JSON Schema definitions share child contracts by type and key position.

## Inherited field identity

[`DSLASTTransformation.rejectShadowedInstanceStorage`](../../klum-ast/src/main/java/com/blackbuild/klum/ast/compiler/internal/ast/DSLASTTransformation.java) rejects redeclaring an instance field, including across separately compiled DSL ancestors. [`DslPropertyShadowingTest`](../../klum-ast/src/test/groovy/com/blackbuild/klum/ast/DslPropertyShadowingTest.groovy) covers both source orders and binary ancestors.

Static state is outside that rule. A descendant can declare a private static field with the inherited member's name. Runtime resolves the field from the class that uses the fixed-default annotation and validates that declaring field directly on the completed Model. The packaged static-shadow regression confirms that the inherited instance value changes, the static value stays intact, and JSON Schema still omits the inherited property.

## Domain annotation access

Ordinary Layer 3 defaults use standard reflective method access in [`AnnotationHelper.getNonDefaultMembers`](../../klum-ast-runtime/src/main/java/com/blackbuild/klum/ast/runtime/internal/AnnotationHelper.java). Fixed defaults also use standard method access and additionally consume values equal to the annotation member's own default. The compiler rejects non-public fixed-default domain annotations. If a public annotation's package is inaccessible from the runtime in a named module, construction reports a Schema error naming the annotation and the Schema class. The packaged access regression uses the same class files on the classpath and in a named module with an inaccessible annotation package.
