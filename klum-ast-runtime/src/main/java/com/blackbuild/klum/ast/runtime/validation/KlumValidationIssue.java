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
package com.blackbuild.klum.ast.runtime.validation;

import com.blackbuild.klum.ast.Validate;
import org.jetbrains.annotations.NotNull;

import java.io.Serializable;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

import static java.util.Comparator.*;

/**
 * A validation finding belonging to one {@link KlumValidationResult}. Do not share an issue instance
 * between results: accepted comparator-equivalent findings augment its origins in place. Create a fresh
 * issue for each result. Origins do not affect legacy comparison, equality, hash code, rendering or cause.
 */
public class KlumValidationIssue implements Serializable, Comparable<KlumValidationIssue> {

    private static final Comparator<KlumValidationIssue> COMPARATOR =
            comparing(KlumValidationIssue::getBreadcrumbPath, nullsLast(naturalOrder()))
            .thenComparing(KlumValidationIssue::getLevel, reverseOrder())
            .thenComparing(KlumValidationIssue::getMember, nullsFirst(naturalOrder()))
            .thenComparing(KlumValidationIssue::getMessage, nullsLast(naturalOrder()));
    public final String member;
    public final String message;
    public final Exception exception;
    public final Validate.Level level;
    private final String breadcrumbPath;
    private final Set<KlumValidationOrigin> origins = new LinkedHashSet<>();

    /** Creates an unattributed finding for one result, retaining explicit UNAVAILABLE origin presence. */
    public KlumValidationIssue(String breadcrumbPath, String member, String message, Exception exception, Validate.Level level) {
        this(breadcrumbPath, member, message, exception, level, KlumValidationOrigin.unavailable());
    }

    /**
     * Creates a finding with producer-known origin. Use {@link KlumValidationOrigin#unavailable()} when
     * no authoritative origin is available; never infer a declaration from member text or an exception.
     * The instance must be contributed to only one result.
     */
    public KlumValidationIssue(String breadcrumbPath, String member, String message, Exception exception,
                               Validate.Level level, KlumValidationOrigin origin) {
        origins.add(Objects.requireNonNull(origin, "origin"));
        this.breadcrumbPath = breadcrumbPath;
        this.member = Objects.requireNonNullElse(member, "<none>");
        this.message = message;
        this.exception = exception;
        this.level = level;
    }

    /**
     * Returns an unmodifiable live set, initially containing this finding's producer origin. When the finding
     * represents a result entry, the set also retains origins of accepted comparator-equivalent contributions.
     * UNAVAILABLE is present if any accepted contributor lacks attribution, even alongside known origins.
     * This set is not an occurrence count or ordered execution history. Suppressed findings contribute nothing.
     * The exception on this issue belongs only to the first representative, not to every origin.
     */
    public Set<KlumValidationOrigin> getOrigins() {
        return Collections.unmodifiableSet(origins);
    }

    void mergeOriginsFrom(KlumValidationIssue contributor) {
        origins.addAll(contributor.origins);
    }

    public String getMessage() {
        return message;
    }

    public String getBreadcrumbPath() {
        return breadcrumbPath;
    }

    public String getFullPath() {
        return breadcrumbPath + "#" + member;
    }

    public String getFullMessage() {
        return getLevel().name() + " " + getFullPath() + ": " + message;
    }

    public String getLocalMessage() {
        return getLevel().name() + " #" + member + ": " + message;
    }

    public String getMember() {
        return member;
    }

    public Exception getException() {
        return exception;
    }

    public Validate.Level getLevel() {
        return level;
    }

    @Override
    public int compareTo(@NotNull KlumValidationIssue o) {
        return COMPARATOR.compare(this, o);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof KlumValidationIssue)) return false;
        KlumValidationIssue that = (KlumValidationIssue) o;
        return Objects.equals(member, that.member) && Objects.equals(message, that.message) && Objects.equals(exception, that.exception) && level == that.level && Objects.equals(breadcrumbPath, that.breadcrumbPath);
    }

    @Override
    public int hashCode() {
        return Objects.hash(member, message, exception, level, breadcrumbPath);
    }
}
