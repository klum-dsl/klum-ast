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

import com.blackbuild.klum.ast.runtime.KlumSchemaRelationship;
import com.blackbuild.klum.ast.runtime.KlumSchemaException;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationResult;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.util.Optional;

/** Lifecycle-owned result context; public readers retain the legacy result contract. */
final class StoredKlumValidationResult extends KlumValidationResult {
    private static final long serialVersionUID = 1L;

    private Class<?> modelType;
    private SchemaRelationshipDeclaration owningRelationship;
    private transient KlumSchemaRelationship relationshipView;
    private transient KlumSchemaException relationshipFailure;

    StoredKlumValidationResult(String breadcrumbPath) {
        super(breadcrumbPath);
    }

    void captureCompletedContext(Class<?> completedType, SchemaRelationshipDeclaration declaration) {
        modelType = completedType;
        owningRelationship = declaration;
        restoreRelationshipView();
    }

    @Override
    public Optional<Class<?>> getModelType() {
        return Optional.ofNullable(modelType);
    }

    @Override
    public Optional<KlumSchemaRelationship> getOwningRelationship() {
        if (relationshipFailure != null)
            throw relationshipFailure;
        return Optional.ofNullable(relationshipView);
    }

    private void restoreRelationshipView() {
        try {
            relationshipView = KlumSchemaRelationship.fromDeclaration(owningRelationship).orElse(null);
        } catch (KlumSchemaException exception) {
            // Preserve the existing read-time error for an explicit unresolvable declaration,
            // including otherwise readable same-version streams. Reads create no context state.
            relationshipFailure = exception;
        }
    }

    private void readObject(ObjectInputStream input) throws IOException, ClassNotFoundException {
        input.defaultReadObject();
        restoreRelationshipView();
    }
}
