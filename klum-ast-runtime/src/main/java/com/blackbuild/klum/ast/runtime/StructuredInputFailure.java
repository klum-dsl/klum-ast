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

import com.blackbuild.klum.ast.runtime.internal.StructuredInputFailures.Facts;
import com.blackbuild.klum.ast.runtime.internal.StructuredInputFailures.Member;
import com.blackbuild.klum.ast.runtime.internal.StructuredInputFailures.Converter;
import com.blackbuild.klum.ast.runtime.internal.StructuredInputFailures.MethodIdentity;

/**
 * Immutable facts about a reached Struct failure. A nullable fact is absent when it cannot be
 * established at the failure site. Rendering and disclosure of these facts belong to the caller.
 */
public final class StructuredInputFailure {
    public enum Category {
        /** A reached input shape, type or value check rejected the payload. */
        PAYLOAD_REJECTED,
        /** The supplied name or input has no admitted route at this position. */
        UNADMITTED_INPUT,
        /** Dispatch or work performed by a selected public Builder operation failed. */
        SELECTED_INVOCATION_FAILED
    }

    private final Category category;
    private final String sourceLabel;
    private final String pointer;
    private final String externalName;
    private final SchemaMember schemaMember;
    private final Operation operation;
    private final SelectedConverter selectedConverter;
    private final String expectedPayload;

    StructuredInputFailure(Facts facts) {
        category = facts.category();
        sourceLabel = facts.sourceLabel();
        pointer = facts.pointer();
        externalName = facts.externalName();
        schemaMember = facts.schemaMember() == null ? null : new SchemaMember(facts.schemaMember());
        operation = facts.operation() == null ? null : new Operation(facts.operation());
        selectedConverter = facts.converter() == null ? null : new SelectedConverter(facts.converter());
        expectedPayload = facts.expectedPayload();
    }

    public Category getCategory() { return category; }

    /** Opaque caller-supplied or framework default label. */
    public String getSourceLabel() { return sourceLabel; }

    /** Escaped JSON Pointer. The empty string is the root, and null means unavailable. */
    public String getPointer() { return pointer; }

    /** Effective admitted name, if known. */
    public String getExternalName() { return externalName; }

    public SchemaMember getSchemaMember() { return schemaMember; }

    /** Exact selected public Builder declaration, if known. */
    public Operation getOperation() { return operation; }

    /** Recorded route and target. This identifies selection; it establishes neither execution nor exception origin. */
    public SelectedConverter getSelectedConverter() { return selectedConverter; }

    /** Expected payload description from the reached route or check, if known. */
    public String getExpectedPayload() { return expectedPayload; }

    /** A recorded Schema declaration. Declaring types use binary names. */
    public static final class SchemaMember {
        private final String declaringType;
        private final String name;
        private final String descriptor;

        private SchemaMember(Member member) {
            declaringType = member.declaringType();
            name = member.name();
            descriptor = member.descriptor();
        }

        public String getDeclaringType() { return declaringType; }
        public String getName() { return name; }

        /** JVM method descriptor when recorded, or null for a field. */
        public String getDescriptor() { return descriptor; }
    }

    /** A selected public Builder operation, identified by binary owner, name and JVM descriptor. */
    public static final class Operation {
        private final String declaringType;
        private final String name;
        private final String descriptor;

        private Operation(MethodIdentity method) {
            declaringType = method.declaringType();
            name = method.name();
            descriptor = method.descriptor();
        }

        public String getDeclaringType() { return declaringType; }
        public String getName() { return name; }
        public String getDescriptor() { return descriptor; }
    }

    /** The recorded converter declaration and the binary name of its conversion target. */
    public static final class SelectedConverter {
        private final String declaringType;
        private final String name;
        private final String descriptor;
        private final String targetType;

        private SelectedConverter(Converter converter) {
            declaringType = converter.method().declaringType();
            name = converter.method().name();
            descriptor = converter.method().descriptor();
            targetType = converter.targetType();
        }

        public String getDeclaringType() { return declaringType; }
        public String getName() { return name; }
        public String getDescriptor() { return descriptor; }
        public String getTargetType() { return targetType; }
    }
}
