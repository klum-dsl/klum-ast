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
package com.blackbuild.klum.ast.runtime.generated;

import com.blackbuild.klum.ast.AssignmentStrategy;
import com.blackbuild.klum.ast.runtime.internal.InternalKlumBuilder;
import com.blackbuild.klum.ast.runtime.KlumPhase;
import com.blackbuild.klum.ast.runtime.KlumFactory.BuilderFactoryProvider;
import groovy.lang.Closure;
import org.codehaus.groovy.runtime.wrappers.PojoWrapper;

import java.util.Map;

/**
 * Generated-code linkage base for Builder implementations emitted by the DSL transformation.
 *
 * <p>This type is not a handwritten client API, mutable Builder extension point, or Builder-phase
 * SPI. Generated Builders retain their model-package {@code Foo_DSL.Builder} contracts; this base
 * only keeps their bytecode independent of the runtime's internal package.</p>
 *
 * @param <M> the completed model type
 */
@SuppressWarnings({"java:S100", "java:S1185"}) // generated-code ABI hooks and owner bridges
public abstract class GeneratedKlumBuilder<M> extends InternalKlumBuilder<M> {

    protected GeneratedKlumBuilder(Class<M> modelType) {
        super(modelType);
    }

    /**
     * The reserved {@code $klum$} name keeps Schema helpers such as {@code assertMutable()} independent and legal.
     * This override is final so generated factory/converter preflights through Builder receivers always reach
     * the framework's sealed-state enforcement.
     */
    @Override
    public final void $klum$assertMutable() {
        super.$klum$assertMutable();
    }

    /** Generated linkage for an explicit, enum-typed field metadata operation. */
    @Override
    protected final void $klum$writeFieldMetadata(Class<?> schema, String field, Enum<?> value) {
        super.$klum$writeFieldMetadata(schema, field, value);
    }

    @Override
    protected final void $klum$withAssignmentPolicy(AssignmentStrategy strategy, Closure<?> closure) {
        super.$klum$withAssignmentPolicy(strategy, closure);
    }

    @Override
    protected final AssignmentStrategy $klum$assignmentPolicyOr(AssignmentStrategy fallback) {
        return super.$klum$assignmentPolicyOr(fallback);
    }

    @Override
    protected final void $klum$assertAssignmentMutable() {
        super.$klum$assertAssignmentMutable();
    }

    @Override
    protected void $assignRelationships() {
        super.$assignRelationships();
    }

    protected final void $copyFromRecipe(Object template) {
        super.copyFromRecipe(template);
    }

    /** Returns the completed Model behind a sealed Builder, or {@code null} before Materialization. */
    protected final M $klum$completedModelOrNull() {
        return super.getCompletedModel();
    }

    /** Direct property assignment retains ordinary normalization and mutation guards. */
    @Override
    protected final void $setInstanceAttribute(String name, Object value) {
        super.$setInstanceAttribute(name, value);
    }

    protected final <T> T $setSingleField(String fieldOrMethodName, T value) {
        return super.setSingleField(fieldOrMethodName, value);
    }

    /** Direct generated linkage for ordinary scalar converters with their original arguments. */
    protected final <T> T $setSingleFieldViaConverter(String fieldOrMethodName, Class<?> converterType,
                                                     String converterMethod, Object... args) {
        return super.setSingleFieldViaConverter(fieldOrMethodName, converterType, converterMethod, args);
    }

    /** Direct generated linkage for ordinary collection converters with their original arguments. */
    protected final <T> T $addElementToCollectionViaConverter(String fieldOrMethodName, Class<?> converterType,
                                                            String converterMethod, Object... args) {
        return super.addElementToCollectionViaConverter(fieldOrMethodName, converterType, converterMethod, args);
    }

    /** Direct generated linkage retaining the literal Map key separately from converter arguments. */
    protected final <T> T $addElementToMapViaConverter(String fieldOrMethodName, Class<?> converterType,
                                                     String converterMethod, String key, Object... args) {
        return super.addElementToMapViaConverter(fieldOrMethodName, converterType, converterMethod, key, args);
    }

    /** Direct generated-code linkage for an exact scalar String converter, including named-module Schemas. */
    protected final <T> T $setSingleFieldViaStringConverter(String fieldOrMethodName, Class<?> converterType,
                                                           String converterMethod, String value) {
        return super.setSingleFieldViaConverter(fieldOrMethodName, converterType, converterMethod, value);
    }

    /** Direct generated linkage to ordinary element conversion and population, including named modules. */
    protected final <T> T $addElementToCollectionViaStringConverter(String fieldOrMethodName, Class<?> converterType,
                                                                  String converterMethod, String value) {
        return super.addElementToCollectionViaConverter(fieldOrMethodName, converterType, converterMethod, value);
    }

    /** Direct generated linkage preserving the literal key and ordinary Map value conversion/population. */
    protected final <T> T $addElementToMapViaStringConverter(String fieldOrMethodName, Class<?> converterType,
                                                           String converterMethod, String key, String value) {
        return super.addElementToMapViaConverter(fieldOrMethodName, converterType, converterMethod, key, value);
    }

    /** Preserve the recorded List element signature and original argument during converter dispatch. */
    protected final <T> T $addElementToCollectionViaCharSequenceConverter(String fieldOrMethodName, Class<?> converterType,
                                                                        String converterMethod, CharSequence value) {
        return super.addElementToCollectionViaConverter(fieldOrMethodName, converterType, converterMethod,
                new PojoWrapper(value, CharSequence.class));
    }

    /** Preserve the recorded Map value signature independently of its literal String key. */
    protected final <T> T $addElementToMapViaCharSequenceConverter(String fieldOrMethodName, Class<?> converterType,
                                                                 String converterMethod, String key, CharSequence value) {
        return super.addElementToMapViaConverter(fieldOrMethodName, converterType, converterMethod, key,
                new PojoWrapper(value, CharSequence.class));
    }

    /** Preserve the projected CharSequence signature when Groovy selects the recorded converter overload. */
    protected final <T> T $setSingleFieldViaCharSequenceConverter(String fieldOrMethodName, Class<?> converterType,
                                                                 String converterMethod, CharSequence value) {
        return super.setSingleFieldViaConverter(fieldOrMethodName, converterType, converterMethod,
                new PojoWrapper(value, CharSequence.class));
    }

    protected final <T> T $createSingleChild(Map<String, Object> namedParams, String fieldOrMethodName,
                                              Class<T> type, Boolean explicitType, String key, Closure<T> body) {
        return super.createSingleChild(namedParams, fieldOrMethodName, type, explicitType, key, body);
    }

    protected final Object $createSingleChild(Map<String, Object> namedParams, String fieldOrMethodName,
                                              BuilderFactoryProvider<?, ?> factory, String key, Closure<?> body) {
        return super.createSingleChild(namedParams, fieldOrMethodName, factory, key, body);
    }

    protected final <T> T $addNewDslElementToCollection(Map<String, Object> namedParams, String collectionName,
                                                         Class<? extends T> type, Boolean explicitType, String key,
                                                         Closure<T> body) {
        return super.addNewDslElementToCollection(namedParams, collectionName, type, explicitType, key, body);
    }

    protected final Object $addNewDslElementToCollection(Map<String, Object> namedParams, String collectionName,
                                                          BuilderFactoryProvider<?, ?> factory, String key,
                                                          Closure<?> body) {
        return super.addNewDslElementToCollection(namedParams, collectionName, factory, key, body);
    }

    protected final <T> T $addNewDslElementToMap(Map<String, Object> namedParams, String mapName,
                                                  Class<? extends T> type, Boolean explicitType, String key,
                                                  Closure<T> body) {
        return super.addNewDslElementToMap(namedParams, mapName, type, explicitType, key, body);
    }

    protected final Object $addNewDslElementToMap(Map<String, Object> namedParams, String mapName,
                                                   BuilderFactoryProvider<?, ?> factory, String key,
                                                   Closure<?> body) {
        return super.addNewDslElementToMap(namedParams, mapName, factory, key, body);
    }

    protected final void $assignMaterializedRelationship(String fieldName) {
        super.$assignMaterializedRelationship(fieldName);
    }

    protected final void $scheduleApplyLater(Closure<?> closure) {
        super.scheduleApplyLater(closure);
    }

    protected final void $scheduleApplyLater(KlumPhase phase, Closure<?> closure) {
        super.scheduleApplyLater(phase, closure);
    }

    protected final void $scheduleApplyLater(Integer number, Closure<?> closure) {
        super.scheduleApplyLater(number, closure);
    }

    @Override
    public void applyLater(Closure<?> closure) {
        super.applyLater(closure);
    }

    @Override
    public void applyLater(KlumPhase phase, Closure<?> closure) {
        super.applyLater(phase, closure);
    }

    @Override
    public void applyLater(Integer number, Closure<?> closure) {
        super.applyLater(number, closure);
    }
}
