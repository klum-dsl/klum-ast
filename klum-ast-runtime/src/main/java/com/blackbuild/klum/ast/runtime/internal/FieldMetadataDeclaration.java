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

import com.blackbuild.klum.ast.runtime.generated.GeneratedFieldMetadata;

import java.io.Serializable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Runtime identity and compiler-declared default for an opted-in field. */
record FieldMetadataDeclaration(Key key, String defaultConstant) {

    private static final ClassValue<Map<String, FieldMetadataDeclaration>> DECLARATIONS = new ClassValue<>() {
        @Override
        protected Map<String, FieldMetadataDeclaration> computeValue(Class<?> schema) {
            return Arrays.stream(schema.getDeclaredFields())
                    .filter(field -> field.isAnnotationPresent(GeneratedFieldMetadata.class))
                    .collect(Collectors.toUnmodifiableMap(Field::getName, FieldMetadataDeclaration::of));
        }
    };

    private static final ClassValue<Set<String>> OPERATION_NAMES = new ClassValue<>() {
        @Override
        protected Set<String> computeValue(Class<?> builder) {
            return Arrays.stream(builder.getDeclaredMethods())
                    .filter(method -> method.isAnnotationPresent(GeneratedFieldMetadata.Operation.class))
                    .map(Method::getName)
                    .collect(Collectors.toUnmodifiableSet());
        }
    };

    static boolean isOperationName(Class<?> builder, String name) {
        return name != null && OPERATION_NAMES.get(builder).contains(name);
    }

    static Optional<FieldMetadataDeclaration> find(Class<?> schema, String field, Class<?> enumType) {
        if (field == null || enumType == null) return Optional.empty();
        return Optional.ofNullable(DECLARATIONS.get(schema).get(field))
                .filter(declaration -> declaration.key.enumType == enumType);
    }

    static FieldMetadataDeclaration find(Field field) {
        return DECLARATIONS.get(field.getDeclaringClass()).get(field.getName());
    }

    private static FieldMetadataDeclaration of(Field field) {
        GeneratedFieldMetadata declared = field.getDeclaredAnnotation(GeneratedFieldMetadata.class);
        return new FieldMetadataDeclaration(
                new Key(field.getDeclaringClass(), field.getName(), declared.type()), declared.defaultConstant());
    }

    record Key(Class<?> schema, String field, Class<? extends Enum<?>> enumType) implements Serializable {}
}
