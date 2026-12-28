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
package com.blackbuild.klum.ast.gdsl;

import com.blackbuild.klum.ast.gdsl.internal.KlumGdslMetadataFormat;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Generates portable GDSL metadata for build tools on the Java 17+ classpath. */
public final class KlumGdslMetadata {
    private KlumGdslMetadata() {}

    /**
     * Generates canonical v1 metadata. This method always emits v1.
     * The catalog comes first, followed by contributors in mapping ID order.
     * Write the returned text as UTF-8 to preserve the catalog's payload hashes.
     *
     * @param origin non-null label used in validation diagnostics
     * @param mappings non-null list of non-null declarations supplied by the Schema developer
     * @return an unmodifiable map of relative archive paths to entry text
     * @throws IllegalArgumentException if a mapping declaration is invalid
     */
    public static Map<String, String> generate(String origin, List<Mapping> mappings) {
        Objects.requireNonNull(origin, "origin");
        return KlumGdslMetadataFormat.entries(KlumGdslMetadataFormat.validate(mappings, origin));
    }

    /**
     * Immutable declaration validated by {@link #generate(String, List)}.
     *
     * @param id unique Schema-local mapping ID
     * @param fileNameSuffix literal filename suffix ending in .groovy
     * @param modelType qualified name of the declared Model
     */
    public record Mapping(String id, String fileNameSuffix, String modelType) {}
}
