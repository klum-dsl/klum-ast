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
package com.blackbuild.klum.ast;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Namespace for the structured external-input contract shared by import and schema generation. */
public final class Struct {

    /**
     * Admits a Map-rooted, acyclic data tree on an exact {@code Map<String, Object>} field or one-payload
     * {@link Builder.Method}. May be composed through domain annotations; no {@link Operation} is required.
     * Containers are copied freshly, numeric leaves become exact BigInteger/BigDecimal values, and nested null is allowed.
     * Every supplied Map, including an empty one, replaces the field or invokes the authored method once; omission does nothing.
     * Requires matched compiler/runtime/schema-generator artifacts and recompiled participating Schemas.
     */
    @Documented
    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.FIELD, ElementType.METHOD, ElementType.ANNOTATION_TYPE})
    public @interface RawData { }

    private Struct() {}

    /**
     * Defines one exact external token for a Schema member or enum constant in structured input and generated JSON Schema.
     * On an enum constant, replaces its declared name as an input value.
     * Does not rename the Groovy DSL or configure Jackson. The value must be nonempty.
     */
    @Documented
    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.FIELD, ElementType.METHOD})
    public @interface Name {
        String value();
    }

    /**
     * Excludes a field or admitted authored Builder method from structured input and JSON Schema.
     * Ordinary Groovy configuration and runtime validation are unchanged.
     */
    @Documented
    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.FIELD, ElementType.METHOD})
    public @interface Ignore {
    }

    /**
     * Marks an already admitted field as requiring presence in raw structured input.
     * This is a schema presence fact, independent of nullness, defaults and runtime validation.
     * May be carried transitively by a domain annotation applied to the field; it does not create a validator.
     */
    @Documented
    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.FIELD, ElementType.ANNOTATION_TYPE})
    public @interface Required {
    }

    /**
     * Selects a Schema-authored Builder operation for its effective external input name.
     * One eligible marked String/CharSequence operation wins. Exactly two marked Schema-authored operations may
     * instead admit one int/Integer and one exact String arm under the same effective name. This bounded family
     * requires complete compiler-frozen facts for both authored parameters, including an explicit zero count when
     * unconstrained. Supported parameter assertions and prose stay on their own JSON Schema branch; they do not
     * become runtime parameter validation. Other multiple marks reject. Use matched compiler/runtime/plugin artifacts
     * and recompile the participating Schema hierarchy; historical single-route contracts retain their interpretation.
     * Without a mark the candidate must be unique. Requires an existing public Builder projection (for example,
     * {@link Builder.Method}) and cannot override exclusion or unsupported operation roles.
     */
    @Documented
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.METHOD)
    public @interface Operation {
    }

    /**
     * Selects member spelling for structured input and generated JSON Schema.
     * Explicit choices bind Schema descendants; owned values resolve their own type hierarchy.
     * Explicit literal names and exclusions retain precedence. Data and instance keys are unchanged.
     */
    @Documented
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.TYPE)
    public @interface Naming {
        /** Required choice; explicit identity also binds descendants. */
        Profile value();

        /** Finite, locale-independent member naming rules. */
        enum Profile {
            /** Preserve native spelling exactly. */
            IDENTITY,
            /** Insert ASCII word boundaries and lowercase ASCII capitals; preserve all other characters. */
            KEBAB_CASE
        }
    }

    /**
     * Documentary strings for the exact structured-input property or authored operation payload.
     * Emitted as JSON Schema string examples, without parsing or validation against the property type or runtime constraints.
     * Values must be compile-time constant strings; they do not supply defaults or change construction behavior.
     */
    @Documented
    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.FIELD, ElementType.METHOD})
    public @interface Examples {
        String[] value();
    }

    /**
     * Selects generated JSON Schema output for a field's constraints or an admitted compiled converter parameter's constraints.
     * Does not change runtime validation, input admission, ordinary documentation, deprecation or structural bounds.
     * An inherited field keeps its declaring policy; a replacement declaration selects its own policy.
     * A selected converter parameter owns its policy independently of the containing field. Parameter placement
     * neither enables converter discovery nor enforces constraints at runtime.
     */
    @Documented
    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.FIELD, ElementType.PARAMETER})
    public @interface ConstraintProjection {
        /** Artifact policy; absence and an annotation without a value both select {@link Policy#PROJECT}. */
        Policy value() default Policy.PROJECT;

        /** Constraint-derived artifact output only; no recursive relationship or runtime validation policy. */
        enum Policy {
            /** Project supported assertions, retaining descriptions for unsupported constraint forms. */
            PROJECT,
            /** Describe captured runtime constraints without projecting their hard assertions. */
            TEXT_ONLY,
            /** Omit all constraint-derived output, including descriptions and source attribution. */
            OMIT
        }
    }

    /**
     * Literal documentary text hosted on an annotation type and appended to its Schema field's input description.
     * PROJECT and TEXT_ONLY retain it; OMIT suppresses it. This meta-annotation supplies no assertions,
     * examples, defaults or runtime validation, and never executes a handler or interpolates annotation members.
     */
    @Documented
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.ANNOTATION_TYPE)
    public @interface ConstraintDescription {
        String value();
    }
}
