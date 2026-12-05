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
package com.blackbuild.klum.ast.compiler.internal.ast;

import com.blackbuild.klum.ast.FieldType;
import com.blackbuild.klum.ast.Key;
import com.blackbuild.klum.ast.Owner;
import com.blackbuild.klum.ast.layer3.DefaultValues;
import com.blackbuild.klum.ast.compiler.internal.common.CommonAstHelper;
import org.codehaus.groovy.ast.AnnotatedNode;
import org.codehaus.groovy.ast.AnnotationNode;
import org.codehaus.groovy.ast.ClassHelper;
import org.codehaus.groovy.ast.ClassNode;
import org.codehaus.groovy.ast.FieldNode;
import org.codehaus.groovy.ast.MethodNode;
import org.codehaus.groovy.ast.expr.ConstantExpression;
import org.codehaus.groovy.ast.expr.Expression;
import org.codehaus.groovy.ast.expr.ListExpression;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.reflect.Modifier;
import java.util.LinkedHashSet;
import java.util.Set;

import static com.blackbuild.klum.ast.compiler.internal.common.CommonAstHelper.addCompileError;
import static com.blackbuild.klum.ast.compiler.internal.common.CommonAstHelper.getAnnotation;
import static com.blackbuild.klum.ast.compiler.internal.common.CommonAstHelper.getElementTypeForCollection;
import static com.blackbuild.klum.ast.compiler.internal.common.CommonAstHelper.getElementTypeForMap;
import static com.blackbuild.klum.ast.compiler.internal.common.CommonAstHelper.isCollection;
import static com.blackbuild.klum.ast.compiler.internal.common.CommonAstHelper.isMap;

final class FixedDefaultDeclarations {
    private FixedDefaultDeclarations() { }

    static void enrich(ClassNode model, AnnotationNode schema) {
        setFacts(schema, "fixedDefaults", fixedFields(model, model));
    }

    static void prepareOwnerPlacements(ClassNode model) {
        for (FieldNode field : model.getFields()) {
            if (!field.getOwner().equals(model) || field.getAnnotations().stream().noneMatch(FixedDefaultDeclarations::isFixed))
                continue;
            ClassNode child = declaredChildType(field.getType());
            FieldType role = DslAstHelper.getFieldType(field);
            if (field.isStatic() || Modifier.isTransient(field.getModifiers()) || field.getName().startsWith("$")
                    || annotation(field, Owner.class) != null
                    || !Set.of(FieldType.DEFAULT, FieldType.OPTIONAL_LINK, FieldType.PROTECTED).contains(role)
                    || child == null || !DslAstHelper.isDSLObject(child) || Modifier.isAbstract(child.getModifiers())) {
                addCompileError("Fixed defaults require an owning field with a concrete DSL child type", model, field);
            } else {
                field.putNodeMetaData(FixedDefaultDeclarations.class, fixedFields(field, child));
            }
        }
    }

    private static ClassNode declaredChildType(ClassNode type) {
        if (isMap(type)) return getElementTypeForMap(type);
        if (isCollection(type)) return getElementTypeForCollection(type);
        return type;
    }

    static void enrichOwnerPlacement(FieldNode field, AnnotationNode fact) {
        Set<String> fixed = field.getNodeMetaData(FixedDefaultDeclarations.class);
        if (fixed != null) setFacts(fact, "ownedFixedDefaults", fixed);
    }

    private static void setFacts(AnnotationNode fact, String member, Set<String> fixed) {
        if (!fixed.isEmpty()) fact.setMember(member, new ListExpression(
                fixed.stream().<Expression>map(ConstantExpression::new).toList()));
    }

    private static boolean isFixed(AnnotationNode domain) {
        return fixedDefaultsMarker(domain.getClassNode().redirect()) != null;
    }

    private static AnnotationNode fixedDefaultsMarker(ClassNode type) {
        AnnotationNode defaults = annotation(type, DefaultValues.class);
        return defaults != null && Boolean.TRUE.equals(constant(defaults.getMember("fixed"))) ? defaults : null;
    }

    private static Set<String> fixedFields(AnnotatedNode site, ClassNode target) {
        ClassNode compilerOwner = site instanceof FieldNode field ? field.getOwner() : (ClassNode) site;
        Set<String> fixed = new LinkedHashSet<>();
        for (AnnotationNode domain : site.getAnnotations()) {
            ClassNode type = domain.getClassNode().redirect();
            AnnotationNode defaults = fixedDefaultsMarker(type);
            if (defaults == null) continue;
            addFixedFields(domain, type, defaults, compilerOwner, target, fixed);
        }
        return fixed;
    }

    private static void addFixedFields(AnnotationNode domain, ClassNode type, AnnotationNode defaults,
                                       ClassNode compilerOwner, ClassNode target, Set<String> fixed) {
        if (!Modifier.isPublic(type.getModifiers())) {
            addCompileError("Fixed default annotation @" + type.getName() + " must be public", compilerOwner, domain);
            return;
        }
        if (CommonAstHelper.getNullSafeEnumMemberValue(annotation(type, Retention.class), "value",
                RetentionPolicy.CLASS) != RetentionPolicy.RUNTIME) {
            addCompileError("Fixed default annotation @" + type.getName() + " must have runtime retention", compilerOwner, domain);
            return;
        }
        if (Boolean.TRUE.equals(constant(defaults.getMember("ignoreUnknownFields")))) {
            addCompileError("Fixed defaults must resolve every member to a stored Model field", compilerOwner, domain);
            return;
        }
        for (MethodNode member : type.getMethods()) {
            if (!member.getDeclaringClass().redirect().equals(type)) continue;
            String name = targetName(defaults, member);
            FieldNode field = name == null ? null : target.getField(name);
            if (!supported(field, member)) {
                addCompileError("Fixed default @" + type.getName() + "." + member.getName()
                        + " must target a stored scalar Model field of the same type", compilerOwner, domain);
            } else if (StructuredInputConstraintMetadata.rawInputRequired(field)) {
                addCompileError("Fixed field '" + name + "' cannot also require raw Struct input", compilerOwner, domain);
            } else {
                fixed.add(field.getOwner().getName() + "#" + name);
            }
        }
    }

    private static AnnotationNode annotation(AnnotatedNode node, Class<?> type) {
        return getAnnotation(node, ClassHelper.make(type));
    }

    private static String targetName(AnnotationNode defaults, MethodNode member) {
        if (!member.getName().equals("value")) return member.getName();
        Object target = constant(defaults.getMember("valueTarget"));
        return target instanceof String name && !name.isEmpty() ? name : null;
    }

    private static Object constant(Expression expression) {
        return expression instanceof ConstantExpression value ? value.getValue() : null;
    }

    private static boolean supported(FieldNode field, MethodNode member) {
        if (field == null || field.isStatic() || Modifier.isTransient(field.getModifiers()) || field.getName().startsWith("$")
                || !DslAstHelper.isDSLObject(field.getOwner())
                || annotation(field, Key.class) != null || annotation(field, Owner.class) != null) return false;
        FieldType role = DslAstHelper.getFieldType(field);
        if (role == FieldType.BUILDER || role == FieldType.TRANSIENT) return false;
        ClassNode value = member.getReturnType().redirect();
        return (ClassHelper.isPrimitiveType(value) || ClassHelper.STRING_TYPE.equals(value) || value.isEnum())
                && ClassHelper.getWrapper(value).equals(ClassHelper.getWrapper(field.getType().redirect()));
    }
}
