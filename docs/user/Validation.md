# Validation

Completed DSL Objects can be validated automatically. Builder phases may record provisional issues, which are transferred
to the completed Model companion during [`INSTANTIATE`](Model-Phases.md#instantiate-40); `@Validate` methods and external
`InstanceValidator`s then run on the completed object. Each `InstanceValidator` type is memoized once per completed model.
For reading stored results from a completed model, see [Completed Object Support](Completed-Object-Support.md).

For focused Schema tests, catch `KlumValidationException` and assert a stable semantic fragment from an explicit
validation message; [Testing Models and Schemas](Testing-Models-and-Schemas.md#assert-a-validation-failure) shows the
complete pattern.

## On Classes
`@Validate` on classes behaves exactly like `@Validate` on fields, but is applied to all fields of the class not yet having an annotation, i.e., all not explicitly marked fields are validated
against Groovy truth (i.e., numbers must be non-zero, collections and Strings non-empty, and other objects not null).

(See: `ValidationDocumentaryTest#'validates unannotated fields when a class is marked for validation'`.)

```groovy
@DSL
@Validate
class Release {
    String name

    @Optional
    String notes
}
```

`Release.Create.One()` reports that `name` must be set, while `Release.Create.With { name "spring-catalog" }`
accepts the omitted optional `notes` field.
   
## On Fields
The `@Validate` annotation controls validation of a single field. If the annotation is not present, the presence on the class  
 controls whether this field will be evaluated. If present, the `value` field contains the actual validation criteria. 
 This can be one of the following:
 
 * `Validate.GroovyTruth` (default), to validate this field against Groovy Truth
 * `Validate.Ignore` excludes this field from validation, this only makes sense when the class itself is marked with `@Validate`
 * A closure that takes a single argument, the value of the field. This closure must either be a single expression that
   is evaluated against Groovy Truth or else an `assert` statement itself.

### Choose a validation form

Use `@Required` for a presence or Groovy-truth rule. For a single-field constraint that is one expression, use a field
`@Validate({ ... })` closure. Use an `@Validate` method when a rule relates fields, is reused, or has several steps; a
method remains the right form for those rules even when it happens to be short.

```groovy
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.Required
import com.blackbuild.klum.ast.Validate

@DSL
class Deployment {
    @Required
    String image

    @Validate({ it in 1..20 })
    int replicas

    int minimumReplicas

    @Validate
    void replicasMeetMinimum() {
        assert replicas >= minimumReplicas : "replicas must meet the configured minimum"
    }
}
```

(See: `ValidationDocumentaryTest#'validates a numeric field with a closure'`.)

```groovy
@DSL
class Figure {
    @Validate({ it > 2 })
    int edges
}
```

The annotation can also contain an additional `message` value further describing the constraint; this is included in
the error message. For a field rule with an explicit message, the validation result identifies the field and gives the
reader a direct next step:

(See: `ValidationDocumentaryTest#'reports an explicit validation message for a field'`.)

```groovy
@DSL
class Release {
 @Validate(message = "A release name is required")
 String name
}
```

`Release.Create.One()` reports:

```text
<root>($/Release.One):
- ERROR #name: A release name is required
```

 For validation closures, it is advisable to use the message feature of the `assert` keyword instead:

```groovy
@DSL
class Figure {
 @Validate({ assert it > 2 : "need more than 2 edges, but got only $it"})
 int edges
}
```

For validation closures, take care to account for `null` values, for example, by using the groovy
safe operator or short circuit operators:

```groovy
@DSL
class MyModel {

 @Validate({ it?.job == "manager"})
 Person administrator

 @Validate({ it && it.age < 65 })
 Person person

 @Validate({ !it || it.age < 65 })
 Person optionalPerson
}
```

Any failed validation is represented by a `KlumValidationIssue`, all
issues of a single object are collected in a `KlumValidationResult`. The result is stored in the completed object's Model
companion and is accessed through `KlumObjectSupport.of(object).getValidation().getResult()` rather than through a proxy.

## Stored result context

Framework-created results retain the concrete completed Model class and, when authoritative metadata exists, its immediate
incoming owning Schema declaration. These readers work on a saved result after the lifecycle or validation callback ends,
including results that started with only early Builder findings. They do not rerun validators or read Model values.

Java consumers can handle each absent fact independently:

```java
import com.blackbuild.klum.ast.runtime.KlumObjectSupport;
import com.blackbuild.klum.ast.runtime.KlumSchemaRelationship;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationResult;
import java.util.Optional;

KlumValidationResult result = KlumObjectSupport.of(worker).getValidation().getResult();
Optional<Class<?>> modelType = result.getModelType();
Optional<KlumSchemaRelationship> incoming = result.getOwningRelationship();
incoming.ifPresent(declaration -> {
    Class<?> declaringSchema = declaration.getDeclaringClass();
    String member = declaration.getName();
});
```

For example, an early warning on `SpecialWorker` can retain `SupplierBase#worker` after construction. The concrete Model
class and the Schema declaring its incoming field are separate facts.

(See: `ValidationResultContextTest#'early-only findings gain completed context before validation and remain readable after completion'`.)

```groovy
// After Supplier.Create.With { worker {} } completes:
def result = KlumObjectSupport.of(supplier.worker).validation.result
assert result.modelType.orElseThrow() == SpecialWorker
assert result.owningRelationship.orElseThrow().declaringClass == SupplierBase
assert result.owningRelationship.orElseThrow().name == 'worker'
```

The same calls are available to `@CompileStatic` Groovy consumers. The incoming declaration identifies only one owning
field, independently of `@Owner` values, map keys, indices and construction paths. It identifies the original declaring
Schema for inherited fields. LINK attachment preserves the target's original context.

An empty incoming declaration means **unknown**, including roots and copied placements without an authoritative claim;
it does not prove root status. `new KlumValidationResult(path)` retains empty Model type and declaration. Provisional
Builder results also have empty completed context until materialization transfers them. A Model without a stored result
still returns `null` from `getValidation().getResult()`; reading creates no result.

This context describes the result's Model and incoming edge. It does not identify the origin or declaring field of an
individual issue, and free-form reporter member text supplies no such authority. Messages, causes, sorting, severity,
suppression and validation execution retain their existing behavior. No complete ownership path or presentation policy
is supplied.

Java serialization retains these facts within the same KlumAST version with compatible available Schema definitions.
The stored facts contain no live Builder/session, Model value or reflection handle. The relationship read view is resolved
from the retained declaration on each read; historical streams and Schema evolution are outside this contract.

## Stored issue origins

`KlumValidationIssue.getOrigins()` returns an unmodifiable live set of distinct producer-known
`KlumValidationOrigin` values. Read these on a saved result without parsing its messages or rerunning validation.

Java readers use the origin independently of the issue's legacy member text:

```java
import com.blackbuild.klum.ast.runtime.validation.KlumValidationIssue;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationOrigin;
import java.util.Optional;

for (KlumValidationIssue issue : result.getIssues()) {
    for (KlumValidationOrigin origin : issue.getOrigins()) {
        KlumValidationOrigin.Kind kind = origin.getKind();
        Optional<Class<?>> declaration = origin.getDeclaringClass();
        Optional<String> member = origin.getMemberName();
    }
}
```

(See: `ValidationIssueOriginTest#'reads inherited field and closure declarations independently of result context'`.)

```groovy
@DSL class WorkerBase {
    @Required(level = Validate.Level.WARNING) String cron
    @Validate(value = { it > 0 }, level = Validate.Level.WARNING) int slots
}
@DSL class SpecialWorker extends WorkerBase {}
@DSL class Supplier { SpecialWorker worker }

def supplier = Supplier.Create.With { worker {} }
def result = KlumObjectSupport.of(supplier.worker).validation.result
def origin = result.issues.find { it.member == 'cron' }.origins.first()
assert result.modelType.orElseThrow() == SpecialWorker
assert result.owningRelationship.orElseThrow().declaringClass == Supplier
assert origin.kind == KlumValidationOrigin.Kind.FIELD
assert origin.declaringClass.orElseThrow() == WorkerBase
assert origin.memberName.orElseThrow() == 'cron'
```

| Origin kind | Retained facts |
| --- | --- |
| `FIELD` | Actual declaring Schema Class and field name for truth and closure validation. |
| `RELATIONSHIP_CONSTRAINT` | Source owner's declaring Schema field and domain annotation Class through `getRelationshipConstraintType()`. LINK constraints remain on that source owner. |
| `METHOD_RULE` | Discovered rule's declaring Class and method name, including inner rule classes. This identifies the declaration, independently of the dynamically dispatched body. |
| `EXPLICIT_REPORT` | `getReportTarget()` identifies `CURRENT` or `EXPLICIT` target selection. No declaring field or method is claimed, even if `issueAt` names a real member. An explicit target may be the current object. |
| `BEAN_CONSTRAINT` | Provider-known annotation Class (`getBeanConstraintType()`), actual violation message template (`getViolationMessageTemplate()`) and descriptor default template (`getDescriptorMessageTemplate()`). No declaring member or unique constraint occurrence is claimed. |
| `UNAVAILABLE` | No attributable origin was supplied, including use of the legacy issue constructor and unattributed custom findings. |

Comparator-equivalent findings keep one visible issue, its first representative object, message and cause, and the
existing sorting, equality/hash code and severity. Distinct origins combine: X, Y, X and an unattributed contributor give
X, Y and `UNAVAILABLE`. This is neither an occurrence count nor execution history. Suppressed findings contribute nothing.
The issue's exception belongs to the representative; it is not a cause for every origin.

For custom producers, the existing constructor remains available and records `UNAVAILABLE`. An additive constructor
accepts one `KlumValidationOrigin` after the existing five arguments; use the typed factories only for facts the producer
actually knows. Fields and Methods supplied to those factories are reduced to Class/name facts and are not retained.
Early built-in Builder warnings use the explicit reporter and retain no Schema declaration. Do not infer a Schema
declaration from Builder storage, member text, a breadcrumb or exception prose. Each issue instance
belongs to one result: create a fresh issue for each result because its combined origins are augmented during insertion.

**Collection compatibility change:** `getIssues()` now returns an unmodifiable live view. Direct `add`, `remove`, `clear`
and iterator mutation throw `UnsupportedOperationException`. Producers must use `result.addIssue(issue)`; this applies
suppression and combines origins consistently. This deliberately removes the old mutable collection bypass.

Origin facts have the same same-version serialization boundary as result context. No live reflection, Builder or provider
objects are retained. Origins grant no automatic permission to
present arbitrary message/cause content and supply no collection occurrence, source coordinate or complete ownership path.

### Stored Bean constraint facts

The optional Bean adapter captures these facts during its normal validation pass. A custom validator can supply an actual
violation template different from its descriptor default; both remain distinct from the interpolated `issue.getMessage()`.
Java consumers can read the stored facts directly:

```java
import java.lang.annotation.Annotation;

if (origin.getKind() == KlumValidationOrigin.Kind.BEAN_CONSTRAINT) {
    Class<? extends Annotation> type = origin.getBeanConstraintType().orElseThrow();
    String actual = origin.getViolationMessageTemplate().orElseThrow();
    String descriptorDefault = origin.getDescriptorMessageTemplate().orElseThrow();
}
```

(See: `BeanValidationDocumentaryTest#'records a Jakarta constraint violation at its payload-selected level'`.)

```groovy
@DSL class Release {
    @Size(min = 2, payload = Level.WARNING, message = 'Choose at least two approvers')
    List<String> approvers
}
def release = Release.Create.With { approvers 'dana' }
def origin = KlumObjectSupport.of(release).validation.result.issues.first().origins.first()
assert origin.beanConstraintType.orElseThrow() == Size
assert origin.violationMessageTemplate.orElseThrow() == 'Choose at least two approvers'
assert origin.descriptorMessageTemplate.orElseThrow() == 'Choose at least two approvers'
assert origin.declaringClass.empty && origin.memberName.empty
```

Inherited, class-level, composed and cascaded findings retain only the constraint identified by the provider. Provider
paths remain legacy location text; they are never parsed into a Schema declaration. Cascaded findings stay on the result
of the object passed to the adapter. Equal origin values deduplicate even when repeated constraints produced them, so the
set cannot identify or count unique constraint occurrences. Non-Bean origins return empty Bean readers. The core runtime
has no Jakarta dependency; it stores only annotation Class and String facts, without annotation instances, descriptors,
violations, attributes or invalid values.

### Reading a captured validation result

A CLI or importer can retain `KlumValidationException.getValidationResults()` and read it after the catch block.
The reader needs only the captured result and issues. It can name the concrete Model type and its immediate incoming
declaration independently of any producer-known member. A Bean origin contributes its own constraint type and templates.
The field and Bean facts can coexist on one issue when their findings compare equal.

(See: `RelationshipMetadataConsumerTest#'reads a captured validation result in separately compiled Java and Groovy consumers'`.)

```java
KlumValidationResult result = capturedResult;
Class<?> modelType = result.getModelType().orElseThrow(); // Child
KlumSchemaRelationship incoming = result.getOwningRelationship().orElseThrow(); // RootBase#child

KlumValidationOrigin field = issue.getOrigins().stream()
        .filter(origin -> origin.getKind() == KlumValidationOrigin.Kind.FIELD)
        .findFirst().orElseThrow();
KlumValidationOrigin bean = issue.getOrigins().stream()
        .filter(origin -> origin.getKind() == KlumValidationOrigin.Kind.BEAN_CONSTRAINT)
        .findFirst().orElseThrow();
String declaration = incoming.getDeclaringClass().getSimpleName() + "#" + incoming.getName()
        + " → " + field.getDeclaringClass().orElseThrow().getSimpleName()
        + "#" + field.getMemberName().orElseThrow();
Class<?> constraintType = bean.getBeanConstraintType().orElseThrow(); // CronRequired
String actual = bean.getViolationMessageTemplate().orElseThrow(); // Field '{requiredField}' must be set
String descriptorDefault = bean.getDescriptorMessageTemplate().orElseThrow(); // Schedule required
```

Here the declaration label is `RootBase#child → ChildBase#cron`. It combines one incoming edge and one field declaration.
A separate explicit report at `cron` carries only `EXPLICIT_REPORT` with its reporter target. A custom finding created with the
legacy issue constructor carries `UNAVAILABLE`, which can also appear alongside known origins on a combined issue.
Treat empty optionals as unavailable and label findings using the facts their origins supply. The example uses no Model
values, parsed diagnostic text or extra validation pass.

Same-version Java serialization with compatible Schema classes preserves the result, its issue origins and the first
representative's exception. Captured metadata contains no live Builder or provider objects. Historical streams and Schema
evolution are outside this compatibility boundary.

## Domain-defined relationship constraints

A Schema library can define a runtime-retained field annotation with `@RelationshipConstraint`. Its two-parameter Groovy
closure receives the concrete annotation instance and the **completed** DSL Object at the annotated relationship. Use
the annotation's members for domain bounds, without adding validation-only properties to the Model. The closure may be a
single Groovy-truth expression or an `assert` with a message. Keep default values in a separate `@DefaultValues` domain
annotation; they can both decorate the same field. Compile a `@DefaultValues` annotation before compiling a Schema that
uses it.

(See: `RelationshipConstraintDocumentaryTest#'checks a completed child against domain-defined bounds after applying defaults'`.)

```groovy
given: // Schema; compile PoolDefaults before its use
@DefaultValues
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
@interface PoolDefaults { int slots() }

@RelationshipConstraint({ PoolBounds bounds, Pool pool ->
    assert pool.slots in bounds.minSlots()..bounds.maxSlots() :
        "slots must be within ${bounds.minSlots()}..${bounds.maxSlots()}"
})
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
@interface PoolBounds {
    int minSlots()
    int maxSlots()
}

@DSL class Pool { int slots }
@DSL class Plan {
    @PoolDefaults(slots = 8)
    @PoolBounds(minSlots = 5, maxSlots = 10)
    Pool pool
}

when: // Model
def plan = Plan.Create.With { pool {} }

then: // Completed value
assert plan.pool.slots == 8
```

The rule runs during `VALIDATE`, after defaults, `@PostTree`, external configuration, and materialization have resolved
the field value. It applies to owned, `@Field(FieldType.LINK)`, and `@Field(FieldType.OPTIONAL_LINK)` DSL relationships,
including their collections and maps. Each non-null target or entry is checked independently. A null field or entry,
including an unresolved optional link, is skipped; use `@Required` when presence is required. Scalar fields and class
declarations are outside this annotation's scope.

A failed rule is stored on the **source owner's** validation result and names the annotated field. Container failures
include entry context in the message (a list index, map key, or opaque element token for non-positional collections such
as `Set`), while the issue member remains the source field. Two fields or entries pointing to
the same target can therefore report separate failures. Checking a `LINK` reads the completed target; it does not take
ownership, alter its identity, rerun its lifecycle or validators, or add an issue to the linked target's stored result.
The marker and concrete bounds remain available through ordinary reflection on the compiled Schema field.

## `@Required` and `@Optional`

`@Required` is a convenient alias for `@Validate` with an empty value (i.e., default validation), also with an optional message and level.

Primitive `boolean` fields cannot use `@Required`; Schema compilation rejects them with guidance to use boxed
`Boolean` instead. A required `Boolean` accepts both `true` and `false` and rejects `null`. The same restriction
applies when Required is contributed through `@PropagateAnnotation(Required)`.

(See: `ValidationDocumentaryTest#'uses Required as the concise Groovy-truth field rule'`.)

```groovy
@DSL
class MyModel {

    @Required
    Person administrator

    @Required("We really need another person (4-eyes principle)")
    Person person

    /**
     * @deprecated Use person instead
     */
    @Required(level = Validate.Level.DEPRECATION)
    Person manager
}
```

Is the same as

```groovy
@DSL
class MyModel {

 @Validate
 Person administrator

 @Validate(message="We really need another person (4-eyes principle)")
 Person person

 /**
  * @deprecated Use person instead
  */
 @Validate(level = Validate.Level.DEPRECATION)
 Person manager
}
```

Likewise, `@Optional` is a convenient alias for `@Validate(Validate.Ignore)`, to explicitly ignore a field from validation
when `Validate` is used on a class.

(See: `ValidationDocumentaryTest#'excludes an optional field from class-wide validation'`.)

```groovy
@DSL
@Validate
class Release {
    String name

    @Optional
    String notes
}
```

## On Methods

`@Validate` can also be used on methods. In this case, any method carrying the annotation is executed during the validation phase; private methods work as well, but `static` methods are forbidden at compile time. If it successfully returns, the validation is considered successful. If it throws an exception, the validation fails.

A failed `assert` becomes a validation issue at the method's configured `level` (`ERROR` by default). An explicit
assertion message is retained in the issue message. Without one, KlumAST retains Groovy's power-assertion message,
including the failed expression and its values.

(See: `ValidationDocumentaryTest#'reports failed validation-method assertions at their configured levels'`.)

```groovy
@DSL
class Release {
    int replicas

    @Validate(level = Validate.Level.WARNING)
    void replicasShouldBeConfigured() {
        assert replicas > 0 : 'Configure at least one replica'
    }

    @Validate
    void requiresTwoReplicas() {
        assert replicas >= 2
    }
}
```

For `Release.Create.With { replicas 0 }`, the first assertion produces a `WARNING` whose Groovy assertion message includes
`Configure at least one replica`. The default-level assertion produces an `ERROR` whose message starts with Groovy's power
assertion:

```text
assert replicas >= 2
       |        |
       0        false
```

## Custom Issues

Instead of throwing an exception, report a custom diagnostic through `KlumSchemaSupport`. Its current-object reporter is
available in every framework-managed lifecycle callback and closure, including early Builder phases and completed-model
validation. It preserves the callback's target and member; it does not create a lifecycle or change validation timing.

### Custom validation reporting

For Java helpers, obtain the reporter through the gateway:

```java
KlumSchemaSupport.klumValidationForObject(child)
    .error("child needs a release name");
```

In Groovy, statically import the `klumValidation` property for the current lifecycle target:

```groovy
import static com.blackbuild.klum.ast.runtime.KlumSchemaSupport.klumValidation

@DSL
class Release {
    List<String> values

    @Validate
    void validateValues() {
        if (values.size() < 2)
            klumValidation.error("Need at least two values")
        values.each {
            if (it.size() < 3)
                klumValidation.errorAt("values", "$it: Need at least three characters")
        }
    }
}
```

Groovy also supports an alias for this static property import when a shorter local name reads better:

```groovy
import static com.blackbuild.klum.ast.runtime.KlumSchemaSupport.klumValidation as report

@Validate
void validateRelease() {
    report.error("Mööp")
}
```

(See: `KlumValidationReporterTest#'supports an alias for the static Groovy reporter property import'`.)

The reporter operations are `error`/`errorAt`, `issue`/`issueAt`, `suppressOn`/`suppressAll`, and `getFailLevel`.
The `*At` operations name a member directly. Current-object operations use the lifecycle member when no member is given;
explicit-target operations use `<none>` unless an `*At` operation supplies a member. Suppression affects only later
issues, as before.

Use `KlumSchemaSupport.klumValidationForObject(target)` when a callback needs to report a diagnostic on another object
in the same construction graph. That object's own construction path is retained in the diagnostic. The reporter can be
called by helpers reached from a lifecycle callback, but it is not a general out-of-lifecycle validation API; issue
[#406](https://github.com/klum-dsl/klum-ast/issues/406) separately owns compile-time placement enforcement.

(See: `KlumValidationReporterTest#'reports a current validation-method issue through the static Groovy property'`.)

### Participant validation

Use an explicit Domain Builder target for a nested finding from a
[lifecycle participant](Lifecycle-Participants.md). The current-object reporter uses the current lifecycle context,
which may identify the containing object. Use `issueAt` or `errorAt` to identify the affected member.

(See: `LifecycleParticipantValidationDocumentaryTest#'reports missing Facts on the explicit Domain and transfers findings to the completed Model'`.)

```groovy
@CompileStatic
class CheckFactsHandler implements LifecycleParticipant.MutationHandler<CheckFacts> {
    void mutate(LifecycleParticipant.MutationContext<CheckFacts> context) {
        def domain = Domain.Create.narrowBuilder(context.targetBuilder)
        if (!domain.facts)
            KlumSchemaSupport.klumValidationForObject(domain)
                .issueAt('facts', 'facts are required', Validate.Level.WARNING)
    }
}
@Retention(RUNTIME) @Target(FIELD)
@LifecycleParticipant.Mutator(phase = AutoLink, handler = CheckFactsHandler)
@interface CheckFacts {}
@DSL class Facts {}
@DSL class Domain { Facts facts }
@DSL class Application { @CheckFacts Domain domain }

def application = Application.Create.With { domain {} }
def issue = KlumObjectSupport.of(application.domain).validation.result.issues.first()
assert issue.member == 'facts'
assert issue.level == Validate.Level.WARNING
```

Normal materialization transfers the Domain Builder's findings to that completed Domain. Existing suppression applies to
later findings on the selected target. The default fail level is `ERROR`, so this `WARNING` permits completion.
With `klum.validation.failOnLevel` set to `WARNING`, Verify throws `KlumValidationException`. Use `errorAt` for an
ERROR-level finding. Findings recorded against a sealed wrapper do not transfer to its existing completed LINK target.

## On Inner Classes (Validation Classes)

`@Validate` can also be placed on a public, non-static inner class, making it a **validation class**. A concrete
validation class may declare at most one no-argument constructor; omit it unless initialization is needed. Parameterized
constructors are not allowed. All public, non-static, parameterless methods in the class are considered validation
methods, like above. Groovy methods are public by default unless their visibility is explicitly restricted.

Validation classes keep validation logic out of the main model declaration and can cluster rules by topic. Their class name
is preserved in the emitted issue target, so `ConnectivityChecks.portMustBeInRange()` identifies both the topic and the
failing rule.

During actual validation, each public, non-abstract validation class is instantiated and its validation methods are
executed.

There can be an unlimited number of validation classes, and validation classes of parent model classes are also
instantiated during validation if they are not overridden by a child's validation class.

```groovy
import static com.blackbuild.klum.ast.runtime.KlumSchemaSupport.klumValidation

@DSL
class Server {
    String host
    int port

    @Validate
    class ConnectivityChecks {
        void hostMustBeSet() {
            if (!host) klumValidation.error("host must be set")
        }

        void portMustBeInRange() {
            if (!(port in 1..65535)) klumValidation.error("port must be between 1 and 65535")
        }
    }
}
```

For example, `Server.Create.One()` reports both failures as one validation result:

```text
<root>($/Server.One):
- ERROR #ConnectivityChecks.hostMustBeSet(): host must be set
- ERROR #ConnectivityChecks.portMustBeInRange(): port must be between 1 and 65535
```

Use distinct validation classes when a model has independent concerns. This keeps each group readable and makes the
emitting class visible in the validation output:

```groovy
@DSL
class Deployment {
    String image
    int replicas

    @Validate
    class ImageChecks {
        void imageMustBeSet() {
            assert image
        }
    }

    @Validate
    class CapacityChecks {
        void replicasMustBePositive() {
            assert replicas > 0
        }
    }
}
```

The inner class can also define a shared validation level for all methods, which can be overridden by the method level:

```groovy
@DSL
class Job {
    String owner
    String ticket

    @Validate(level = Validate.Level.WARNING)
    class Warnings {
        void ownerShouldBeSet() {
            assert owner
        }

        @Validate(level = Validate.Level.ERROR)
        void ticketShouldBeSet() {
            assert ticket
        }
    }
}
```

Validation inheritance also works with inner validation classes. In this case, the validation methods of the parent class are executed by the child validation class (unless overridden by the child class):

```groovy
@DSL
class BaseComponent {
    String id

    @Validate
    class Checks {
        void idMustBeSet() {
            assert id
        }
    }
}

@DSL
class WebComponent extends BaseComponent {
    String endpoint

    @Validate
    class Checks extends BaseComponent.Checks {
        void endpointMustBeSet() {
            assert endpoint
        }
    }
}
```
### Validation classes in interfaces

Use an interface validation class to share rules across Models that implement the same contract.
See [#1232](https://github.com/klum-dsl/klum-ast/issues/1232).

(See: `InterfaceValidationTest#'validates an implementing Model with shared interface rules (#mode)'`.)

```groovy
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.Validate

interface OrderLimits {
    int getMinUnits()
    int getMaxUnits()

    @Validate(level = Validate.Level.WARNING)
    class Rules {
        private final OrderLimits model

        public Rules(OrderLimits model) {
            this.model = model
        }

        void check() {
            assert model.minUnits <= model.maxUnits : 'Minimum exceeds maximum'
        }
    }
}

@DSL class OrderPolicy implements OrderLimits {
    int minUnits
    int maxUnits
}
```

Declare the public, concrete, static rule class directly in the interface and extend `Object` directly. An interface
member class is static. Give the class exactly one explicit public constructor that takes the declaring interface.
The receiver parameter must use that exact type. Default parameters, varargs, and generated constructors are unsupported.

Validation instantiates one rule object per declaration and Model. A shared declaration reached through several
interfaces runs once. Independent rule classes run separately, even if they have the same name. The usual selection
of public, non-static, parameterless rule methods applies to methods declared in the rule class. A method's own level
overrides the class level.
A failed `check()` produces a finding at `#Rules.check()` with the actual rule class and method as its origin.
A rule succeeds when it returns normally, regardless of its return value. A thrown exception is retained on the
finding. An assertion failure supplies its message, and other errors propagate out of validation.

The same contract applies to precompiled Java and Groovy interfaces. In a named module, a qualified export of the rule
package to `com.blackbuild.klum.ast.runtime` permits runtime access to the public constructor and rule methods.
Invalid declarations, access failures, and exceptions thrown by the constructor raise `KlumSchemaException` during
validation. Model creation fails with that schema exception as the cause of the traversal error.
Previously inactive annotated classes in interface JARs can now run or raise a schema error. Review them
when upgrading. See [migration guidance](Migration.md#interface-validation-classes-in-existing-jars).

## Custom Issues on Inner Classes

Validation classes use the same `klumValidation` reporter as validation methods. They no longer extend `ValidatorBase`:
that preliminary base type and `Validator` are not part of the 4.0 API and have no compatibility bridge. Replace their
shortcut methods with the reporter operations shown above.

## Validation of Nested Objects
Validation is done in a separate [phase](Model-Phases.md) after all child objects are created and other relevant
phases are run (postApply, postCreate, and future phases like auto link or auto create). I.e., validation for
the complete model tree runs immediately before the initial create method returns.

This means that nested objects can make use of the complete model tree (provided they have an owner field).

(See: `ValidationDocumentaryTest#'validates a child against parent state configured after the child'`.)

```groovy
@DSL class ReleasePlan {
    String releaseName
    ReleaseCheck check
}

@DSL class ReleaseCheck {
    @Owner ReleasePlan releasePlan

    @Validate
    void releaseNameWasConfigured() {
        assert releasePlan.releaseName == '2026.2'
    }
}

def releasePlan = ReleasePlan.Create.With {
    check {}
    releaseName '2026.2'
}
```

The child check succeeds although `releaseName` is configured after `check {}`: validation waits until the complete
owned tree is materialized.

Validation failures do not stop at the first error, rather all errors are collected and thrown at once, wrapped in a `KlumValidationException`. That exception contains a `List<KlumValidationResult>`, each of which contains the `KlumValidationIssue`s for a single object.

## Validation Levels

There are different levels for validation problems: INFO, WARNING, DEPRECATION, and ERROR.

Usually, validation problems are considered errors, but you can use the `level` parameter of the `@Validate` (or `@Required`) annotation to change this. 

In the normal case, only errors lead to a `KlumValidationException` being thrown, but all validation problems are collected
in `KlumValidationResult` objects. Use `KlumObjectSupport.of(object).getValidation().getResult()` for one object.
`getSubtreeResults()` returns every stored validation result for that object and its owned composition subtree,
including clean results with no issues. Objects without a stored result are omitted.

(See: `ValidationPolicyDocumentaryTest#'records a warning-level validation result without failing construction'`.)

```groovy
@DSL
class Release {
    @Required(level = Validate.Level.WARNING)
    String releaseNotes
}
```

`Release.Create.One()` succeeds and retains a `WARNING` issue for `releaseNotes` in its stored validation result.

The level on which the validation causes an exception can be overridden by the `klum.validation.failOnLevel` system property.

## Deprecations

If a field is marked as deprecated, it is automatically validated against Groovy False, i.e., if the value is not null or empty, a validation problem of level DEPRECATION is reported.

This happens in the early validation phase and therefore considers only values supplied by the Model Writer's initial
configuration. The issue is not raised if a later phase, such as Default, AutoCreate, or AutoLink, sets the field.

The warning message for a deprecated field is taken from the `@deprecated` javadoc annotation, if present.

If a `@Notify` annotation is present alongside the `@Deprecated` annotation, the `@Notify` is used to determine the warning behavior.

(See: `ValidationPolicyDocumentaryTest#'reports a documented deprecation only for a manually configured legacy field'`.)

```groovy
@DSL
class Release {
    /**
     * @deprecated Use releaseChannel instead.
     */
    @Deprecated
    String legacyChannel
}
```

When a Model Writer sets `legacyChannel`, the stored result records a `DEPRECATION` issue with the documented replacement.

## `@Notify`

The `@Notify` annotation can be placed on any field to raise an issue if the field is set or unset after the apply phase.
This is especially useful in combination with `@Default`, `@AutoCreate`, and `@LinkTo`; those annotations are not limited
to Layer 3 designs.

(See: `ValidationPolicyDocumentaryTest#'reports a missing manually configured field'`.)

```groovy
@DSL
class MyModel {
    @AutoCreate
    @Notify(ifUnset = "Value will be autocreated, which might lead to unexpected behavior")
    String shouldBeSetManually
}
@DSL
class AnotherModel {
    @LinkTo
    @Notify(ifSet = "This value will usually be linked automatically, and should only be set manually if you know what you are doing", level = Validate.Level.INFO)
    String autoLinked
}
```

As with most issue-related annotations, the issue level can be set via the `level` parameter. The default is WARNING.

`@Notify` can deliberately replace the default `@Deprecated` behavior for the same field:

(See: `ValidationPolicyDocumentaryTest#'uses Notify to replace the default deprecated-field policy'`.)

```groovy
@DSL
class Release {
    @Notify(ifSet = "Use releaseChannel instead.", level = Validate.Level.INFO)
    @Deprecated
    String legacyChannel
}
```

When a Model Writer sets `legacyChannel`, the stored result contains the `INFO` issue from `@Notify`, rather than a
`DEPRECATION` issue.

## Suppress Further Issues

`klumValidation.suppressOn(member)` suppresses later issues for a member on the current lifecycle target. Use
`KlumSchemaSupport.klumValidationForObject(target).suppressOn(member)` for an explicit target. By default, issues up to
DEPRECATION are suppressed—everything except ERROR. Provide a level argument to change that threshold.

`suppressAll()` applies the same rule to every member; it replaces the former `Validator.ANY_MEMBER` convention.

Suppression has no effect on already reported issues. For example, this Model suppresses the later warning for `notes`
but preserves the required `owner` error:

```groovy
import static com.blackbuild.klum.ast.runtime.KlumSchemaSupport.klumValidation

@DSL
class Release {
    @Required(level = Validate.Level.WARNING)
    String notes

    @Required
    String owner

    @PostTree
    void suppressNotesWarning() {
        klumValidation.suppressOn("notes")
    }
}
```

`Release.Create.One()` reports only:

```text
<root>($/Release.One):
- ERROR #owner: Field 'owner' must be set
```

The executable example is `ValidationSpec.groovy`, feature `suppresses a later non-error issue for one member`.

## Validation and Verify

The collection of validation problems and the actual throwing of the KlumValidationException is done in two separate phases.

The actual check against the fail level is done in the Verify phase. This allows for custom validations provided by plugins
(like the bean validation framework) to add their own checks.

## Skipping Verification

Use `KlumConstruction.withoutAutomaticVerification` when you need to construct a tree containing branches that may
be incomplete. For example, a command configuration can populate both the selected command and a dormant command.
Verify the selected subtree before using it. Decide separately whether to verify the root or any shared configuration.

```java
import com.blackbuild.klum.ast.runtime.KlumConstruction;
import com.blackbuild.klum.ast.runtime.KlumObjectSupport;

var commands = KlumConstruction.withoutAutomaticVerification(
    () -> CommandTree.Create.FromStruct(configuration)
);
KlumObjectSupport.of(commands.getSelected()).getValidation().verify();
```

```groovy
import com.blackbuild.klum.ast.runtime.KlumConstruction
import com.blackbuild.klum.ast.runtime.KlumObjectSupport

def commands = KlumConstruction.withoutAutomaticVerification {
    CommandTree.Create.FromStruct(configuration)
}
KlumObjectSupport.of(commands.selected).validation.verify()
def dormantIssues = KlumObjectSupport.of(commands.dormant).validation.result.issues
```

Wrap the factory invocation in `withoutAutomaticVerification` so the scope is still active when automatic VERIFY
runs. A scope opened inside a Builder configuration closure ends before the factory reaches VERIFY.

The scope covers any number of sequential synchronous root constructions on the calling thread. Nested calls restore
the enclosing scope when they exit. Work on another thread follows its own verification policy. The scope skips the
built-in automatic VERIFY action only. Other actions registered at VERIFY still run, and input admission and the rest
of the construction lifecycle still apply.

Validation still records findings. Read the stored results through
`KlumObjectSupport.of(object).getValidation().getSubtreeResults()`. Explicit `verify()` applies the configured failure
level to stored findings without rerunning validators, even inside the scope. In the example, explicitly verifying
the dormant subtree can fail from its stored findings.

The system property `klum.validation.skipVerify=true` also skips the built-in VERIFY action throughout the JVM,
including outside the scope.

(See `ValidationDocumentaryTest#'defers automatic verification and checks selected and dormant branches from stored results'`
and `ValidationDocumentaryTest#'verifies stored results without rerunning validators'`.)

```groovy
import com.blackbuild.klum.ast.runtime.KlumObjectSupport
import com.blackbuild.klum.ast.runtime.validation.KlumValidationException

System.setProperty('klum.validation.skipVerify', 'true')

def model = Release.Create.One()
def validation = KlumObjectSupport.of(model).validation
assert validation.result.issues.size() == 1

try {
    validation.verify()
    assert false: 'the stored error should fail verification'
} catch (KlumValidationException ignored) {
    // verify() inspected the stored result; it did not rerun validation methods
}
```

## JSR380 Validation

The optional `klum-ast-bean-validation` module adds Jakarta Bean Validation support. It exposes the Jakarta Validation API and includes Hibernate Validator as its implementation.

With the module on the classpath, Jakarta constraint annotations are evaluated during the validation phase in addition to standard Klum validation.

Domain annotations can compose configured Jakarta constraints and independently request Klum annotation propagation.
For example, one domain annotation can carry a configured `@Pattern` and use `@PropagateAnnotation(Required)` for
presence. The provider evaluates the Pattern on the retained domain annotation; Klum adds the bare Required annotation
to the field. See [combining propagation with Bean Validation composition](Annotation-Propagation.md#combining-propagation-with-bean-validation-composition)
for the documentary example and the distinction from copying a configured annotation.

(See: `BeanValidationDocumentaryTest#'accepts a release with a satisfied Jakarta validation constraint'`.)

```groovy
import jakarta.validation.constraints.Size

@DSL class Release {
    @Size(min = 2, max = 4, message = "Choose between two and four approvers")
    List<String> approvers
}
```

### Validation Levels and JSR380

Levels are provided using the `jakarta.validation.Payload` interface. The class `com.blackbuild.klum.ast.validation.bean.Level` provides inner classes for each value of `Validate.Level`. When set on a constraint, a violation is recorded at that level.

(See: `BeanValidationDocumentaryTest#'records a Jakarta constraint violation at its payload-selected level'`.)

```groovy
import jakarta.validation.constraints.Size
import com.blackbuild.klum.ast.validation.bean.Level

@DSL class Release {
    @Size(min = 2, payload = Level.WARNING, message = "Choose at least two approvers")
    List<String> approvers
}
```

The resulting issue names the constrained member and retains the constraint message.

### Constraints on interface getters

Declare a Jakarta constraint on an interface getter to share it across Models that implement the interface.
Hibernate Validator inherits the constraint for both a generated property getter and a getter you write yourself.
See [#1232](https://github.com/klum-dsl/klum-ast/issues/1232).

(See: `BeanValidationDocumentaryTest#'inherits Jakarta constraints on #relationship getters and verifies the stored result'`.)

```groovy
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.validation.bean.Level
import jakarta.validation.constraints.NotBlank

interface Titled {
    @NotBlank(payload = Level.WARNING)
    String getTitle()

    @NotBlank
    String getSubtitle()
}

@DSL class Brochure implements Titled {
    String title
    String subtitle
}

@DSL class Flyer implements Titled {
    String heading
    String subtitle

    String getTitle() { heading }
}
```

An empty title records a `WARNING` at `#title` for either Model. An empty subtitle records an `ERROR` because its
constraint has no level payload. The stored result identifies the concrete Model type and its owning relationship
when known. A `BEAN_CONSTRAINT` origin retains the constraint type and the provider's violation and descriptor message
templates. The provider leaves the declaring type, declaring member, and precise constraint occurrence unspecified.

Verification reads the stored result. For a Model with only the title warning, `verify()` passes and
`verify(Validate.Level.WARNING)` reports the warning without evaluating the getter again.

### Using the Gradle Plugin

When using the [gradle plugin](Gradle-Plugins.md), the dependency version can be omitted:

(See: `BeanValidationGradleDocumentaryTest#'schema plugin aligns an optional Bean Validation module to its BOM'`.)

```groovy
plugins {
    id 'com.blackbuild.klum-ast-schema'
}

dependencies {
    api 'com.blackbuild.klum.ast:klum-ast-bean-validation'
}
```

The schema plugin imports the matching `klum-ast-bom`, which supplies the optional module version.
