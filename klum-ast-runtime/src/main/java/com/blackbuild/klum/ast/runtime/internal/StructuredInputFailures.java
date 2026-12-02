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
import com.blackbuild.klum.ast.runtime.StructuredInputFailure.Category;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;

import static groovyjarjarasm.asm.Type.getMethodDescriptor;

/** Internal construction of the exact legacy exception with in-process Struct attribution. */
public final class StructuredInputFailures {
    private static final MethodHandle WRAP = findWrapper();

    private StructuredInputFailures() { }

    record Route(Member schemaMember, Converter converter) { }

    public record Member(String declaringType, String name, String descriptor) { }

    public record MethodIdentity(String declaringType, String name, String descriptor) {
        static MethodIdentity of(Method method) {
            return method == null ? null : new MethodIdentity(method.getDeclaringClass().getName(), method.getName(), getMethodDescriptor(method));
        }
    }

    public record Converter(MethodIdentity method, String targetType) { }

    public record Facts(Category category, String sourceLabel, String pointer, String externalName, Member schemaMember,
                        MethodIdentity operation, Converter converter, String expectedPayload) { }

    static KlumModelException wrap(String message, Throwable cause, Facts facts) {
        try {
            return (KlumModelException) WRAP.invokeExact(message, cause, facts);
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new AssertionError(failure);
        }
    }

    private static MethodHandle findWrapper() {
        // Both packages are in this runtime module. Link one private factory without exposing attribution on the public exception API.
        try {
            return MethodHandles.privateLookupIn(KlumModelException.class, MethodHandles.lookup())
                    .findStatic(KlumModelException.class, "wrapStructuredInput",
                            MethodType.methodType(KlumModelException.class, String.class, Throwable.class, Facts.class));
        } catch (ReflectiveOperationException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }
}
