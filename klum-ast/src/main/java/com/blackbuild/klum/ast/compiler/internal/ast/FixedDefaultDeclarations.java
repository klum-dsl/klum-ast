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

final class FixedDefaultDeclarations {
    private FixedDefaultDeclarations() { }

    static void enrich(ClassNode model, AnnotationNode schema) {
        Set<String> fixed = new LinkedHashSet<>();
        for (AnnotationNode domain : model.getAnnotations()) {
            ClassNode type = domain.getClassNode().redirect();
            AnnotationNode defaults = annotation(type, DefaultValues.class);
            if (defaults == null || !Boolean.TRUE.equals(constant(defaults.getMember("fixed")))) continue;
            if (!Modifier.isPublic(type.getModifiers())) {
                addCompileError("Fixed default annotation @" + type.getName() + " must be public", model, domain);
                continue;
            }
            if (CommonAstHelper.getNullSafeEnumMemberValue(annotation(type, Retention.class), "value",
                    RetentionPolicy.CLASS) != RetentionPolicy.RUNTIME) {
                addCompileError("Fixed default annotation @" + type.getName() + " must have runtime retention", model, domain);
                continue;
            }
            if (Boolean.TRUE.equals(constant(defaults.getMember("ignoreUnknownFields")))) {
                addCompileError("Fixed defaults must resolve every member to a stored Model field", model, domain);
                continue;
            }
            for (MethodNode member : type.getMethods()) {
                if (!member.getDeclaringClass().redirect().equals(type)) continue;
                String name = targetName(defaults, member);
                FieldNode field = name == null ? null : model.getField(name);
                if (!supported(field, member)) {
                    addCompileError("Fixed default @" + type.getName() + "." + member.getName()
                            + " must target a stored scalar Model field of the same type", model, domain);
                    continue;
                }
                if (StructuredInputConstraintMetadata.rawInputRequired(field)) {
                    addCompileError("Fixed field '" + name + "' cannot also require raw Struct input", model, domain);
                    continue;
                }
                fixed.add(field.getOwner().getName() + "#" + name);
            }
        }
        if (!fixed.isEmpty()) schema.setMember("fixedDefaults", new ListExpression(
                fixed.stream().<Expression>map(ConstantExpression::new).toList()));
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
