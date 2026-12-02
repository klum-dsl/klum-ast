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

import java.io.Serializable;
import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable producer-known origin of a stored validation finding. Declaration identity uses the actual
 * declaring Class, including its classloader identity, and member name. No reflection handle, Model value,
 * cause, occurrence, or execution history is retained. Origin grants no automatic right to disclose a message.
 */
public final class KlumValidationOrigin implements Serializable {
    private static final long serialVersionUID = 1L;

    /** The producing rule category, independent of the issue's free-form member text. */
    public enum Kind { FIELD, RELATIONSHIP_CONSTRAINT, METHOD_RULE, EXPLICIT_REPORT, UNAVAILABLE, BEAN_CONSTRAINT }

    /** How an explicit reporter selected its target; EXPLICIT need not differ from the current object. */
    public enum ReportTarget { CURRENT, EXPLICIT }

    private static final KlumValidationOrigin UNAVAILABLE =
            new KlumValidationOrigin(Kind.UNAVAILABLE, null, null, null, null);

    private final Kind kind;
    private final Class<?> declaringClass;
    private final String memberName;
    private final Class<? extends Annotation> relationshipConstraintType;
    private final ReportTarget reportTarget;
    private final Class<? extends Annotation> beanConstraintType;
    private final String violationMessageTemplate;
    private final String descriptorMessageTemplate;

    private KlumValidationOrigin(Kind kind, Class<?> declaringClass, String memberName,
                                 Class<? extends Annotation> relationshipConstraintType, ReportTarget reportTarget) {
        this.kind = kind;
        this.declaringClass = declaringClass;
        this.memberName = memberName;
        this.relationshipConstraintType = relationshipConstraintType;
        this.reportTarget = reportTarget;
        this.beanConstraintType = null;
        this.violationMessageTemplate = null;
        this.descriptorMessageTemplate = null;
    }

    private KlumValidationOrigin(Class<? extends Annotation> constraintType, String violationMessageTemplate,
                                 String descriptorMessageTemplate) {
        this.kind = Kind.BEAN_CONSTRAINT;
        this.declaringClass = null;
        this.memberName = null;
        this.relationshipConstraintType = null;
        this.reportTarget = null;
        this.beanConstraintType = Objects.requireNonNull(constraintType, "constraintType");
        this.violationMessageTemplate = Objects.requireNonNull(violationMessageTemplate, "violationMessageTemplate");
        this.descriptorMessageTemplate = Objects.requireNonNull(descriptorMessageTemplate, "descriptorMessageTemplate");
        if (!constraintType.isAnnotation())
            throw new IllegalArgumentException("constraintType must be an annotation type");
    }

    /** Snapshots the actual Schema field known by a field-validation producer. */
    public static KlumValidationOrigin field(Field declaration) {
        Objects.requireNonNull(declaration, "declaration");
        return new KlumValidationOrigin(Kind.FIELD, declaration.getDeclaringClass(), declaration.getName(), null, null);
    }

    /** Snapshots a constraint on the source owner's actual Schema relationship field. */
    public static KlumValidationOrigin relationshipConstraint(Field declaration, Class<? extends Annotation> constraintType) {
        Objects.requireNonNull(declaration, "declaration");
        return new KlumValidationOrigin(Kind.RELATIONSHIP_CONSTRAINT, declaration.getDeclaringClass(), declaration.getName(),
                Objects.requireNonNull(constraintType, "constraintType"), null);
    }

    /**
     * Snapshots the discovered rule declaration, including an inner rule-class method.
     * It does not identify the body reached by dynamic dispatch. Only no-argument declarations are supported.
     * @throws IllegalArgumentException if the declaration has parameters
     */
    public static KlumValidationOrigin methodRule(Method declaration) {
        Objects.requireNonNull(declaration, "declaration");
        if (declaration.getParameterCount() != 0)
            throw new IllegalArgumentException("Validation rule methods must have no parameters");
        return new KlumValidationOrigin(Kind.METHOD_RULE, declaration.getDeclaringClass(), declaration.getName(), null, null);
    }

    /** An explicit report makes no declaration claim, regardless of its member text. */
    public static KlumValidationOrigin explicitReport(ReportTarget target) {
        return new KlumValidationOrigin(Kind.EXPLICIT_REPORT, null, null, null, Objects.requireNonNull(target, "target"));
    }

    /**
     * Snapshots provider-known Bean constraint facts without retaining Jakarta/provider objects.
     * The actual violation template may differ from the descriptor default. No declaring member or unique
     * constraint occurrence is claimed. All three facts must be supplied by the producer.
     * @throws IllegalArgumentException if the constraint type is not an annotation
     */
    public static KlumValidationOrigin beanConstraint(Class<? extends Annotation> constraintType,
                                                      String violationMessageTemplate,
                                                      String descriptorMessageTemplate) {
        return new KlumValidationOrigin(constraintType, violationMessageTemplate, descriptorMessageTemplate);
    }

    /** A contributor whose producer supplied no attributable origin, including legacy constructor use. */
    public static KlumValidationOrigin unavailable() {
        return UNAVAILABLE;
    }

    /** Returns the producer category, independently of the issue's claimed location. */
    public Kind getKind() {
        return kind;
    }

    /**
     * Returns the actual declaring Schema or rule Class; empty when no declaration is known,
     * including Bean, explicit and unavailable origins.
     */
    public Optional<Class<?>> getDeclaringClass() {
        return Optional.ofNullable(declaringClass);
    }

    /** Returns the declared field or no-argument rule method name, without parentheses or occurrence text. */
    public Optional<String> getMemberName() {
        return Optional.ofNullable(memberName);
    }

    /** Returns the domain constraint annotation Class only for a relationship-constraint origin. */
    public Optional<Class<? extends Annotation>> getRelationshipConstraintType() {
        return Optional.ofNullable(relationshipConstraintType);
    }

    /** Returns the reporter's target selection only for an explicit report; no target object is retained. */
    public Optional<ReportTarget> getReportTarget() {
        return Optional.ofNullable(reportTarget);
    }

    /** Returns the provider-known constraint annotation Class, only for a Bean constraint origin. */
    public Optional<Class<? extends Annotation>> getBeanConstraintType() {
        return Optional.ofNullable(beanConstraintType);
    }

    /** Returns the actual, uninterpolated violation message template, only for a Bean constraint origin. */
    public Optional<String> getViolationMessageTemplate() {
        return Optional.ofNullable(violationMessageTemplate);
    }

    /** Returns the constraint descriptor's default message template, only for a Bean constraint origin. */
    public Optional<String> getDescriptorMessageTemplate() {
        return Optional.ofNullable(descriptorMessageTemplate);
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof KlumValidationOrigin that)) return false;
        return kind == that.kind && Objects.equals(declaringClass, that.declaringClass)
                && Objects.equals(memberName, that.memberName)
                && Objects.equals(relationshipConstraintType, that.relationshipConstraintType)
                && reportTarget == that.reportTarget
                && Objects.equals(beanConstraintType, that.beanConstraintType)
                && Objects.equals(violationMessageTemplate, that.violationMessageTemplate)
                && Objects.equals(descriptorMessageTemplate, that.descriptorMessageTemplate);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, declaringClass, memberName, relationshipConstraintType, reportTarget,
                beanConstraintType, violationMessageTemplate, descriptorMessageTemplate);
    }
}
