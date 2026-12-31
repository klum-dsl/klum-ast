/*
 * The MIT License (MIT)
 *
 * Copyright (c) 2015-2026 Stephan Pauxberger
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package com.blackbuild.klum.ast.runtime.internal;
import com.blackbuild.klum.ast.AssignmentStrategy;
import com.blackbuild.klum.ast.runtime.ModelVisitingPhaseAction;
import com.blackbuild.klum.ast.runtime.KlumModelException;
import com.blackbuild.klum.ast.runtime.KlumException;
import com.blackbuild.klum.ast.runtime.KlumBuilder;
import com.blackbuild.klum.ast.runtime.KlumFactory.BuilderFactoryProvider;
import com.blackbuild.klum.ast.runtime.generated.GeneratedKlumBuilder;
import com.blackbuild.klum.ast.runtime.generated.GeneratedModelSupport;

import com.blackbuild.klum.ast.FieldType;
import com.blackbuild.klum.ast.NoClosure;
import com.blackbuild.klum.ast.Owner;
import com.blackbuild.klum.ast.PostApply;
import com.blackbuild.klum.ast.runtime.KlumModelObject;
import com.blackbuild.klum.ast.runtime.internal.process.BreadcrumbCollector;
import com.blackbuild.klum.ast.runtime.internal.process.ConstructionSession;
import com.blackbuild.klum.ast.runtime.DefaultKlumPhase;
import com.blackbuild.klum.ast.runtime.KlumPhase;
import com.blackbuild.klum.ast.runtime.internal.process.PhaseDriver;
import groovy.lang.Closure;
import groovy.lang.DelegatingMetaClass;
import groovy.lang.GroovyObject;
import groovy.lang.GroovyObjectSupport;
import groovy.lang.MissingMethodException;
import groovy.lang.MissingPropertyException;
import groovy.lang.MetaClass;
import groovy.lang.MetaClassImpl;
import groovy.lang.ProxyMetaClass;
import groovy.lang.Reference;
import groovy.lang.Script;
import groovy.transform.Undefined;
import org.codehaus.groovy.reflection.CachedField;
import org.codehaus.groovy.runtime.metaclass.MethodSelectionException;
import org.codehaus.groovy.runtime.InvokerHelper;
import org.codehaus.groovy.tools.Utilities;
import org.jetbrains.annotations.NotNull;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamClass;
import java.io.Serializable;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.blackbuild.klum.ast.runtime.internal.DslHelper.*;
import static java.lang.String.format;

/**
 * Mutable construction-time counterpart of a DSL Object.
 *
 * <p>Generated Builders inherit this internal support base and own every mutable value until
 * the graph is materialized. A completed model never retains its Builder.</p>
 *
 * <p>The public {@link KlumBuilder} capability deliberately exposes no runtime
 * operations. Generated implementations use this class internally.</p>
 */
@SuppressWarnings({"unused", "unchecked", "java:S100"}) // generated-code ABI hooks
public abstract class InternalKlumBuilder<M> extends GroovyObjectSupport implements KlumBuilder<M>, Serializable {

    public static final String ADD_NEW_DSL_ELEMENT_TO_COLLECTION = "addNewDslElementToCollection";
    public static final String ADD_ELEMENTS_FROM_SCRIPTS_TO_COLLECTION = "addElementsFromScriptsToCollection";
    public static final String ADD_ELEMENTS_FROM_SCRIPTS_TO_MAP = "addElementsFromScriptsToMap";

    private final Class<M> modelType;
    @SuppressWarnings("java:S1948") // generated DSL model implementations are always Serializable
    private M completedModel;
    private boolean sealed;
    private boolean wrapsCompletedModel;
    private boolean template;
    private transient ConstructionSession constructionSession;
    private transient boolean constructionSessionActive;
    private transient AssignmentPolicyScope assignmentPolicyScope;
    private transient InternalKlumBuilder<?> compositionOwner;
    private transient String compositionFieldName;
    private transient SchemaRelationshipDeclaration owningRelationship;

    private String breadcrumbPath;
    private String modelPath;
    private int breadcrumbQuantifier = 1;
    private transient Map<Class<?>, Object> currentTemplates = Collections.emptyMap();
    private final Map<String, Serializable> metadata = new HashMap<>();
    private Map<FieldMetadataDeclaration.Key, Enum<?>> enumFieldMetadata;
    private final Map<Integer, List<Closure<?>>> applyLaterClosures = new TreeMap<>();
    private final List<InternalKlumBuilder<?>> virtualChildren = new ArrayList<>();

    protected InternalKlumBuilder(Class<M> modelType) {
        this.modelType = Objects.requireNonNull(modelType);
    }

    /** Internal hook used by {@link PhaseDriver}; the token remains opaque to clients. */
    public final void $attachConstructionSession(ConstructionSession session) {
        Objects.requireNonNull(session);
        if (constructionSession != null && constructionSession != session)
            throw crossSessionAdoptionError();
        constructionSession = session;
        constructionSessionActive = true;
    }

    /** Internal hook used by {@link PhaseDriver} when the owning root lifecycle ends. */
    public final void $completeConstructionSession(ConstructionSession session) {
        if (constructionSession == session)
            constructionSessionActive = false;
    }

    /** Internal hook used by {@link PhaseDriver} to keep Builder adapters in their owning session. */
    public final boolean $isInActiveConstructionSession(ConstructionSession session) {
        return constructionSession == session && constructionSessionActive;
    }

    public final Class<M> getModelType() {
        return modelType;
    }

    public final boolean isSealed() {
        return sealed;
    }

    public final boolean isTemplate() {
        return template;
    }

    public final void markAsTemplate() {
        template = true;
    }

    public final M getCompletedModel() {
        return completedModel;
    }

    public final void sealTo(M existingModel) {
        if (!modelType.isInstance(existingModel))
            throw new KlumModelException(format("Cannot seal Builder for %s to %s", modelType.getName(), existingModel.getClass().getName()));
        completedModel = existingModel;
        wrapsCompletedModel = true;
        sealed = true;
        // Keep completed LINK reads local to this wrapper; a getProperty override on the
        // Builder type would alter Groovy's static inference for unrelated properties.
        setMetaClass(new DelegatingMetaClass(getMetaClass()) {
            @Override
            public Object getProperty(Object object, String property) {
                if (isCompletedModelProperty(property))
                    return InvokerHelper.getProperty(existingModel, property);
                return super.getProperty(object, property);
            }

            @Override
            public Object getProperty(Class sender, Object receiver, String property, boolean useSuper, boolean fromInsideClass) {
                if (!useSuper && isCompletedModelProperty(property))
                    return InvokerHelper.getProperty(existingModel, property);
                return super.getProperty(sender, receiver, property, useSuper, fromInsideClass);
            }

            private boolean isCompletedModelProperty(String property) {
                // Generated field accessors wrap empty storage. Getter-only Model properties
                // are forwarded only when no existing Builder property owns that name.
                return DslHelper.getField(modelType, property).isPresent()
                        || (super.getMetaProperty(property) == null
                            && InvokerHelper.getMetaClass(existingModel).getMetaProperty(property) != null);
            }
        });
    }

    /** Identifies the generated model implementation. Allocation remains private to graph materialization. */
    protected abstract Class<? extends M> $modelImplementationType();

    private M instantiateModel() {
        Class<? extends M> implementationType = Objects.requireNonNull(
                $modelImplementationType(), "Generated Builder returned no model implementation type");
        if (!(this instanceof GeneratedKlumBuilder<?> generatedBuilder))
            throw new KlumModelException("Only generated Builders can materialize DSL Objects");
        return GeneratedModelSupport.$klum$instantiate(generatedBuilder, implementationType);
    }

    /** Assigns relationship fields after every object in the graph was allocated. */
    protected void $assignRelationships() {
        // generated layers add their declared relationship assignments
    }

    final void allocateModel() {
        if (completedModel != null)
            return;
        completedModel = Objects.requireNonNull(instantiateModel(), "Generated Builder returned no model");
        sealed = true;
    }

    /**
     * Materializes a complete Builder graph in two passes so cycles and self links are preserved.
     */
    static Object materializeGraph(InternalKlumBuilder<?> root) {
        List<InternalKlumBuilder<?>> graph = collectGraph(root);
        graph.forEach(InternalKlumBuilder::allocateModel);
        graph.forEach(InternalKlumBuilder::$assignRelationships);
        return root.getCompletedModel();
    }

    /** Internal adapter hook that materializes a value-only Template graph without lifecycle phases. */
    public static Object materializeTemplateForImport(InternalKlumBuilder<?> root) {
        return materializeGraph(root);
    }

    /** Internal Builder hook that assigns one completed relationship without exposing a model mutator. */
    protected void $assignMaterializedRelationship(String fieldName) {
        Field target = DslHelper.getField(completedModel.getClass(), fieldName)
                .orElseThrow(() -> new MissingPropertyException(fieldName, completedModel.getClass()));
        setFieldValue(completedModel, target, $materializeRelationship(fieldName));
    }

    private static List<InternalKlumBuilder<?>> collectGraph(InternalKlumBuilder<?> root) {
        Set<InternalKlumBuilder<?>> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        List<InternalKlumBuilder<?>> ordered = new ArrayList<>();
        collectGraph(root, visited, ordered);
        return ordered;
    }

    private static void collectGraph(InternalKlumBuilder<?> builder, Set<InternalKlumBuilder<?>> visited, List<InternalKlumBuilder<?>> ordered) {
        if (builder == null || builder.isSealed() || !visited.add(builder))
            return;
        ordered.add(builder);
        builder.compositionRelationshipValues().forEach(value -> collectRelationshipValue(value, visited, ordered));
    }

    private static void collectRelationshipValue(Object value, Set<InternalKlumBuilder<?>> visited, List<InternalKlumBuilder<?>> ordered) {
        if (value instanceof InternalKlumBuilder) {
            collectGraph((InternalKlumBuilder<?>) value, visited, ordered);
        } else if (value instanceof Collection) {
            ((Collection<?>) value).forEach(member -> collectRelationshipValue(member, visited, ordered));
        } else if (value instanceof Map) {
            ((Map<?, ?>) value).values().forEach(member -> collectRelationshipValue(member, visited, ordered));
        }
    }

    private List<Object> compositionRelationshipValues() {
        List<Object> values = new ArrayList<>();
        for (Class<?> layer : DslHelper.getDslHierarchyOf(modelType)) {
            for (Field field : layer.getDeclaredFields()) {
                if (DslHelper.isRelationship(field) && !DslHelper.isOwner(field))
                    addCompositionRelationshipValues(values, field, getInstanceAttribute(field.getName()));
            }
        }
        values.addAll(virtualChildren);
        return values;
    }

    private void addCompositionRelationshipValues(List<Object> target, Field field, Object value) {
        if (DslHelper.isLink(field) || value == null)
            return;
        if (value instanceof Collection<?> collection) {
            collection.forEach(member -> addCompositionRelationshipValues(target, field, member));
        } else if (value instanceof Map<?, ?> map) {
            map.values().forEach(member -> addCompositionRelationshipValues(target, field, member));
        } else if (!DslHelper.isOptionalLink(field) || isCompositionClaimedBy(this, field.getName(), value)) {
            target.add(value);
        }
    }

    /** Called by generated model constructors for non-relationship fields. */
    public final Object $snapshotField(String fieldName) {
        Field schemaField = getModelField(fieldName);
        Object value = getInstanceAttribute(fieldName);
        return isMutableTransient(schemaField) ? value : snapshot(value, schemaField.getType());
    }

    /** Called by generated internal relationship assignment code. */
    public final Object $materializeRelationship(String fieldName) {
        Field schemaField = getModelField(fieldName);
        Object value = getInstanceAttribute(fieldName);
        if (value == null)
            return null;
        if (value instanceof InternalKlumBuilder)
            return ((InternalKlumBuilder<?>) value).getCompletedModel();
        if (value instanceof Map) {
            Map<Object, Object> mapped = newMapSnapshotSource((Map<?, ?>) value, schemaField.getType());
            ((Map<?, ?>) value).forEach((key, member) -> mapped.put(key, completedValue(member)));
            return isMutableTransient(schemaField) ? mapped : makeMapReadOnly(mapped, schemaField.getType());
        }
        if (value instanceof Collection) {
            Collection<Object> mapped = newCollectionSnapshotSource((Collection<?>) value, schemaField.getType());
            ((Collection<?>) value).forEach(member -> mapped.add(completedValue(member)));
            return isMutableTransient(schemaField) ? mapped : makeCollectionReadOnly(mapped, schemaField.getType());
        }
        throw new KlumModelException(format("Relationship field %s.%s contains unsupported value %s", modelType.getName(), fieldName, value.getClass().getName()));
    }

    private static Object completedValue(Object value) {
        return value instanceof InternalKlumBuilder ? ((InternalKlumBuilder<?>) value).getCompletedModel() : value;
    }

    private static boolean isMutableTransient(Field field) {
        return DslHelper.getKlumFieldType(field) == FieldType.TRANSIENT || Modifier.isTransient(field.getModifiers());
    }

    private static Object snapshot(Object value, Class<?> declaredType) {
        if (value == null)
            return null;
        if (value instanceof InternalKlumBuilder)
            return ((InternalKlumBuilder<?>) value).getCompletedModel();
        if (value instanceof EnumSet)
            return ((EnumSet<?>) value).clone();
        if (value instanceof Map) {
            Map<Object, Object> copy = newMapSnapshotSource((Map<?, ?>) value, declaredType);
            ((Map<?, ?>) value).forEach((key, member) -> copy.put(key, completedValue(member)));
            return makeMapReadOnly(copy, declaredType);
        }
        if (value instanceof Collection) {
            Collection<Object> copy = newCollectionSnapshotSource((Collection<?>) value, declaredType);
            ((Collection<?>) value).forEach(member -> copy.add(completedValue(member)));
            return makeCollectionReadOnly(copy, declaredType);
        }
        return value;
    }

    private static Collection<Object> newCollectionSnapshotSource(Collection<?> source, Class<?> declaredType) {
        if (NavigableSet.class.equals(declaredType) || SortedSet.class.equals(declaredType)) {
            Comparator<Object> comparator = source instanceof SortedSet ? (Comparator<Object>) ((SortedSet<?>) source).comparator() : null;
            return new TreeSet<>(comparator);
        }
        if (Set.class.equals(declaredType))
            return new LinkedHashSet<>();
        return new ArrayList<>();
    }

    private static Map<Object, Object> newMapSnapshotSource(Map<?, ?> source, Class<?> declaredType) {
        if (NavigableMap.class.equals(declaredType) || SortedMap.class.equals(declaredType)) {
            Comparator<Object> comparator = source instanceof SortedMap ? (Comparator<Object>) ((SortedMap<?, ?>) source).comparator() : null;
            return new TreeMap<>(comparator);
        }
        return new LinkedHashMap<>();
    }

    private static Object makeCollectionReadOnly(Collection<?> copy, Class<?> declaredType) {
        if (NavigableSet.class.equals(declaredType))
            return Collections.unmodifiableNavigableSet((NavigableSet<?>) copy);
        if (SortedSet.class.equals(declaredType))
            return Collections.unmodifiableSortedSet((SortedSet<?>) copy);
        if (Set.class.equals(declaredType))
            return Collections.unmodifiableSet((Set<?>) copy);
        return Collections.unmodifiableList((List<?>) copy);
    }

    private static Object makeMapReadOnly(Map<?, ?> copy, Class<?> declaredType) {
        if (NavigableMap.class.equals(declaredType))
            return Collections.unmodifiableNavigableMap((NavigableMap<?, ?>) copy);
        if (SortedMap.class.equals(declaredType))
            return Collections.unmodifiableSortedMap((SortedMap<?, ?>) copy);
        return Collections.unmodifiableMap(copy);
    }

    SchemaRelationshipDeclaration readOwningRelationship() {
        if (wrapsCompletedModel)
            return InternalKlumObjectSupport.getOwningRelationship(completedModel);
        return owningRelationship;
    }

    final ModelState exportModelState() {
        Map<FieldMetadataDeclaration.Key, Enum<?>> fieldSnapshot = enumFieldMetadata == null
                ? Map.of() : Map.copyOf(enumFieldMetadata);
        return new ModelState(getBreadcrumbPath(), modelPath, metadata, owningRelationship, fieldSnapshot);
    }

    /**
     * Creates the internal companion retained by a generated DSL Object.
     * Public visibility exists only for generated constructors in arbitrary packages.
     */
    public final KlumObjectCompanion $createCompanion(GroovyObject model) {
        if (template)
            return new KlumTemplateProxy(
                    model,
                    getBreadcrumbPath(),
                    modelPath,
                    TemplateRecipeState.capture(applyLaterClosures),
                    owningRelationship
            );
        return new KlumModelProxy(model, exportModelState());
    }

    static final class ModelState implements Serializable {
        private final String breadcrumbPath;
        private final String modelPath;
        private final Map<String, Serializable> metadata;
        private final SchemaRelationshipDeclaration owningRelationship;
        private final Map<FieldMetadataDeclaration.Key, Enum<?>> enumFieldMetadata;

        private ModelState(String breadcrumbPath, String modelPath, Map<String, Serializable> metadata,
                           SchemaRelationshipDeclaration owningRelationship,
                           Map<FieldMetadataDeclaration.Key, Enum<?>> enumFieldMetadata) {
            this.breadcrumbPath = breadcrumbPath;
            this.modelPath = modelPath;
            this.metadata = new HashMap<>(metadata);
            this.owningRelationship = owningRelationship;
            this.enumFieldMetadata = enumFieldMetadata;
        }

        String getBreadcrumbPath() {
            return breadcrumbPath;
        }

        String getModelPath() {
            return modelPath;
        }

        SchemaRelationshipDeclaration getOwningRelationship() {
            return owningRelationship;
        }

        Map<String, Serializable> getMetadata() {
            return metadata;
        }

        Map<FieldMetadataDeclaration.Key, Enum<?>> getEnumFieldMetadata() {
            return enumFieldMetadata;
        }
    }

    public <T> T getInstanceAttribute(String attributeName) {
        return (T) getFieldValue(this, getField(attributeName));
    }

    public <T> T getInstanceAttributeOrGetter(String attributeName) {
        if (wrapsCompletedModel)
            return (T) InvokerHelper.getProperty(this, attributeName);
        Optional<Field> field = DslHelper.getField(getClass(), attributeName);
        if (field.isPresent())
            return (T) getFieldValue(this, field.get());
        return (T) InvokerHelper.getProperty(this, attributeName);
    }

    public Object getInstanceProperty(String name) {
        return getInstanceAttributeOrGetter(name);
    }

    public void setInstanceAttribute(String name, Object value) {
        $setInstanceAttribute(name, value);
    }

    /** Shared property writer; generated Builders retain a final bridge independent of authored helper names. */
    protected void $setInstanceAttribute(String name, Object value) {
        assertMutable();
        Field schemaField = DslHelper.getField(modelType, name).orElse(null);
        Object normalized = schemaField != null ? normalizeForField(schemaField, value) : value;
        setFieldValue(this, getField(name), normalized);
    }

    public Field getField(String name) {
        return DslHelper.getField(getClass(), name)
                .orElseThrow(() -> new MissingPropertyException(name, getClass()));
    }

    public Field getModelField(String name) {
        return DslHelper.getField(modelType, name)
                .orElseThrow(() -> new MissingPropertyException(name, modelType));
    }

    CachedField getCachedField(String name) {
        return DslHelper.getCachedField(getClass(), name)
                .orElseThrow(() -> new MissingPropertyException(name, getClass()));
    }

    private Object normalizeForField(Field schemaField, Object value) {
        if (!DslHelper.isRelationship(schemaField) || value == null)
            return value;
        if (value instanceof Map) {
            Map<Object, Object> result = newMutableMapLike((Map<?, ?>) value);
            ((Map<?, ?>) value).forEach((key, member) -> result.put(key, normalizeRelationshipValue(schemaField, member)));
            return result;
        }
        if (value instanceof Collection) {
            Collection<Object> result = newMutableCollectionLike((Collection<?>) value);
            ((Collection<?>) value).forEach(member -> result.add(normalizeRelationshipValue(schemaField, member)));
            return result;
        }
        return normalizeRelationshipValue(schemaField, value);
    }

    private Object normalizeRelationshipValue(Field schemaField, Object value) {
        if (value == null)
            return value;
        if (value instanceof InternalKlumBuilder) {
            InternalKlumBuilder<?> builderValue = (InternalKlumBuilder<?>) value;
            if (DslHelper.isOwner(schemaField)) {
                if (!builderValue.isSealed())
                    assertSameConstructionSession(builderValue);
                return value;
            }
            if (builderValue.isSealed() && TemplateManager.isTemplate(builderValue.getCompletedModel()))
                throw templateRelationshipInputError(schemaField);
            if (builderValue.isSealed() && !acceptsCompletedRelationship(schemaField))
                throw completedRelationshipInputError(schemaField);
            if (!builderValue.isSealed()) {
                assertSameConstructionSession(builderValue);
                claimOrRejectBuilderRelationship(schemaField, builderValue);
            }
            return value;
        }
        if (!(value instanceof KlumModelObject))
            throw new KlumModelException(format("Value for relationship %s.%s is neither a Builder nor a completed DSL Object", modelType.getName(), schemaField.getName()));
        if (TemplateManager.isTemplate(value))
            throw templateRelationshipInputError(schemaField);
        if (!acceptsCompletedRelationship(schemaField))
            throw completedRelationshipInputError(schemaField);
        return FactoryHelper.wrapCompletedModel(value);
    }

    private static boolean acceptsCompletedRelationship(Field schemaField) {
        return DslHelper.isLink(schemaField) || DslHelper.isOptionalLink(schemaField);
    }

    private void claimOrRejectBuilderRelationship(Field schemaField, InternalKlumBuilder<?> child) {
        if (DslHelper.isLink(schemaField)) {
            if (child.compositionOwner == null)
                throw new KlumModelException(format(
                        "Fresh Builder inputs are not supported for LINK relationship %s.%s; use a completed DSL Object or attach the Builder through OPTIONAL_LINK composition",
                        modelType.getName(), schemaField.getName()));
            return;
        }
        if (DslHelper.isOptionalLink(schemaField)) {
            if (child.compositionOwner == null) {
                claimComposition(schemaField, child);
            }
            return;
        }
        if (child.compositionOwner == child
                && DslHelper.isOptionalLink(child.getModelField(child.compositionFieldName))) {
            claimComposition(schemaField, child);
            return;
        }
        if (child.compositionOwner != null)
            throw new KlumModelException(format(
                    "Builder for %s is already claimed by composition relationship %s.%s and cannot be attached to composition relationship %s.%s",
                    child.modelType.getName(), child.compositionOwner.modelType.getName(), child.compositionFieldName,
                    modelType.getName(), schemaField.getName()));
        claimComposition(schemaField, child);
    }

    private void claimComposition(Field schemaField, InternalKlumBuilder<?> child) {
        SchemaRelationshipDeclaration declaration = new SchemaRelationshipDeclaration(schemaField);
        child.compositionOwner = this;
        child.compositionFieldName = schemaField.getName();
        child.owningRelationship = declaration;
    }

    private static boolean isCompositionClaimedBy(InternalKlumBuilder<?> parent, String fieldName, Object value) {
        return value instanceof InternalKlumBuilder<?> builder
                && builder.compositionOwner == parent
                && Objects.equals(builder.compositionFieldName, fieldName);
    }

    boolean ownsRelationshipValue(String fieldName, Object value) {
        Field field = getModelField(fieldName);
        return !DslHelper.isLink(field)
                && (!DslHelper.isOptionalLink(field) || isCompositionClaimedBy(this, fieldName, value));
    }

    private KlumModelException completedRelationshipInputError(Field schemaField) {
        return new KlumModelException(format(
                "Completed DSL Object inputs are only supported for LINK relationships or OPTIONAL_LINK relationships (%s.%s)",
                modelType.getName(),
                schemaField.getName()
        ));
    }

    private KlumModelException templateRelationshipInputError(Field schemaField) {
        return new KlumModelException(format(
                "Cannot use a Template as relationship value %s.%s. "
                        + "Rehydrate it with Template.With, copyFrom, or another Template/copy API so a fresh Builder graph is created.",
                modelType.getName(),
                schemaField.getName()
        ));
    }

    private void assertSameConstructionSession(InternalKlumBuilder<?> child) {
        if (constructionSession == null && child.constructionSession == null)
            return;
        assertConstructionSessionActive();
        child.assertConstructionSessionActive();
        if (constructionSession != child.constructionSession)
            throw crossSessionAdoptionError();
    }

    private static KlumModelException crossSessionAdoptionError() {
        return new KlumModelException("Cannot adopt a Builder from a different Construction session. "
                + "Call Create.AsBuilder() inside the owning root Builder lifecycle and attach that Builder there; "
                + "Builders cannot cross root lifecycles.");
    }

    private static Collection<Object> newMutableCollectionLike(Collection<?> source) {
        if (source instanceof SortedSet)
            return new TreeSet<>((Comparator<Object>) ((SortedSet<?>) source).comparator());
        if (source instanceof Set)
            return new LinkedHashSet<>();
        return new ArrayList<>();
    }

    private static Map<Object, Object> newMutableMapLike(Map<?, ?> source) {
        if (source instanceof SortedMap)
            return new TreeMap<>((Comparator<Object>) ((SortedMap<?, ?>) source).comparator());
        return new LinkedHashMap<>();
    }

    /**
     * Applies named values and a configuration closure to this Builder.
     * @param values named values translated into Builder method calls
     * @param body closure executed against this Builder
     * @return this Builder
     */
    public Object apply(Map<String, ?> values, Closure<?> body) {
        return applyConfiguration(builder -> builder.applyOnly(values, body));
    }

    @Override
    public final void applyStruct(Map<?, ?> body) {
        applyStruct(body, modelType.getName() + ".Builder.applyStruct");
    }

    @Override
    public final void applyStruct(Map<?, ?> body, String sourceName) {
        StructuredInputSupport.applyToBuilder(this, body, sourceName);
    }

    InternalKlumBuilder<M> applyConfiguration(Consumer<InternalKlumBuilder<M>> configuration) {
        assertMutable();
        RootInitializerScope.requireApplyAllowed(this);
        configuration.accept(this);
        if (!template)
            LifecycleHelper.executeLifecycleMethods(this, PostApply.class);
        return this;
    }

    public Object apply(Map<String, ?> values) {
        return apply(values, null);
    }

    public Object apply(Closure<?> body) {
        return apply(null, body);
    }

    public void applyOnly(Map<String, ?> values, Closure<?> body) {
        assertMutable();
        applyNamedParameters(values);
        applyClosure(body);
    }

    private void assertMutable() {
        assertConstructionSessionActive();
        if (sealed)
            throw new KlumModelException("A sealed Builder cannot be configured");
    }

    protected void $klum$writeFieldMetadata(Class<?> schema, String field, Enum<?> value) {
        assertMutable();
        if (template)
            throw new KlumModelException("Cannot write field metadata on a Template Builder: " + field);
        PhaseDriver.requireCurrentConstructionSession(this);
        if (value == null)
            throw new KlumModelException("Field metadata requires a non-null enum value: " + field);
        if (schema != modelType)
            throw new KlumModelException("Field metadata requires the exact declaring Schema: " + schema.getName() + "." + field);
        FieldMetadataDeclaration declaration = FieldMetadataDeclaration.find(schema, field, value.getDeclaringClass())
                .orElseThrow(() -> new KlumModelException("No matching field metadata declaration: " + schema.getName() + "." + field));
        setFieldMetadataOverride(declaration.key(), value.name().equals(declaration.defaultConstant()) ? null : value);
    }

    void setFieldMetadataOverride(FieldMetadataDeclaration.Key key, Enum<?> override) {
        if (override == null) {
            if (enumFieldMetadata != null) enumFieldMetadata.remove(key);
            return;
        }
        if (enumFieldMetadata == null) enumFieldMetadata = new HashMap<>();
        enumFieldMetadata.put(key, override);
    }

    /** Reserved linkage bridge so Schema Builder helpers can retain the name {@code assertMutable}. */
    protected void $klum$assertMutable() {
        assertMutable();
    }

    protected void $klum$assertAssignmentMutable() {
        assertMutable();
        if (constructionSession != null)
            PhaseDriver.requireCurrentConstructionSession(this);
        if (assignmentPolicyScope != null && assignmentPolicyScope.owner() != Thread.currentThread())
            throw new KlumModelException("An assignment policy block can only be used on its owning thread.");
    }

    protected void $klum$withAssignmentPolicy(AssignmentStrategy strategy, Closure<?> closure) {
        $klum$assertAssignmentMutable();
        if (constructionSession == null && !(template && TemplateManager.isDefiningTemplate()))
            PhaseDriver.requireCurrentConstructionSession(this);
        Objects.requireNonNull(strategy, "strategy");
        Closure<?> configuration = (Closure<?>) Objects.requireNonNull(closure, "closure").clone();

        AssignmentPolicyScope previous = assignmentPolicyScope;
        assignmentPolicyScope = new AssignmentPolicyScope(strategy, Thread.currentThread());
        try {
            applyClosure(configuration);
        } finally {
            assignmentPolicyScope = previous;
        }
    }

    protected AssignmentStrategy $klum$assignmentPolicyOr(AssignmentStrategy fallback) {
        $klum$assertAssignmentMutable();
        return assignmentPolicyScope == null ? fallback : assignmentPolicyScope.strategy();
    }

    private record AssignmentPolicyScope(AssignmentStrategy strategy, Thread owner) {}

    private void assertConstructionSessionActive() {
        if (constructionSession != null && !constructionSessionActive)
            throw new KlumModelException("Cannot use a Builder after its Construction session has completed. "
                    + "Create and attach a fresh child with Create.AsBuilder() inside the owning root Builder lifecycle.");
    }

    private void applyClosure(Closure<?> body) {
        if (body == null)
            return;
        body.setDelegate(this);
        body.setResolveStrategy(Closure.DELEGATE_ONLY);
        BuilderDispatchSupport.call(body);
    }

    private void applyNamedParameters(Map<String, ?> values) {
        if (values == null)
            return;
        for (Map.Entry<String, ?> entry : values.entrySet())
            applyNamedParameter(entry.getKey(), entry.getValue());
    }

    private void applyNamedParameter(String key, Object value) {
        if (FieldMetadataDeclaration.isOperationName(getClass(), key))
            throw unknownNamedMapCall(key, null);
        if (value == null)
            relationshipField(key).filter(this::isDirectRelationship)
                    .ifPresent(field -> checkNullRelationshipSelection(key, field));
        try {
            InvokerHelper.invokeMethod(this, key, value);
        } catch (RuntimeException exception) {
            RuntimeException missingMethod = exception;
            if (findMissingMethodExceptionType(missingMethod.getClass()) == null) {
                Throwable cause = exception.getCause();
                if (!(cause instanceof RuntimeException)
                        || findMissingMethodExceptionType(cause.getClass()) == null)
                    throw exception;
                missingMethod = (RuntimeException) cause;
            }
            if (!isNamedParameterDispatchFailure(missingMethod, key))
                throw exception;
            throw unknownNamedMapCall(key, missingMethod);
        }
    }

    private KlumModelException unknownNamedMapCall(String key, RuntimeException cause) {
        return new KlumModelException(format(
                "Unknown named-map Builder call '%s' for Model %s. Each named-map entry calls a public Builder method with exactly one argument.",
                key, modelType.getName()), cause);
    }

    private boolean isNamedParameterDispatchFailure(RuntimeException exception, String key) {
        if (key == null)
            return false;
        StackTraceElement[] stack = exception.getStackTrace();
        if (!hasNamedMapDispatchOrigin(stack))
            return false;
        try {
            // Groovy scripts can load a separate MissingMethodException class; inspect its public API across classloaders.
            Class<?> exceptionType = findMissingMethodExceptionType(exception.getClass());
            String missingMethod = (String) exceptionType.getMethod("getMethod").invoke(exception);
            Class<?> receiverType = (Class<?>) exceptionType.getMethod("getType").invoke(exception);
            String receiverName = receiverType.getName();
            return key.equals(missingMethod)
                    && (receiverName.equals(modelType.getName())
                    || receiverName.equals(modelType.getName() + "$Builder")
                    || receiverName.equals(getClass().getName()));
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }

    private boolean hasNamedMapDispatchOrigin(StackTraceElement[] stack) {
        for (StackTraceElement frame : stack) {
            String className = frame.getClassName();
            String methodName = frame.getMethodName();
            if (className.startsWith("java.") || className.startsWith("org.codehaus.groovy.")
                    || className.startsWith("groovy.lang."))
                continue;
            boolean namedParameterDispatch = className.equals(InternalKlumBuilder.class.getName())
                    && methodName.equals("applyNamedParameter");
            boolean builderMethodMissing = methodName.equals("methodMissing") && className.endsWith("$Builder");
            return namedParameterDispatch || builderMethodMissing;
        }
        return false;
    }

    /**
     * Finds Groovy's exception type by binary name because scripts can load it through an isolated classloader.
     */
    @SuppressWarnings("java:S1872")
    private Class<?> findMissingMethodExceptionType(Class<?> type) {
        for (Class<?> current = type; current != null; current = current.getSuperclass())
            if (current.getName().equals(MissingMethodException.class.getName()))
                return current;
        return null;
    }

    private void checkNullRelationshipSelection(String key, Field field) {
        // Dynamic MetaClasses may resolve invocation differently from ordinary method lookup.
        if (!usesStandardMethodSelection())
            return;
        // InvokerHelper converts a bare null argument to EMPTY_ARGS. Use that exact selection input.
        // Select outside the invocation: failures inside a selected mutator are not map diagnostics.
        try {
            getMetaClass().getMetaMethod(key, InvokerHelper.EMPTY_ARGS);
        } catch (MethodSelectionException failure) {
            String setter = "set" + Character.toUpperCase(field.getName().charAt(0)) + field.getName().substring(1);
            throw new KlumModelException(format(
                    "Explicit null for Builder operation/key '%s' on Model %s is ambiguous. "
                            + "Omit the key to preserve existing configuration, or use an explicitly typed setter "
                            + "inside a Builder closure to deliberately clear the relationship (for example, %s((%s) null)). "
                            + "Construction path: %s",
                    key, modelType.getName(), setter, field.getType().getSimpleName(), getBreadcrumbPath()), failure);
        }
    }

    private boolean usesStandardMethodSelection() {
        MetaClass metaClass = getMetaClass();
        if (metaClass.getClass() == ProxyMetaClass.class) {
            ProxyMetaClass proxy = (ProxyMetaClass) metaClass;
            return proxy.getInterceptor() != null
                    && proxy.getInterceptor().getClass() == BreadCrumbVerbInterceptor.class
                    && proxy.getAdaptee().getClass() == MetaClassImpl.class;
        }
        return metaClass.getClass() == MetaClassImpl.class;
    }

    private boolean isDirectRelationship(Field field) {
        if (!isDslType(field.getType()) || isOwner(field))
            return false;
        FieldType type = getKlumFieldType(field);
        return type == FieldType.DEFAULT || type == FieldType.PROTECTED
                || type == FieldType.LINK || type == FieldType.OPTIONAL_LINK;
    }

    private Optional<Field> relationshipField(String key) {
        Optional<Field> direct = DslHelper.getField(modelType, key);
        if (direct.isPresent() || !key.startsWith("set") || key.length() <= 3)
            return direct;
        String name = key.substring(3);
        if (name.length() < 2 || !Character.isUpperCase(name.charAt(1)))
            name = Character.toLowerCase(name.charAt(0)) + name.substring(1);
        return DslHelper.getField(modelType, name);
    }

    /**
     * Copies all non-null/non-empty recipe values from the template to this Builder.
     * @param template the recipe to apply
     */
    public void copyFrom(Object template) {
        if (template != null) {
            assertMutable();
            if (template instanceof InternalKlumBuilder)
                assertValidBuilderCopySource((InternalKlumBuilder<?>) template);
            CopyHandler.copyToFrom(this, template);
            copyApplyLaterClosuresFrom(template);
        }
    }

    private void assertValidBuilderCopySource(InternalKlumBuilder<?> sourceBuilder) {
        if (sourceBuilder.sealed)
            throw new KlumModelException("Cannot copy from a sealed Builder. "
                    + "Use its completed model for a values-only copy, or copy from a marked Template to replay recipe actions.");
        if (constructionSession == null
                || sourceBuilder.constructionSession == null
                || constructionSession != sourceBuilder.constructionSession
                || !sourceBuilder.constructionSessionActive)
            throw new KlumModelException("Cannot copy from a Builder outside this active Construction session. "
                    + "Create the source with Create.AsBuilder() inside the same root Builder lifecycle.");
    }

    /** Internal target used by generated typed copyFrom overloads. */
    public void copyFromRecipe(Object template) {
        copyFrom(template);
    }

    public Object getNullableKey() {
        return DslHelper.getKeyField(modelType)
                .map(Field::getName)
                .map(this::getInstanceProperty)
                .orElse(null);
    }

    Object getKey() {
        return DslHelper.getKeyField(modelType)
                .map(Field::getName)
                .map(this::getInstanceProperty)
                .orElseThrow(AssertionError::new);
    }

    public Object getSingleOwner() {
        Set<Object> owners = getOwners();
        if (owners.size() > 1)
            throw new KlumModelException("Object has more than one distinct owner");
        return owners.stream().findFirst().orElse(null);
    }

    public Set<Object> getOwners() {
        return getFieldsAnnotatedWith(getClass(), Owner.class)
                .filter(field -> field.getAnnotation(Owner.class).converter() == NoClosure.class)
                .filter(field -> !field.getAnnotation(Owner.class).transitive())
                .filter(field -> !field.getAnnotation(Owner.class).root())
                .map(Field::getName)
                .map(this::getInstanceProperty)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    /**
     * Creates a new '{{fieldName}}' Builder {{param:type?with the given type}} or configures the existing Builder.
     * The resulting Builder is configured by the optional values and closure.
     * @param namedParams the optional parameters
     * @param fieldOrMethodName the name of the field to set or Builder method to call
     * @param type the model type of the new Builder
     * @param key the key to use for the new Builder
     * @param body the closure used to configure the Builder
     * @param <T> the generated Builder type
     * @return the newly created or existing Builder
     */
    public <T> T createSingleChild(Map<String, Object> namedParams, String fieldOrMethodName, Class<T> type, boolean explicitType, String key, Closure<T> body) {
        return (T) createSingleChildWithConfiguration(fieldOrMethodName, type, explicitType, key,
                builder -> builder.applyOnly(namedParams, body));
    }

    <T> InternalKlumBuilder<T> createSingleChildWithConfiguration(String fieldOrMethodName, Class<T> type,
                boolean explicitType, String key, Consumer<InternalKlumBuilder<T>> configuration) {
        return createSingleChildWithConfiguration(fieldOrMethodName, type, explicitType, key, configuration,
                child -> callSetterOrMethod(fieldOrMethodName, child));
    }

    <T> InternalKlumBuilder<T> createVirtualChildWithConfiguration(String methodName, Class<T> type,
            Consumer<InternalKlumBuilder<T>> configuration, Consumer<InternalKlumBuilder<T>> sink) {
        return createSingleChildWithConfiguration(methodName, type, false, null, configuration,
                child -> callSetterOrMethod(methodName, child, ignored -> sink.accept(child)));
    }

    private <T> InternalKlumBuilder<T> createSingleChildWithConfiguration(String fieldOrMethodName, Class<T> type,
            boolean explicitType, String key, Consumer<InternalKlumBuilder<T>> configuration,
            Consumer<InternalKlumBuilder<T>> attachment) {
        assertMutable();
        return BreadcrumbCollector.withBreadcrumb(null, explicitType ? shortNameFor(type) : null, key, () -> {
            ChildTarget target = resolveSingleChildTarget(fieldOrMethodName, type);
            InternalKlumBuilder<?> existing = target.existingBuilder();
            RootInitializerScope.requireApplyAllowed(existing);
            String effectiveKey = resolveKeyForFieldFromAnnotation(fieldOrMethodName, target.member()).orElse(key);
            if (existing != null)
                return configureExistingChild(existing, type, explicitType, effectiveKey, configuration);

            InternalKlumBuilder<T> created = FactoryHelper.prepareNestedBuilder(type, effectiveKey, template, configuration);
            attachment.accept(created);
            return created;
        });
    }

    /**
     * Creates an owned child selected by its generated factory without opening a root lifecycle.
     *
     * <p>The provider exposes the factory's active-session view. Its selected public Builder type
     * is preserved for generated static signatures while this method keeps the existing child
     * creation and materialization path.</p>
     */
    @SuppressWarnings("unchecked")
    public Object createSingleChild(Map<String, Object> namedParams, String fieldOrMethodName,
                                    BuilderFactoryProvider<?, ?> factory,
                                    String key, Closure<?> body) {
        assertMutable();
        return createSingleChild(namedParams, fieldOrMethodName,
                selectedModelType(factory), true, key, (Closure) body);
    }

    private static Class<?> selectedModelType(BuilderFactoryProvider<?, ?> factory) {
        return factory.AsBuilder().getModelType();
    }

    private ChildTarget resolveSingleChildTarget(String fieldOrMethodName, Class<?> type) {
        Optional<Field> field = DslHelper.getField(modelType, fieldOrMethodName);
        if (field.isPresent())
            return new ChildTarget(field.get(), getInstanceAttribute(fieldOrMethodName));

        AnnotatedElement virtualSetter = DslHelper.getVirtualSetter(getClass(), fieldOrMethodName, type)
                .orElseThrow(() -> new KlumModelException(format(
                        "Neither field nor single argument method named %s with type %s found in %s",
                        fieldOrMethodName, type, modelType)));
        return new ChildTarget(virtualSetter, null);
    }

    private <T> InternalKlumBuilder<T> configureExistingChild(InternalKlumBuilder<?> existingBuilder, Class<T> type,
                boolean explicitType, String effectiveKey, Consumer<InternalKlumBuilder<T>> configuration) {
        if (explicitType && !type.isAssignableFrom(existingBuilder.getModelType()))
            throw new KlumModelException(format("Type mismatch: %s is not compatible with %s",
                    existingBuilder.getModelType().getName(), type.getName()));
        if (!Objects.equals(effectiveKey, existingBuilder.getNullableKey()))
            throw new KlumModelException(format("Key mismatch: %s != %s", effectiveKey, existingBuilder.getNullableKey()));
        existingBuilder.increaseBreadcrumbQuantifier();
        InternalKlumBuilder<T> typedBuilder = (InternalKlumBuilder<T>) existingBuilder;
        return typedBuilder.applyConfiguration(configuration);
    }

    private record ChildTarget(AnnotatedElement member, InternalKlumBuilder<?> existingBuilder) {
    }

    /**
     * Sets '{{fieldName}}' on this Builder, or calls a Builder method with that name.
     * @param fieldOrMethodName the field or method name
     * @param value the value to set
     * @param <T> the value type
     * @return the supplied value
     */
    public <T> T setSingleField(String fieldOrMethodName, T value) {
        assertMutable();
        return BreadcrumbCollector.withBreadcrumb(() -> {
            callSetterOrMethod(fieldOrMethodName, value);
            return value;
        });
    }

    /**
     * Adds an aggregation fallback during {@code @AutoLink} processing without replacing configured values.
     * The target must already be a completed model or a Builder claimed by another composition relationship.
     */
    public <T> T link(String fieldName, T target) {
        assertMutable();
        Field schemaField = getModelField(fieldName);
        if (!DslHelper.isRelationship(schemaField) || (!DslHelper.isLink(schemaField) && !DslHelper.isOptionalLink(schemaField)))
            throw new KlumModelException(format("Field %s.%s is not a LINK or OPTIONAL_LINK relationship", modelType.getName(), fieldName));
        Object current = getInstanceAttribute(fieldName);
        boolean occupied = current != null
                && (!(current instanceof Collection<?>) && !(current instanceof Map<?, ?>)
                || current instanceof Collection<?> collection && !collection.isEmpty()
                || current instanceof Map<?, ?> map && !map.isEmpty());
        if (occupied)
            throw new KlumModelException(format("Cannot add Auto-Link fallback for occupied relationship %s.%s", modelType.getName(), fieldName));
        if (target instanceof InternalKlumBuilder<?> builder && !builder.isSealed() && builder.compositionOwner == null)
            throw new KlumModelException(format("Auto-Link fallback %s.%s requires a completed model or an already composition-claimed Builder", modelType.getName(), fieldName));
        if (current instanceof Collection<?> && target instanceof Iterable<?> iterable) {
            addElementsToCollection(fieldName, iterable);
        } else if (current instanceof Map<?, ?> && target instanceof Map<?, ?> map) {
            addElementsToMap(fieldName, map);
        } else {
            setSingleField(fieldName, target);
        }
        return target;
    }

    public <T> T setSingleFieldViaConverter(String fieldOrMethodName, Class<?> converterType, String converterMethod, Object... args) {
        assertMutable();
        return setSingleField(fieldOrMethodName, createObjectViaConverter(converterType, converterMethod, args));
    }

    private <T> T createObjectViaConverter(Class<?> converterType, String converterMethod, Object... args) {
        if (converterMethod == null)
            return (T) InvokerHelper.invokeConstructorOf(converterType, args);
        return (T) InvokerHelper.invokeMethod(converterType, converterMethod, args);
    }

    private void callSetterOrMethod(String fieldOrMethodName, Object value) {
        callSetterOrMethod(fieldOrMethodName, value, supplied -> InvokerHelper.invokeMethod(this, fieldOrMethodName, supplied));
    }

    private void callSetterOrMethod(String fieldOrMethodName, Object value, Consumer<Object> virtualSink) {
        boolean hasStorageField = DslHelper.getCachedField(getClass(), fieldOrMethodName).isPresent();
        if (hasStorageField)
            setInstanceAttribute(fieldOrMethodName, value);
        else {
            virtualSink.accept(value);
            if (value instanceof InternalKlumBuilder)
                virtualChildren.add((InternalKlumBuilder<?>) value);
        }
        Object storedValue = hasStorageField
                ? getInstanceAttribute(fieldOrMethodName)
                : value;
        setModelPathOfInnerBuilder(storedValue, fieldOrMethodName);
    }

    /**
     * Adds an existing '{{singleElementName}}' to the Builder's '{{fieldName}}' collection.
     * @param fieldName the collection field name
     * @param element the element to add
     * @param <T> the element type
     * @return the added element
     */
    public <T> T addElementToCollection(String fieldName, T element) {
        assertMutable();
        Field schemaField = getModelField(fieldName);
        Object stored = DslHelper.isRelationship(schemaField) ? normalizeRelationshipValue(schemaField, element) : forceCastClosure(element, DslHelper.getElementType(schemaField));
        Collection<Object> target = getInstanceAttribute(fieldName);
        target.add(stored);
        setModelPathOfInnerBuilder(stored, fieldName + "[" + (target.size() - 1) + "]");
        return element;
    }

    public <T> T addElementToCollectionViaConverter(String fieldOrMethodName, Class<?> converterType, String converterMethod, Object... args) {
        assertMutable();
        return addElementToCollection(fieldOrMethodName, createObjectViaConverter(converterType, converterMethod, args));
    }

    /**
     * Creates a new '{{singleElementName}}' Builder {{param:type?with the given type}} and adds it to the Builder's '{{fieldName}}' collection.
     * The newly created Builder is configured by the optional values and closure.
     * @param namedParams the optional parameters
     * @param collectionName the collection field name
     * @param type the model type of the new Builder
     * @param key the key to use for the new Builder
     * @param body the closure used to configure the Builder
     * @param <T> the generated Builder type
     * @return the newly created Builder
     */
    public <T> T addNewDslElementToCollection(Map<String, Object> namedParams, String collectionName, Class<? extends T> type, boolean explicitType, String key, Closure<T> body) {
        return (T) addNewDslElementToCollectionWithConfiguration(collectionName, type, explicitType, key,
                builder -> builder.applyOnly(namedParams, body));
    }

    /** Shares ordinary preparation through PostApply, then ordinary claim, insertion and placement. */
    <T> InternalKlumBuilder<T> addNewDslElementToCollectionWithConfiguration(String collectionName, Class<T> type,
            boolean explicitType, String key, Consumer<InternalKlumBuilder<T>> configuration) {
        assertMutable();
        return BreadcrumbCollector.withBreadcrumb(null, explicitType ? shortNameFor(type) : null, key, () -> {
            InternalKlumBuilder<T> created = FactoryHelper.prepareNestedBuilder(type, key, template, configuration);
            addElementToCollection(collectionName, created);
            return created;
        });
    }

    /** Adds an owned collection child selected by its generated factory in the current session. */
    @SuppressWarnings("unchecked")
    public Object addNewDslElementToCollection(Map<String, Object> namedParams, String collectionName,
                                                BuilderFactoryProvider<?, ?> factory,
                                                String key, Closure<?> body) {
        assertMutable();
        return addNewDslElementToCollection(namedParams, collectionName,
                selectedModelType(factory), true, key, (Closure) body);
    }

    /**
     * Adds one or more existing '{{singleElementName}}' values to the Builder's '{{fieldName}}' collection.
     * @param fieldName the collection field name
     * @param elements the elements to add
     */
    public void addElementsToCollection(String fieldName, Object... elements) {
        assertMutable();
        Arrays.stream(elements).forEach(element -> addElementToCollection(fieldName, element));
    }

    /**
     * Adds one or more existing '{{singleElementName}}' values to the Builder's '{{fieldName}}' collection.
     * @param fieldName the collection field name
     * @param elements the elements to add
     */
    public void addElementsToCollection(String fieldName, Iterable<?> elements) {
        assertMutable();
        elements.forEach(element -> addElementToCollection(fieldName, element));
    }

    /**
     * Rehydrates marked Templates as fresh owned children, configures each child, and appends them to a collection relationship.
     * @param fieldName the collection field name
     * @param templates the marked Templates to rehydrate
     * @param configuration the configuration applied once to each fresh child Builder
     */
    public void addTemplatesToCollection(String fieldName, Iterable<?> templates, Closure<?> configuration) {
        addTemplates(fieldName, templates, configuration, builder -> addElementToCollection(fieldName, builder));
    }

    /** Attaches a projected batch of child Builders and returns the producer's original container. */
    public <C extends Collection<?>> C addProjectedBuildersFromCollectionToCollection(String fieldName, C builders) {
        assertMutable();
        builders.forEach(builder -> addElementToCollection(fieldName, builder));
        return builders;
    }

    /** Attaches the values of a projected map to a collection relationship and returns the same map. */
    public <T extends Map<?, ?>> T addProjectedBuildersFromMapToCollection(String fieldName, T builders) {
        assertMutable();
        builders.values().forEach(builder -> addElementToCollection(fieldName, builder));
        return builders;
    }

    public <K, V> void addElementsToMap(String fieldName, Map<K, V> values) {
        assertMutable();
        values.forEach((key, value) -> addElementToMap(fieldName, key, value));
    }

    /** Attaches a projected map of child Builders, preserving its keys, then returns that same map. */
    public <T extends Map<?, ?>> T addProjectedBuildersFromMapToMap(String fieldName, T builders) {
        assertMutable();
        builders.forEach((key, builder) -> addElementToMap(fieldName, key, builder));
        return builders;
    }

    /** Attaches a projected collection to a keyed relationship and returns the producer's original collection. */
    public <C extends Collection<?>> C addProjectedBuildersFromCollectionToMap(String fieldName, C builders) {
        assertMutable();
        builders.forEach(builder -> addElementToMap(fieldName, null, builder));
        return builders;
    }

    public <V> void addElementsToMap(String fieldName, Iterable<V> values) {
        assertMutable();
        values.forEach(value -> addElementToMap(fieldName, null, value));
    }

    public void addElementsToMap(String fieldName, Object... values) {
        assertMutable();
        Arrays.stream(values).forEach(value -> addElementToMap(fieldName, null, value));
    }

    /**
     * Rehydrates marked Templates as fresh owned children, configures each child, and adds them to a map relationship using normal key derivation.
     * @param fieldName the map field name
     * @param templates the marked Templates to rehydrate
     * @param configuration the configuration applied once to each fresh child Builder
     */
    public void addTemplatesToMap(String fieldName, Iterable<?> templates, Closure<?> configuration) {
        addTemplates(fieldName, templates, configuration, builder -> addElementToMap(fieldName, null, builder));
    }

    private void addTemplates(String fieldName, Iterable<?> templates, Closure<?> configuration,
                              Consumer<InternalKlumBuilder<?>> attachment) {
        assertMutable();
        Objects.requireNonNull(configuration, "configuration");
        Class<?> declaredType = getClassFromType(DslHelper.getElementType(getModelField(fieldName)));
        List<Object> validatedTemplates = validatedTemplateSnapshot(fieldName, declaredType, templates);
        validatedTemplates.forEach(template -> attachment.accept(
                FactoryHelper.prepareNestedBuilderFromTemplate(declaredType, template, configuration)
        ));
    }

    private List<Object> validatedTemplateSnapshot(String fieldName, Class<?> declaredType, Iterable<?> templates) {
        List<Object> snapshot = new ArrayList<>();
        templates.forEach(snapshot::add);
        for (Object template : snapshot) {
            if (!TemplateManager.isTemplate(template))
                throw new KlumModelException(format(
                        "withTemplates for %s.%s accepts only marked Templates; received %s",
                        modelType.getName(), fieldName, template == null ? "null" : template.getClass().getName()
                ));
            if (!declaredType.isInstance(template))
                throw new KlumModelException(format(
                        "Template type %s is not compatible with relationship %s.%s of element type %s",
                        template.getClass().getName(), modelType.getName(), fieldName, declaredType.getName()
                ));
        }
        return snapshot;
    }

    /**
     * Creates a new '{{singleElementName}}' Builder {{param:type?with the given type}} and adds it to the Builder's '{{fieldName}}' map.
     * The newly created Builder is configured by the optional values and closure.
     * @param namedParams the optional parameters
     * @param mapName the map field name
     * @param type the model type of the new Builder
     * @param key the key to use for the new Builder
     * @param body the closure used to configure the Builder
     * @param <T> the generated Builder type
     * @return the newly created Builder
     */
    public <T> T addNewDslElementToMap(Map<String, Object> namedParams, String mapName, Class<? extends T> type, boolean explicitType, String key, Closure<T> body) {
        return (T) addNewDslElementToMapWithConfiguration(mapName, type, explicitType, key,
                builder -> builder.applyOnly(namedParams, body));
    }

    <T> InternalKlumBuilder<T> addNewDslElementToMapWithConfiguration(String mapName, Class<T> type,
                boolean explicitType, String key, Consumer<InternalKlumBuilder<T>> configuration) {
        assertMutable();
        return BreadcrumbCollector.withBreadcrumb(null, explicitType ? shortNameFor(type) : null, key, () -> {
            InternalKlumBuilder<?> existing = ((Map<String, InternalKlumBuilder<?>>) getInstanceAttributeOrGetter(mapName)).get(key);
            if (existing != null) {
                if (explicitType && !type.isAssignableFrom(existing.getModelType()))
                    throw new KlumModelException(format("Type mismatch: %s is not compatible with %s",
                            existing.getModelType().getName(), type.getName()));
                InternalKlumBuilder<T> typedBuilder = (InternalKlumBuilder<T>) existing;
                return typedBuilder.applyConfiguration(configuration);
            }
            InternalKlumBuilder<T> created = FactoryHelper.prepareNestedBuilder(type, key, template, configuration);
            doAddElementToMap(mapName, key, created);
            return created;
        });
    }

    /** Adds an owned map child selected by its generated factory in the current session. */
    @SuppressWarnings("unchecked")
    public Object addNewDslElementToMap(Map<String, Object> namedParams, String mapName,
                                         BuilderFactoryProvider<?, ?> factory,
                                         String key, Closure<?> body) {
        assertMutable();
        return addNewDslElementToMap(namedParams, mapName,
                selectedModelType(factory), true, key, (Closure) body);
    }

    public <K, V> V addElementToMap(String fieldName, K key, V value) {
        assertMutable();
        doAddElementToMap(fieldName, key, value);
        return value;
    }

    public <K, V> V addElementToMapViaConverter(String fieldOrMethodName, Class<?> converterType, String converterMethod, K key, Object... args) {
        assertMutable();
        return addElementToMap(fieldOrMethodName, key, createObjectViaConverter(converterType, converterMethod, args));
    }

    private <K, V> void doAddElementToMap(String fieldName, K key, V value) {
        Field schemaField = getModelField(fieldName);
        Object keySource = normalizeRelationshipValueIfNecessary(schemaField, value);
        key = determineKeyFromMappingClosure(fieldName, keySource, key);
        if (key == null && DslHelper.isKeyed(DslHelper.getClassFromType(DslHelper.getElementType(schemaField))))
            key = (K) ((InternalKlumBuilder<?>) keySource).getKey();
        if (key == null)
            throw new IllegalArgumentException("Key is null");
        Object stored = DslHelper.isRelationship(schemaField) ? keySource : forceCastClosure(value, DslHelper.getElementType(schemaField));
        Map<K, Object> target = getInstanceAttribute(fieldName);
        target.put(key, stored);
        setModelPathOfInnerBuilder(stored, fieldName + "." + toGPath(key));
    }

    private Object normalizeRelationshipValueIfNecessary(Field schemaField, Object value) {
        return DslHelper.isRelationship(schemaField) ? normalizeRelationshipValue(schemaField, value) : value;
    }

    private <V> V forceCastClosure(Object value, Type elementType) {
        Class<V> effectiveType = (Class<V>) getClassFromType(elementType);
        if (value instanceof Closure)
            return castTo(value, effectiveType);
        if (effectiveType.isInstance(value))
            return (V) value;
        throw new KlumModelException(format("Value is not of type %s", elementType));
    }

    private <K, V> K determineKeyFromMappingClosure(String fieldName, V element, K defaultValue) {
        return DslHelper.getOptionalFieldAnnotation(modelType, fieldName, com.blackbuild.klum.ast.Field.class)
                .map(com.blackbuild.klum.ast.Field::keyMapping)
                .filter(DslHelper::isClosure)
                .map(value -> (K) normalizeMappedBuilderClass(
                        ClosureHelper.invokeClosure((Class<? extends Closure<Object>>) value, element), element))
                .orElse(defaultValue);
    }

    private Object normalizeMappedBuilderClass(Object mappedKey, Object element) {
        if (element instanceof InternalKlumBuilder && mappedKey == element.getClass())
            return ((InternalKlumBuilder<?>) element).getModelType();
        return mappedKey;
    }

    @SafeVarargs
    public final void addElementsFromScriptsToCollection(String fieldName, Class<? extends Script>... scripts) {
        assertMutable();
        Class<?> elementType = getClassFromType(DslHelper.getElementType(getModelField(fieldName)));
        Object builderFactory = InvokerHelper.invokeMethod(DslHelper.getFactoryOf(elementType), "AsBuilder", null);
        Arrays.stream(scripts).forEach(script -> addElementToCollection(fieldName, InvokerHelper.invokeMethod(builderFactory, "From", script)));
    }

    @SafeVarargs
    public final void addElementsFromScriptsToMap(String fieldName, Class<? extends Script>... scripts) {
        assertMutable();
        Class<?> elementType = getClassFromType(DslHelper.getElementType(getModelField(fieldName)));
        Object builderFactory = InvokerHelper.invokeMethod(DslHelper.getFactoryOf(elementType), "AsBuilder", null);
        Arrays.stream(scripts).forEach(script -> addElementToMap(fieldName, null, InvokerHelper.invokeMethod(builderFactory, "From", script)));
    }

    Object invokeBuilderMethod(String methodName, Object... args) {
        return InvokerHelper.invokeMethod(this, methodName, args);
    }

    public void copyFromTemplate() {
        DslHelper.getDslHierarchyOf(modelType).forEach(this::copyFromTemplateLayer);
    }

    private void copyFromTemplateLayer(Class<?> layer) {
        copyFrom(TemplateManager.getInstance().getTemplate(layer));
    }

    public Optional<String> resolveKeyForFieldFromAnnotation(String name, AnnotatedElement field) {
        com.blackbuild.klum.ast.Field annotation = field.getAnnotation(com.blackbuild.klum.ast.Field.class);
        if (annotation == null)
            return Optional.empty();
        Class<?> keyMember = annotation.key();
        if (keyMember == Undefined.class)
            return Optional.empty();
        if (keyMember == com.blackbuild.klum.ast.Field.FieldName.class)
            return Optional.of(name);
        String result = ClosureHelper.invokeClosureWithDelegateAsArgument((Class<? extends Closure<String>>) keyMember, this);
        return Optional.of(result);
    }

    public String getBreadcrumbPath() {
        if (breadcrumbQuantifier > 1)
            return breadcrumbPath + "." + breadcrumbQuantifier;
        return breadcrumbPath;
    }

    public void setBreadcrumbPath(String breadcrumbPath) {
        if (this.breadcrumbPath != null)
            throw new KlumModelException("Breadcrumb path already set to " + this.breadcrumbPath);
        this.breadcrumbPath = Objects.requireNonNull(breadcrumbPath);
    }

    public void increaseBreadcrumbQuantifier() {
        breadcrumbQuantifier++;
    }

    public void setCurrentTemplates(Map<Class<?>, Object> currentTemplates) {
        this.currentTemplates = currentTemplates;
    }

    public Map<Class<?>, Object> getCurrentTemplates() {
        return currentTemplates == null ? Collections.emptyMap() : currentTemplates;
    }

    public void applyLater(Closure<?> closure) {
        scheduleApplyLater(closure);
    }

    public void scheduleApplyLater(Closure<?> closure) {
        KlumPhase phase = PhaseDriver.getCurrentPhase();
        if (phase == null)
            phase = DefaultKlumPhase.APPLY_LATER;
        doScheduleApplyLater(phase.getNumber(), phase.getName(), closure);
    }

    public void applyLater(KlumPhase phase, Closure<?> closure) {
        scheduleApplyLater(phase, closure);
    }

    public void scheduleApplyLater(KlumPhase phase, Closure<?> closure) {
        doScheduleApplyLater(phase.getNumber(), phase.getName(), closure);
    }

    public void applyLater(Integer number, Closure<?> closure) {
        scheduleApplyLater(number, closure);
    }

    public void scheduleApplyLater(Integer number, Closure<?> closure) {
        doScheduleApplyLater(number, defaultPhaseName(number), closure);
    }

    private void doScheduleApplyLater(Integer number, String phaseName, Closure<?> closure) {
        if (number >= DefaultKlumPhase.INSTANTIATE.getNumber()) {
            String phaseDisplay = phaseName == null ? number.toString() : "'" + phaseName + "' (" + number + ")";
            throw new KlumModelException("Cannot schedule applyLater for phase " + phaseDisplay
                    + ": deferred Builder actions must run before materialization at phase 40. "
                    + "Use a phase below 40, or a ModelVisitingPhaseAction for completed-model work.");
        }
        applyLaterClosures.computeIfAbsent(number, ignore -> new ArrayList<>()).add(closure);
        if (!template)
            PhaseDriver.getInstance().registerApplyLaterPhase(number);
    }

    private static String defaultPhaseName(Integer number) {
        for (DefaultKlumPhase phase : DefaultKlumPhase.values())
            if (phase.getNumber() == number)
                return phase.getName();
        return null;
    }

    void copyApplyLaterClosuresFrom(Object recipe) {
        if (recipe instanceof InternalKlumBuilder) {
            InternalKlumBuilder<?> sourceBuilder = (InternalKlumBuilder<?>) recipe;
            if (sourceBuilder.applyLaterClosures.isEmpty())
                return;
            assertValidBuilderCopySource(sourceBuilder);
            sourceBuilder.applyLaterClosures.forEach((phase, closures) ->
                    new ArrayList<>(closures).forEach(closure ->
                            scheduleApplyLater(phase, closure.dehydrate())));
            return;
        }
        if (recipe instanceof KlumModelObject
                && KlumTemplateProxy.companionFor(recipe) instanceof KlumTemplateProxy templateProxy)
            templateProxy.replayInto(this);
    }

    static Map<Integer, List<Closure<?>>> dehydrateApplyLaterClosures(Map<Integer, List<Closure<?>>> source) {
        Map<Integer, List<Closure<?>>> copy = new TreeMap<>();
        source.forEach((phase, closures) -> copy.put(phase, closures.stream()
                .map(InternalKlumBuilder::dehydrateRecipeClosure)
                .toList()));
        return copy;
    }

    private static Closure<?> dehydrateRecipeClosure(Closure<?> closure) {
        Closure<?> dehydrated = closure.dehydrate();
        try {
            return copySerializableRecipeClosure(dehydrated);
        } catch (BuilderCaptureException exception) {
            throw new KlumModelException("Template applyLater closures must not capture a Builder; "
                    + "use the closure delegate so the recipe can run against each fresh Builder");
        } catch (IOException | ClassNotFoundException exception) {
            throw new KlumModelException("Template applyLater closures and their captured values must be serializable", exception);
        }
    }

    private static Closure<?> copySerializableRecipeClosure(Closure<?> closure)
            throws IOException, ClassNotFoundException {
        ByteArrayOutputStream serialized = new ByteArrayOutputStream();
        try (ObjectOutputStream output = new BuilderRejectingObjectOutputStream(serialized)) {
            output.writeObject(closure);
        }

        ClassLoader closureLoader = closure.getClass().getClassLoader();
        try (ObjectInputStream input = new RecipeObjectInputStream(
                new ByteArrayInputStream(serialized.toByteArray()), closureLoader)) {
            Closure<?> detached = (Closure<?>) input.readObject();
            if (retainsBuilder(detached, Collections.newSetFromMap(new IdentityHashMap<>())))
                throw new BuilderCaptureException();
            return detached;
        }
    }

    private static boolean retainsBuilder(Object value, Set<Object> visited) {
        if (value == null)
            return false;
        if (value instanceof InternalKlumBuilder)
            return true;
        if (isBuilderCaptureLeaf(value) || !visited.add(value))
            return false;
        if (value instanceof Reference<?> reference)
            return retainsBuilder(reference.get(), visited);
        if (value instanceof Map<?, ?> map)
            return map.entrySet().stream()
                    .anyMatch(entry -> retainsBuilder(entry.getKey(), visited) || retainsBuilder(entry.getValue(), visited));
        if (value instanceof Iterable<?> iterable)
            return iterableRetainsBuilder(iterable, visited);
        if (value.getClass().isArray())
            return arrayRetainsBuilder(value, visited);
        return fieldsRetainBuilder(value, visited);
    }

    private static boolean iterableRetainsBuilder(Iterable<?> values, Set<Object> visited) {
        for (Object member : values) {
            if (retainsBuilder(member, visited))
                return true;
        }
        return false;
    }

    private static boolean arrayRetainsBuilder(Object array, Set<Object> visited) {
        for (int index = 0; index < Array.getLength(array); index++) {
            if (retainsBuilder(Array.get(array, index), visited))
                return true;
        }
        return false;
    }

    private static boolean fieldsRetainBuilder(Object value, Set<Object> visited) {
        for (Class<?> layer = value.getClass(); layer != null && layer != Object.class; layer = layer.getSuperclass()) {
            for (Field field : layer.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || !field.trySetAccessible())
                    continue;
                try {
                    if (retainsBuilder(field.get(value), visited))
                        return true;
                } catch (IllegalAccessException exception) {
                    throw new KlumModelException("Could not verify a detached template closure", exception);
                }
            }
        }
        return false;
    }

    private static boolean isBuilderCaptureLeaf(Object value) {
        return value instanceof CharSequence
                || value instanceof Number
                || value instanceof Boolean
                || value instanceof Character
                || value instanceof Class;
    }

    private static final class BuilderRejectingObjectOutputStream extends ObjectOutputStream {
        private BuilderRejectingObjectOutputStream(ByteArrayOutputStream output) throws IOException {
            super(output);
            enableReplaceObject(true);
        }

        @Override
        protected Object replaceObject(Object object) throws IOException {
            if (object instanceof InternalKlumBuilder)
                throw new BuilderCaptureException();
            return object;
        }
    }

    private static final class RecipeObjectInputStream extends ObjectInputStream {
        private final ClassLoader classLoader;

        private RecipeObjectInputStream(ByteArrayInputStream input, ClassLoader classLoader) throws IOException {
            super(input);
            this.classLoader = classLoader;
        }

        @Override
        protected Class<?> resolveClass(ObjectStreamClass descriptor) throws IOException, ClassNotFoundException {
            try {
                return Class.forName(descriptor.getName(), false, classLoader);
            } catch (ClassNotFoundException ignored) {
                return super.resolveClass(descriptor);
            }
        }
    }

    private static final class BuilderCaptureException extends IOException {
    }

    public void executeApplyLaterClosures(int phase) {
        List<Closure<?>> closures = applyLaterClosures.get(phase);
        if (closures == null)
            return;
        int pendingAtPhaseStart = closures.size();
        for (int index = 0; index < pendingAtPhaseStart; index++) {
            Iterator<Closure<?>> iterator = closures.iterator();
            Closure<?> closure = iterator.next();
            iterator.remove();
            applyOnly(null, closure);
        }
        if (closures.isEmpty())
            applyLaterClosures.remove(phase);
    }

    public void cleanup() {
        currentTemplates = Collections.emptyMap();
    }

    boolean hasMetaData(String key) {
        return metadata.containsKey(key);
    }

    /**
     * Returns construction metadata that will be transferred to the completed model companion.
     * The complete metadata value graph is checked for Java serialization when stored. Callers
     * must not subsequently mutate an accepted value so it contains non-serializable state.
     *
     * @param key metadata key
     * @param type expected value type
     * @return the stored value, or {@code null} if no value is stored
     * @throws KlumException if the stored value is not of the requested type
     */
    <T> T getMetaData(String key, Class<T> type) {
        Object value = metadata.get(key);
        if (value == null)
            return null;
        if (!type.isInstance(value))
            throw new KlumException(format("Metadata value for key '%s' is not of type %s", key, type.getName()));
        return type.cast(value);
    }

    /**
     * Stores construction metadata for transfer to the completed model companion.
     *
     * @param key metadata key
     * @param value a value whose complete object graph is serializable, or {@code null}
     * @throws KlumException if {@code value} or anything reachable from it is not serializable
     */
    void setMetaData(String key, Object value) {
        metadata.put(key, KlumModelProxy.requireSerializableMetadataValue(key, value));
    }

    public void setModelPath(String path) {
        if (modelPath != null)
            return;
        modelPath = path;
        propagateModelPathToComposition();
    }

    public String getModelPath() {
        return modelPath;
    }

    private void setModelPathOfInnerBuilder(Object value, String pathSegment) {
        if (modelPath != null && value instanceof InternalKlumBuilder)
            ((InternalKlumBuilder<?>) value).setModelPath(modelPath + "." + pathSegment);
    }

    private void propagateModelPathToComposition() {
        for (Class<?> layer : DslHelper.getDslHierarchyOf(modelType)) {
            for (Field field : layer.getDeclaredFields()) {
                if (!DslHelper.isRelationship(field) || DslHelper.isOwner(field) || DslHelper.isLink(field))
                    continue;
                propagateModelPath(field, getInstanceAttribute(field.getName()), modelPath + "." + field.getName());
            }
        }
    }

    void refreshModelPaths() {
        if (modelPath != null)
            propagateModelPathToComposition();
    }

    private void propagateModelPath(Field field, Object value, String path) {
        if (value instanceof InternalKlumBuilder && (!DslHelper.isOptionalLink(field) || isCompositionClaimedBy(this, field.getName(), value))) {
            ((InternalKlumBuilder<?>) value).setModelPath(path);
        } else if (value instanceof Collection) {
            int index = 0;
            for (Object member : (Collection<?>) value)
                propagateModelPath(field, member, path + "[" + index++ + "]");
        } else if (value instanceof Map) {
            ((Map<?, ?>) value).forEach((key, member) -> propagateModelPath(field, member, path + "." + toGPath(key)));
        }
    }

    private static String toGPath(Object value) {
        String text = String.valueOf(value);
        return Utilities.isJavaIdentifier(text) ? text : InvokerHelper.inspect(text);
    }
}
