# Lexical root initialization before PostCreate

[Issue #1237](https://github.com/klum-dsl/klum-ast/issues/1237) extends
[ADR 0004](../adr/0004-asbuilder-composition-protocol.md#lexical-ordinary-root-initialization--1237).
The user API is [`KlumConstruction.withRootInitializer`](../user/Convenience-Factories.md#initialize-a-root-before-postcreate).

## Runtime boundary

`FactoryHelper.doCreate` is the ordinary root entry to `PhaseDriver.withBuilderLifecycle`. It copies active Templates,
asks `RootInitializerScope` to initialize the allocated receiver, and shares the existing configuration and immediate
callback sequence with child preparation. Struct admission still belongs to `StructuredInputSupport`, and the ordinary
root callback executes the admitted body and any overlay in their existing order. Managed replay and serialized-state
restoration reach their own lifecycle adapters. Template definition and active-session Builder factories keep their
own preparation paths.

The scope uses a non-inheritable ThreadLocal of linked frames. A frame retains the generated Factory capability and
its typed Consumer together. Selection reuses `isBuilder` and `narrowBuilder` against the effective Model hierarchy.
Each scope restores the preceding frame in `finally`, and each callback clears its active receiver in `finally`.
The ordinary Construction session invalidates Builders on failure and permits a fresh root on retry.

## Apply routes

| Route | Guard placement |
| --- | --- |
| Builder `apply` overloads and both `applyStruct` overloads | At `InternalKlumBuilder.applyConfiguration`, before executing configuration or PostApply. Struct preflight can diagnose malformed input earlier. |
| Existing single-child target | After resolving the current receiver, before runtime key resolution, breadcrumb quantification, or child configuration. |
| Existing keyed-map target | The target's common `applyConfiguration` check. |
| `KlumJacksonImporter.applyToBuilder` | After checking the active Construction session, before opening or consuming input. |

Identity checks walk enclosing frames so a nested scope opened by an initializer preserves the guard on the active
receiver. The only new receiver state lives in the ThreadLocal frame. Generated computed-key providers can execute
during argument evaluation before target resolution and may have their own effects. After target resolution the
rejection prevents Apply payloads, configuration mutation and lifecycle callbacks on that receiver. Normal synchronous
child configuration remains available. This scope assumes existing same-thread Builder usage.

## Qualification

- `RootInitializerDocumentaryTest` exercises Template defaults, the host value seen by PostCreate, and authored precedence.
  `RootInitializerLifecycleTest` covers keyed Struct and ordinary Groovy roots, active inherited and exact Templates,
  child preparation and reconfiguration, neutral typed values, overlays, and later phases. It compares LINK Builder
  references in the initializer and immediate callbacks, and checks exact completed LINK identity during validation
  and after construction.
- `RootInitializerScopeTest` covers effective type selection, sequential roots, nesting, retry, cleanup, parallel callers,
  ordinary script roots, Template snapshots, AsBuilder and restored Models.
- `RootInitializerApplyTest` and `RootInitializerJacksonTest` cover framework mutation and callback canaries, provider
  evaluation and the borrowed parser. `JpmsPackageBoundaryTest` exercises the importer against shipped artifact boundaries.
- `RootRecipeConsumerTest` compiles the Schema and downstream Java and Groovy clients separately and runs from JARs.
  Groovy 3 uses the classpath. Groovy 4 and 5 also exercise named modules with the ordinary runtime and Schema descriptors.
  Use matching runtime and Jackson artifacts. An older Jackson adapter bypasses the new guard, and the new Jackson
  adapter links the runtime helper introduced here. The existing Schema and generated-public compatibility direction
  is from an older supported producer to the newer runtime.
- The known named-module Template collection-map dispatch defect is separate from this change. ScHelm's finished-Package
  and render replay remains a consumer-owned release gate after product qualification.

The pull request carries local test results and the exact hosted qualification state. Related issue state and release
placement remain with the Hive.
