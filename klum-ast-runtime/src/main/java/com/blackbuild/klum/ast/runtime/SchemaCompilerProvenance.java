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

import com.blackbuild.klum.ast.runtime.generated.GeneratedSchema;
import com.blackbuild.klum.ast.runtime.generated.SchemaProvenance;

import java.util.Optional;

/**
 * Compiler provenance recorded on a Schema declaration. The compiler version identifies the
 * emitter and does not establish a minimum runtime or a compatibility guarantee.
 *
 * @param format marker format recorded by the emitter
 * @param compilerVersion exact emitting compiler artifact version, including any suffix
 * @since 4.3
 */
public record SchemaCompilerProvenance(int format, String compilerVersion) {

    /**
     * Reads provenance recorded directly on the supplied class. An unmarked class yields an
     * empty result even when a superclass declares provenance. Both legacy and current marker
     * formats are supported.
     *
     * @param schema the declaration to inspect
     * @return the declared provenance, if present
     */
    public static Optional<SchemaCompilerProvenance> findDeclared(Class<?> schema) {
        SchemaProvenance current = schema.getDeclaredAnnotation(SchemaProvenance.class);
        if (current != null) {
            return Optional.of(new SchemaCompilerProvenance(current.format(), current.compilerVersion()));
        }
        GeneratedSchema legacy = schema.getDeclaredAnnotation(GeneratedSchema.class);
        return legacy == null
                ? Optional.empty()
                : Optional.of(new SchemaCompilerProvenance(legacy.format(), legacy.compilerVersion()));
    }
}
