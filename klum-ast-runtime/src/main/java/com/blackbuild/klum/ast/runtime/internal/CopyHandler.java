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
import com.blackbuild.klum.ast.runtime.KlumModelException;

import com.blackbuild.klum.ast.FieldType;
import com.blackbuild.klum.ast.Key;
import com.blackbuild.klum.ast.Owner;
import com.blackbuild.klum.ast.PostApply;
import com.blackbuild.klum.ast.PostCreate;
import com.blackbuild.klum.ast.Role;
import com.blackbuild.klum.ast.runtime.KlumBuilder;
import com.blackbuild.klum.ast.copy.Overwrite;
import com.blackbuild.klum.ast.copy.OverwriteStrategy;
import org.codehaus.groovy.runtime.InvokerHelper;
import org.codehaus.groovy.runtime.StringGroovyMethods;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;

import static com.blackbuild.klum.ast.runtime.internal.DslHelper.isDslType;
import static groovyjarjarasm.asm.Opcodes.*;

/**
 * Handles the copying of properties from one object to another.
 * Will support different override strategies.
 */
public class CopyHandler {

    // Match factory-produced classes exactly: a general Map/Set wrapper can hide identity or comparator semantics.
    private static final List<Class<?>> STANDARD_VALUE_LISTS = List.of(
            List.of().getClass(), List.of(0).getClass(), List.of(0, 1, 2).getClass(),
            Collections.emptyList().getClass(), Collections.singletonList(0).getClass());
    private static final List<Class<?>> STANDARD_VALUE_MAPS = List.of(
            Map.of().getClass(), Map.of(0, 0).getClass(), Map.of(0, 0, 1, 1).getClass(),
            Collections.emptyMap().getClass(), Collections.singletonMap(0, 0).getClass());
    private static final List<Class<?>> STANDARD_VALUE_SETS = List.of(
            Set.of().getClass(), Set.of(0).getClass(), Set.of(0, 1, 2).getClass(),
            Collections.emptySet().getClass(), Collections.singleton(0).getClass());

    private final InternalKlumBuilder<?> target;
    private final Object donor;
    private final Map<Object, InternalKlumBuilder<?>> rehydratedRecipes;
    private final String donorBreadcrumbRoot;
    private final InputPath inputPath;

    /**
     * Copies properties from the donor to the target object. Copying is done according to the annotations on the target object's class and
     * can be customized by using the {@link Overwrite} annotation, as well as its inner class annotations.
     * @param target the object to copy to
     * @param donor the object to copy from
     */
    public static void copyToFrom(Object target, Object donor) {
        new CopyHandler(target, donor).doCopy();
    }

    public CopyHandler(Object target, Object donor) {
        this(target, donor, new IdentityHashMap<>(), null, donor instanceof Map ? new InputPath(null, null) : null);
    }

    private CopyHandler(Object target, Object donor, Map<Object, InternalKlumBuilder<?>> rehydratedRecipes,
                        String donorBreadcrumbRoot, InputPath inputPath) {
        if (!(target instanceof InternalKlumBuilder))
            throw new KlumModelException("Copy targets must be Builders; completed models are immutable");
        if (donor == null)
            throw new KlumModelException("Copy donor must not be null");
        this.target = (InternalKlumBuilder<?>) target;
        this.donor = donor;
        this.inputPath = inputPath;
        this.rehydratedRecipes = rehydratedRecipes;
        this.donorBreadcrumbRoot = donorBreadcrumbRoot != null
                ? donorBreadcrumbRoot
                : breadcrumbPathOf(donor);
    }

    public void doCopy() {
        rehydratedRecipes.putIfAbsent(donor, target);
        if (donor instanceof Map)
            doCopyFromMap();
        else
            doCopyFromObject();
        target.refreshModelPaths();
    }

    private void doCopyFromMap() {
        for (String key : ((Map<String, Object>) donor).keySet()) {
            doCopyNamedElement(key);
        }
    }

    private void doCopyFromObject() {
        Class<?> donorType = donor instanceof InternalKlumBuilder
                ? ((InternalKlumBuilder<?>) donor).getModelType()
                : donor.getClass();
        DslHelper.getDslHierarchyOf(donorType).forEach(this::copyFromLayer);
    }

    private void copyFromLayer(Class<?> layer) {
        for (Field field : layer.getDeclaredFields()) {
            if ((field.getModifiers() & (ACC_SYNTHETIC | ACC_TRANSIENT | ACC_STATIC)) != 0) continue;
            String name = field.getName();

            doCopyNamedElement(name);
        }
    }

    private void doCopyNamedElement(String name) {
        if (name.startsWith("$")) return;
        if (name.startsWith("@")) return;

        Optional<Field> modelField = DslHelper.getField(target.getModelType(), name);
        Optional<Field> builderField = DslHelper.getField(target.getClass(), name)
                .filter(field -> modelField.isPresent() || DslHelper.getKlumFieldType(field) == FieldType.BUILDER);

        if (builderField.isPresent()) {
            // Keep Model relationship types and overwrite metadata; Builder-only inputs retain their own declaration.
            Field targetField = modelField.orElseGet(builderField::get);
            if (isNotIgnored(targetField))
                copyFromField(targetField);
        } else if (modelField.isEmpty() && InvokerHelper.getMetaClass(target.getModelType()).getMetaProperty(name) == null)
            handleMissingFieldInTarget(name);
    }

    private void handleMissingFieldInTarget(String name) {
        if (getMissingStrategy() == OverwriteStrategy.Missing.FAIL) {
            throw new KlumModelException(inputPath == null
                    ? "Field " + name + " is missing in target object " + target
                    : "Field " + name + " is missing" + inputContext(memberPath(name)));
        }
    }

    // Diagnostic input locations are relative to this Map copy, independent of retained construction paths.
    private InputPath memberPath(Object token) {
        return appendInputPath(inputPath, token);
    }

    private static InputPath appendInputPath(InputPath parent, Object token) {
        if (parent == null)
            return null;
        return new InputPath(parent, token);
    }

    private record InputPath(InputPath parent, Object token) {
        private String render() {
            if (parent == null)
                return "";
            return parent.render() + "/" + renderToken().replace("~", "~0").replace("/", "~1");
        }

        private String renderToken() {
            try {
                String rendered = String.valueOf(token);
                if (rendered != null)
                    return rendered;
            } catch (RuntimeException ignored) {
                // A diagnostic must not replace the copy failure if a caller's key cannot be rendered.
            }
            return "<" + (token == null ? "null" : token.getClass().getName()) + ">";
        }
    }

    private String inputContext(InputPath location) {
        if (location == null)
            return "";
        Object key = target.getNullableKey();
        return " in target Schema " + target.getModelType().getName()
                + (key == null ? "" : " with key '" + key + "'") + " (input member " + location.render() + ")";
    }

    @SuppressWarnings("java:S1126")
    private boolean isIgnored(Field field) {
        if (field.isAnnotationPresent(Key.class)) return true;
        if (field.isAnnotationPresent(Owner.class)) return true;
        if (field.isAnnotationPresent(Role.class)) return true;
        FieldType klumFieldType = DslHelper.getKlumFieldType(field);
        if (klumFieldType == FieldType.TRANSIENT || klumFieldType == FieldType.IGNORED) return true;
        return false;
    }

    private boolean isNotIgnored(Field field) {
        return !isIgnored(field);
    }

    private static Type getCopyType(Type type) {
        // Generated public Builder projections retain their represented Model as the last type argument.
        if (type instanceof ParameterizedType projectedType
                && KlumBuilder.class.isAssignableFrom((Class<?>) projectedType.getRawType()))
            return DslHelper.getElementType(type);
        return type;
    }

    private static Class<?> getCopyFieldType(Field field) {
        if (DslHelper.getKlumFieldType(field) == FieldType.BUILDER && field.getGenericType() instanceof ParameterizedType)
            return DslHelper.getClassFromType(getCopyType(field.getGenericType()));
        return field.getType();
    }

    private static Type getCopyElementType(Field field) {
        Type elementType = DslHelper.getElementType(field);
        return DslHelper.getKlumFieldType(field) == FieldType.BUILDER ? getCopyType(elementType) : elementType;
    }

    private void copyFromField(Field field) {
        Class<?> fieldType = field.getType();
        if (Collection.class.isAssignableFrom(fieldType))
            copyFromCollectionField(field);
        else if (Map.class.isAssignableFrom(fieldType))
            copyFromMapField(field);
        else
            copyFromSingleField(field);
    }

    private void copyFromSingleField(Field field) {
        String fieldName = field.getName();
        Class<?> fieldType = getCopyFieldType(field);
        Object currentValue = target.getInstanceAttribute(fieldName);
        Object templateValue = getTemplateValue(fieldName, fieldType);

        OverwriteStrategy.Single strategy = getSingleStrategy(field);

        switch (strategy) {
            case REPLACE:
                if (templateValue != null)
                    replaceValue(field, templateValue);
                break;
            case ALWAYS_REPLACE:
                replaceValue(field, templateValue);
                copyFieldMetadata(field);
                break;
            case SET_IF_NULL:
                if (currentValue == null)
                    replaceValue(field, templateValue);
                break;
            case MERGE:
                if (templateValue != null) {
                    if (currentValue == null || !isDslType(fieldType)
                            || isCompletedLinkMerge(field, currentValue, templateValue))
                        replaceValue(field, templateValue);
                    else
                        copyNested(currentValue, templateValue, memberPath(fieldName));
                }
                break;
            case INHERIT:
            default:
                throwInvalidStrategy(strategy);
        }
    }

    private static boolean isCompletedLinkMerge(Field field, Object currentValue, Object donorValue) {
        return DslHelper.isLink(field)
                && currentValue instanceof InternalKlumBuilder
                && ((InternalKlumBuilder<?>) currentValue).isSealed()
                && DslHelper.isDslObject(donorValue)
                && !TemplateManager.isTemplate(donorValue);
    }

    private <T> T getTemplateValue(String fieldName, Class<T> type) {
        Object result;
        if (donor instanceof Map)
            result = ((Map<String, Object>) donor).get(fieldName);
        else if (donor instanceof InternalKlumBuilder)
            result = ((InternalKlumBuilder<?>) donor).getInstanceAttribute(fieldName);
        else
            result = DslHelper.getAttributeValue(fieldName, donor);
        if (result != null && !(result instanceof Map) && !isInstance(type, result)) {
            if (result instanceof String)
                return coerceString((String) result, type, memberPath(fieldName));

            throw new KlumModelException("Field " + fieldName + " is not of expected type " + type + inputContext(memberPath(fieldName)));
        }
        return (T) result;
    }

    @SuppressWarnings("java:S3776")
    private static <T> boolean isInstance(Class<T> type, Object result) {
        if (type.isInstance(result)) return true;
        if (result instanceof InternalKlumBuilder)
            return type.isAssignableFrom(((InternalKlumBuilder<?>) result).getModelType());

        if (type.isPrimitive()) {
            if (type == int.class) return result instanceof Integer;
            if (type == long.class) return result instanceof Long;
            if (type == float.class) return result instanceof Float;
            if (type == double.class) return result instanceof Double;
            if (type == boolean.class) return result instanceof Boolean;
            if (type == byte.class) return result instanceof Byte;
            if (type == char.class) return result instanceof Character;
            if (type == short.class) return result instanceof Short;
        }

        return false;
    }

    private <T> T coerceString(String result, Class<T> type, InputPath location) {
        try {
            return StringGroovyMethods.asType(result, type);
        } catch (Exception e) {
            // ignore
        }

        List<Executable> converterMethods = ConverterHelper.getAllMatchingConverterMethods(type, String.class);
        if (converterMethods.isEmpty())
            throw new KlumModelException("Field is not of expected type " + type + inputContext(location));

        Executable converterMethod = converterMethods.get(0);
        if (converterMethod instanceof Method)
            return (T) InvokerHelper.invokeMethod(type, converterMethod.getName(), new Object[]{ result });
        if (converterMethod instanceof Constructor)
            return (T) InvokerHelper.invokeConstructorOf(type, new Object[]{ result });

        throw new KlumModelException("String cannot be coerced to " + type + inputContext(location));
    }

    private void replaceValue(Field field, Object templateValue) {
        target.setInstanceAttribute(field.getName(), copyValueForField(field, templateValue));
    }

    private void copyFieldMetadata(Field field) {
        Class<?> schema = target.getModelType();
        if (field.getDeclaringClass() != schema || donor.getClass() != schema || target.isTemplate()) return;

        FieldMetadataDeclaration declaration = FieldMetadataDeclaration.find(field);
        if (declaration != null && KlumTemplateProxy.companionFor(donor) instanceof KlumModelProxy model) {
            // Both sides use this declaration's default, so a missing donor override clears the recipient's.
            FieldMetadataDeclaration.Key key = declaration.key();
            target.setFieldMetadataOverride(key, model.fieldMetadataOverride(key));
        }
    }

    private Object copyValueForField(Field field, Object templateValue) {
        if (templateValue == null)
            return null;
        Class<?> fieldType = getCopyFieldType(field);
        if (DslHelper.isRelationship(field) || isDslType(fieldType))
            return copyFieldValue(field, fieldType, templateValue, null, memberPath(field.getName()));
        return copyValue(templateValue);
    }

    @SuppressWarnings("unchecked")
    private static @Nullable <T> T copyValue(Object templateValue) {
        if (templateValue == null)
            return null;
        if (isDslType(templateValue.getClass()))
            throw new KlumModelException("DSL Object recipes require a target field type");
        if (templateValue instanceof Collection)
            return (T) createCopyOfCollection((Collection<Object>) templateValue);
        if (templateValue instanceof Map)
            return (T) createCopyOfMap((Map<String, Object>) templateValue);
        return (T) templateValue;
    }

    private static Optional<Overwrite> getOverwriteAnnotation(Field field, Predicate<Overwrite> filter) {
        Overwrite annotation = AnnotationHelper.getNestedAnnotation(field, Overwrite.class);
        if (annotation != null && filter.test(annotation))
            return Optional.of(annotation);
        Class<?> declaringType = field.getDeclaringClass();
        if (DslHelper.getKlumFieldType(field) == FieldType.BUILDER)
            declaringType = GeneratedBuilderSupport.modelTypeFor(declaringType);
        return AnnotationHelper.getMostSpecificAnnotation(declaringType, Overwrite.class, filter);
    }

    private OverwriteStrategy.Single getSingleStrategy(Field field) {
        Overwrite.Single annotation = AnnotationHelper.getNestedAnnotation(field, Overwrite.Single.class);
        if (annotation != null && annotation.value() != OverwriteStrategy.Single.INHERIT)
            return annotation.value();
        return getOverwriteAnnotation(field, o -> o.singles().value() != OverwriteStrategy.Single.INHERIT)
                .map(Overwrite::singles)
                .map(Overwrite.Single::value)
                .orElse(OverwriteStrategy.Single.MERGE);
    }

    private void copyFromMapField(Field field) {
        String fieldName = field.getName();
        Map<Object,Object> currentValues = target.getInstanceAttribute(fieldName);
        Map<Object,Object> templateValues = (Map<Object, Object>) getTemplateValue(fieldName, field.getType());

        if (templateValues == null)
            return;

        OverwriteStrategy.Map strategy = getMapStrategy(field);

        switch (strategy) {
            case FULL_REPLACE:
                if (!templateValues.isEmpty()) {
                    currentValues.clear();
                    addMapValues(field, currentValues, templateValues);
                }
                break;
            case SET_IF_EMPTY:
                if (currentValues.isEmpty())
                    addMapValues(field, currentValues, templateValues);
                break;
            case ALWAYS_REPLACE:
                currentValues.clear();
                addMapValues(field, currentValues, templateValues);
                copyFieldMetadata(field);
                break;
            case MERGE_KEYS:
                addMapValues(field, currentValues, templateValues);
                break;
            case MERGE_VALUES:
                if (isDslType(getCopyElementType(field)) && !DslHelper.isLink(field))
                    mergeMapValues(field, currentValues, templateValues);
                else
                    addMapValues(field, currentValues, templateValues);
                break;
            case ADD_MISSING:
                addMissingMapValues(field, currentValues, templateValues);
                break;
            case INHERIT:
            default:
                throwInvalidStrategy(strategy);
        }
    }

    private static void throwInvalidStrategy(Object strategy) {
        throw new AssertionError(String.format("Unexpected strategy %s encountered", strategy));
    }

    private void addMissingMapValues(Field field, Map<Object, Object> currentValues, Map<Object, Object> templateValues) {
        if (templateValues == null || templateValues.isEmpty()) return;
        Class<?> valueType = DslHelper.getClassFromType(getCopyElementType(field));
        for (Map.Entry<Object,Object> entry : templateValues.entrySet()) {
            Object key = entry.getKey();
            Object value = entry.getValue();
            InputPath location = appendInputPath(memberPath(field.getName()), key);
            assertCorrectType(field, value, valueType, location);
            currentValues.computeIfAbsent(key, k -> copyFieldValue(field, valueType, value, key, location));
        }
    }

    private void mergeMapValues(Field field, Map<Object, Object> currentValues, Map<Object, Object> templateValues) {
        if (templateValues == null || templateValues.isEmpty()) return;
        Class<?> valueType = DslHelper.getClassFromType(getCopyElementType(field));
        for (Map.Entry<Object,Object> entry : templateValues.entrySet()) {
            Object key = entry.getKey();
            Object value = entry.getValue();
            InputPath location = appendInputPath(memberPath(field.getName()), key);
            assertCorrectType(field, value, valueType, location);
            Object currentValue = currentValues.get(key);
            if (currentValue == null)
                currentValues.put(key, copyFieldValue(field, valueType, value, key, location));
            else
                copyNested(currentValue, value, location);
        }
    }

    private void addMapValues(Field field, Map<Object,Object> currentValues, Map<Object,Object> templateValues) {
        Class<?> valueType = DslHelper.getClassFromType(getCopyElementType(field));
        for (Map.Entry<Object,Object> entry : templateValues.entrySet()) {
            Object key = entry.getKey();
            Object value = entry.getValue();
            InputPath location = appendInputPath(memberPath(field.getName()), key);
            assertCorrectType(field, value, valueType, location);
            currentValues.put(key, copyFieldValue(field, valueType, value, key, location));
        }
    }

    private static <T> Collection<T> createCopyOfCollection(Collection<T> templateValue) {
        Collection<T> result = createNewEmptyCollectionOrMapFrom(templateValue);
        for (T t : templateValue)
            result.add(copyValue(t));
        return result;
    }

    private static <T> Map<String, T> createCopyOfMap(Map<String, T> templateValue) {
        Map<String, T> result = createNewEmptyCollectionOrMapFrom(templateValue);
        for (Map.Entry<String, T> entry : templateValue.entrySet())
            result.put(entry.getKey(), copyValue(entry.getValue()));
        return result;
    }

    @SuppressWarnings("unchecked")
    private static <T> T createNewEmptyCollectionOrMapFrom(T source) {
        Class<?> sourceType = source.getClass();
        if (STANDARD_VALUE_LISTS.contains(sourceType))
            return (T) new ArrayList<>();
        if (STANDARD_VALUE_MAPS.contains(sourceType))
            return (T) new LinkedHashMap<>();
        if (STANDARD_VALUE_SETS.contains(sourceType))
            return (T) new LinkedHashSet<>();
        if (sourceType == TreeMap.class)
            return (T) new TreeMap<>(((SortedMap<?, ?>) source).comparator());
        if (sourceType == TreeSet.class)
            return (T) new TreeSet<>(((SortedSet<?>) source).comparator());
        try {
            return (T) InvokerHelper.invokeConstructorOf(sourceType, null);
        } catch (RuntimeException failure) {
            throw new KlumModelException("Cannot copy container " + sourceType.getName()
                    + ": use a supported standard JDK value container or a container with a usable no-argument constructor",
                    failure);
        }
    }

    private OverwriteStrategy.Map getMapStrategy(Field field) {
        Overwrite.Map annotation = AnnotationHelper.getNestedAnnotation(field, Overwrite.Map.class);
        if (annotation != null && annotation.value() != OverwriteStrategy.Map.INHERIT)
            return annotation.value();
        return getOverwriteAnnotation(field, o -> o.maps().value() != OverwriteStrategy.Map.INHERIT)
                .map(Overwrite::maps)
                .map(Overwrite.Map::value)
                .orElse(OverwriteStrategy.Map.FULL_REPLACE);
    }

    private void copyFromCollectionField(Field field) {
        String fieldName = field.getName();
        Collection<Object> currentValue = target.getInstanceAttribute(fieldName);
        Collection<Object> templateValue = (Collection<Object>) getTemplateValue(fieldName, field.getType());

        if (templateValue == null) return;

        OverwriteStrategy.Collection strategy = getCollectionStrategy(field);

        switch (strategy) {
            case ADD:
                addCollectionValues(field, currentValue, templateValue);
                break;
            case REPLACE:
                if (!templateValue.isEmpty()) {
                    currentValue.clear();
                    addCollectionValues(field, currentValue, templateValue);
                }
                break;
            case SET_IF_EMPTY:
                if (currentValue.isEmpty())
                    addCollectionValues(field, currentValue, templateValue);
                break;
            case ALWAYS_REPLACE:
                currentValue.clear();
                addCollectionValues(field, currentValue, templateValue);
                copyFieldMetadata(field);
                break;
            case INHERIT:
            default:
                throwInvalidStrategy(strategy);
        }
    }

    private void addCollectionValues(Field field, Collection<Object> currentValue, Collection<Object> templateValue) {
        Class<?> elementType = DslHelper.getClassFromType(getCopyElementType(field));
        int index = 0;
        for (Object value : templateValue) {
            InputPath location = appendInputPath(memberPath(field.getName()), index++);
            assertCorrectType(field, value, elementType, location);
            currentValue.add(copyFieldValue(field, elementType, value, null, location));
        }
    }

    private Object copyFieldValue(Field field, Class<?> declaredType, Object value, Object keyHint, InputPath location) {
        if (value == null)
            return null;
        if (DslHelper.isLink(field)
                && DslHelper.isDslObject(value)
                && !TemplateManager.isTemplate(value))
            return value;
        if (DslHelper.isDslType(declaredType))
            return rehydrateDslRecipe(declaredType, value, keyHint, location);
        return copyValue(value);
    }

    private Object rehydrateDslRecipe(Class<?> declaredType, Object recipe, Object keyHint, InputPath location) {
        InternalKlumBuilder<?> existing = rehydratedRecipes.get(recipe);
        if (existing != null)
            return existing;

        InternalKlumBuilder<?> builder = FactoryHelper.createRecipeBuilder(
                declaredType,
                recipe,
                keyHint,
                target.isTemplate(),
                breadcrumbExtensionFor(recipe)
        );
        rehydratedRecipes.put(recipe, builder);
        builder.copyFromTemplate();
        new CopyHandler(
                builder,
                recipe,
                rehydratedRecipes,
                donorBreadcrumbRoot,
                location
        ).doCopy();
        builder.copyApplyLaterClosuresFrom(recipe);
        if (!target.isTemplate()) {
            LifecycleHelper.executeLifecycleMethods(builder, PostCreate.class);
            LifecycleHelper.executeLifecycleMethods(builder, PostApply.class);
        }
        return builder;
    }

    private void copyNested(Object nestedTarget, Object nestedDonor, InputPath location) {
        new CopyHandler(
                nestedTarget,
                nestedDonor,
                rehydratedRecipes,
                donorBreadcrumbRoot,
                location
        ).doCopy();
        ((InternalKlumBuilder<?>) nestedTarget).copyApplyLaterClosuresFrom(nestedDonor);
    }

    private String breadcrumbExtensionFor(Object recipe) {
        String recipePath = breadcrumbPathOf(recipe);
        if (recipePath == null || donorBreadcrumbRoot == null || !recipePath.startsWith(donorBreadcrumbRoot))
            return null;
        String relativePath = recipePath.substring(donorBreadcrumbRoot.length());
        if (relativePath.startsWith("/"))
            relativePath = relativePath.substring(1);
        return relativePath.isEmpty() ? null : "{" + relativePath + "}";
    }

    private static String breadcrumbPathOf(Object value) {
        if (value instanceof InternalKlumBuilder)
            return ((InternalKlumBuilder<?>) value).getBreadcrumbPath();
        if (value != null && DslHelper.isDslObject(value))
            return KlumTemplateProxy.companionFor(value).getBreadcrumbPath();
        return null;
    }

    private void assertCorrectType(Field field, Object value, Class<?> elementType, InputPath location) {
        if (value == null || value instanceof Map || isInstance(elementType, value))
            return;
        Object description = location != null && value instanceof InternalKlumBuilder
                ? ((InternalKlumBuilder<?>) value).getModelType().getName() : value;
        throw new KlumModelException("Element " + description + " in " + field + " is not of expected type "
                + elementType + inputContext(location));
    }

    private OverwriteStrategy.Collection getCollectionStrategy(Field field) {
        Overwrite.Collection annotation = AnnotationHelper.getNestedAnnotation(field, Overwrite.Collection.class);
        if (annotation != null && annotation.value() != OverwriteStrategy.Collection.INHERIT)
            return annotation.value();
        return getOverwriteAnnotation(field, o -> o.collections().value() != OverwriteStrategy.Collection.INHERIT)
                .map(Overwrite::collections)
                .map(Overwrite.Collection::value)
                .orElse(OverwriteStrategy.Collection.REPLACE);
    }

    private OverwriteStrategy.Missing getMissingStrategy() {
        Overwrite.Missing annotation = AnnotationHelper.getNestedAnnotation(target.getModelType(), Overwrite.Missing.class);
        if (annotation != null && annotation.value() != OverwriteStrategy.Missing.INHERIT)
            return annotation.value();
        return AnnotationHelper.getMostSpecificAnnotation(target.getModelType(), Overwrite.class, o -> o.missing().value() != OverwriteStrategy.Missing.INHERIT)
                .map(Overwrite::missing)
                .map(Overwrite.Missing::value)
                .orElse(OverwriteStrategy.Missing.FAIL);
    }


}
