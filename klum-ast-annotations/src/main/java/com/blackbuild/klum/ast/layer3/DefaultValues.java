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
package com.blackbuild.klum.ast.layer3;

import com.blackbuild.klum.cast.KlumCastValidated;
import com.blackbuild.klum.cast.KlumCastValidator;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

/**
 * Marker interface to designate an annotation as a default value provider.
 * The attributes of the annotated annotation type will be used as default values for the annotated dsl object,
 * either as is, or, in the case of a closure member, the result of the closure.
 * The resulting default-value annotation can only be used on a {@code @DSL} class or a field declared by one.
 */
@Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
@Target(ElementType.ANNOTATION_TYPE)
@KlumCastValidated
@KlumCastValidator("com.blackbuild.klum.ast.compiler.internal.layer3.DefaultValuesCheck")
public @interface DefaultValues {
    /**
     * If false (default), the setting will fail if a matching field in the target object does not exist.
     * If true, missing fields are silently ignored.
     */
    boolean ignoreUnknownFields() default false;

    /** Applies every scalar member as a fixed value and checks it on the completed Model. Applies to DSL classes and owning fields. */
    boolean fixed() default false;

    /**
     * Maps the member 'values' of the annotated annotation to a specific target field in the annotated object.
     */
    String valueTarget() default "";
}
