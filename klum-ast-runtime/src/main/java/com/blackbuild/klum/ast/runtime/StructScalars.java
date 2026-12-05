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
package com.blackbuild.klum.ast.runtime;

import com.blackbuild.klum.ast.runtime.internal.EnumInputNames;

import java.util.Optional;

/** Standalone scalar lookup using Structured Input declarations. */
public final class StructScalars {

    private StructScalars() {
    }

    /**
     * Finds the enum constant for an exact external Structured Input token.
     * An annotated constant uses its {@code @Struct.Name} value as its sole token.
     * An unannotated constant uses its declared name.
     * The full packaged declaration is checked before looking up the token.
     * Resolving a match may initialize the enum class.
     *
     * @param targetType the enum class to look up
     * @param input the case-sensitive token, without normalization
     * @param <E> the enum type
     * @return the canonical enum constant, or empty for an unknown token
     * @throws NullPointerException if either argument is null
     * @throws IllegalArgumentException if the enum declaration has an empty or duplicate token,
     *         or the packaged declaration cannot be resolved
     */
    public static <E extends Enum<E>> Optional<E> findExact(Class<E> targetType, String input) {
        return EnumInputNames.findExact(targetType, input);
    }
}
