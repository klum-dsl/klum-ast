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

import com.blackbuild.klum.ast.Validate;
import com.blackbuild.klum.ast.runtime.KlumSchemaException;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationIssue;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationOrigin;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationResult;
import com.blackbuild.klum.ast.layer3.DefaultValues;

import java.lang.annotation.Annotation;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public final class FixedDefaults {
    private static final ClassValue<Map<String, Value>> VALUES = new ClassValue<>() {
        @Override protected Map<String, Value> computeValue(Class<?> model) {
            Map<String, Value> values = new LinkedHashMap<>();
            for (Class<?> layer : DslHelper.getDslHierarchyOf(model)) {
                Arrays.stream(layer.getDeclaredAnnotations())
                        .filter(FixedDefaults::isFixed)
                        .forEach(annotation -> collect(values, layer, layer.getName(), annotation));
            }
            return Collections.unmodifiableMap(values);
        }
    };

    private FixedDefaults() { }

    record Value(Field field, Object value, String origin) {
        boolean hasEarlierValue(Object current) {
            if (!field.getType().isPrimitive()) return current != null;
            // Builders do not distinguish a primitive's JVM initial value from an explicit assignment of it.
            Object initial = Array.get(Array.newInstance(field.getType(), 1), 0);
            return !Objects.equals(current, initial);
        }

        String message(String description) {
            return description + " fixed value for '" + field.getName() + "' from " + origin;
        }
    }

    static Map<String, Value> forModel(Class<?> model, SchemaRelationshipDeclaration relationship) {
        Map<String, Value> classValues = VALUES.get(model);
        if (relationship == null) return classValues;

        Class<?> owner = relationship.getDeclaringClass();
        Field field;
        try {
            field = owner.getDeclaredField(relationship.getName());
        } catch (NoSuchFieldException e) {
            throw new KlumSchemaException("Missing owning field " + owner.getName() + "#" + relationship.getName(), e);
        }
        var annotations = Arrays.stream(field.getDeclaredAnnotations()).filter(FixedDefaults::isFixed).toList();
        if (annotations.isEmpty()) return classValues;
        Class<?> child = Collection.class.isAssignableFrom(field.getType()) || Map.class.isAssignableFrom(field.getType())
                ? DslHelper.getClassFromType(DslHelper.getElementType(field)) : field.getType();
        Map<String, Value> values = new LinkedHashMap<>(classValues);
        String site = owner.getName() + "#" + field.getName();
        annotations.forEach(annotation -> collect(values, child, site, annotation));
        return values;
    }

    private static boolean isFixed(Annotation annotation) {
        DefaultValues defaults = annotation.annotationType().getAnnotation(DefaultValues.class);
        return defaults != null && defaults.fixed();
    }

    public static void validate(Object model, KlumValidationResult result) {
        forModel(model.getClass(), InternalKlumObjectSupport.getOwningRelationship(model)).forEach((name, fixed) -> {
            if (!Objects.equals(DslHelper.getFieldValue(model, fixed.field()), fixed.value())) {
                result.addIssue(new KlumValidationIssue(result.getBreadcrumbPath(), name,
                        fixed.message("Completed value differs from the"), null, Validate.Level.ERROR,
                        KlumValidationOrigin.field(fixed.field())));
            }
        });
    }

    private static void collect(Map<String, Value> values, Class<?> layer, String site, Annotation annotation) {
        Class<? extends Annotation> type = annotation.annotationType();
        String origin = "@" + type.getName() + " on " + site;
        for (var member : type.getDeclaredMethods()) {
            String name = member.getName().equals("value")
                    ? type.getAnnotation(DefaultValues.class).valueTarget() : member.getName();
            // The compiler resolved this name on the annotated layer before emitting its field identity.
            Field field = DslHelper.getField(layer, name).orElseThrow(() ->
                    new KlumSchemaException("Unknown fixed field '" + name + "' from " + origin));
            Object expected;
            try {
                expected = member.invoke(annotation);
            } catch (IllegalAccessException e) {
                throw new KlumSchemaException("Fixed default annotation " + origin
                        + " must be public and in a package accessible to the KlumAST runtime", e);
            } catch (ReflectiveOperationException e) {
                throw new KlumSchemaException("Cannot read fixed field '" + name + "' from " + origin, e);
            }
            Value previous = values.putIfAbsent(name, new Value(field, expected, origin));
            if (previous != null && !Objects.equals(previous.value(), expected)) {
                throw new KlumSchemaException("Conflicting fixed values for '" + name + "' from "
                        + previous.origin() + " and " + origin);
            }
        }
    }
}
