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

import com.blackbuild.klum.ast.FieldMetadata;
import com.blackbuild.klum.ast.FieldType;
import com.blackbuild.klum.ast.runtime.generated.GeneratedFieldMetadata;
import org.codehaus.groovy.ast.AnnotationNode;
import org.codehaus.groovy.ast.ClassHelper;
import org.codehaus.groovy.ast.ClassNode;
import org.codehaus.groovy.ast.FieldNode;
import org.codehaus.groovy.ast.MethodNode;
import org.codehaus.groovy.ast.Parameter;
import org.codehaus.groovy.ast.expr.ClassExpression;
import org.codehaus.groovy.ast.expr.Expression;
import org.codehaus.groovy.ast.expr.MethodCallExpression;
import org.codehaus.groovy.ast.expr.PropertyExpression;
import org.codehaus.groovy.ast.stmt.ExpressionStatement;
import org.codehaus.groovy.ast.stmt.ReturnStatement;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static com.blackbuild.klum.ast.compiler.internal.ast.DslAstHelper.getFieldType;
import static com.blackbuild.klum.ast.compiler.internal.ast.MethodBuilder.createPublicMethod;
import static com.blackbuild.klum.ast.compiler.internal.common.CommonAstHelper.addCompileError;
import static com.blackbuild.klum.ast.compiler.internal.common.CommonAstHelper.getAnnotation;
import static com.blackbuild.klum.ast.compiler.internal.common.CommonAstHelper.isCollection;
import static com.blackbuild.klum.ast.compiler.internal.common.CommonAstHelper.isMap;
import static groovyjarjarasm.asm.Opcodes.ACC_ENUM;
import static org.codehaus.groovy.ast.tools.GeneralUtils.args;
import static org.codehaus.groovy.ast.tools.GeneralUtils.callThisX;
import static org.codehaus.groovy.ast.tools.GeneralUtils.classX;
import static org.codehaus.groovy.ast.tools.GeneralUtils.constX;
import static org.codehaus.groovy.ast.tools.GeneralUtils.varX;

/** Validates and projects explicit enum metadata independently of payload operations. */
final class EnumFieldMetadata {
    private static final String VALUE = "value";
    private static final String WRITE_METADATA = "$klum$writeFieldMetadata";
    private static final ClassNode METADATA = ClassHelper.make(FieldMetadata.class);
    private static final ClassNode GENERATED_DECLARATION = ClassHelper.make(GeneratedFieldMetadata.class);
    private static final ClassNode GENERATED_OPERATION = ClassHelper.make(GeneratedFieldMetadata.Operation.class);

    private EnumFieldMetadata() {}

    static List<Declaration> prepare(DSLASTTransformation transformation) {
        ClassNode schema = transformation.annotatedClass;
        schema.getMethods().stream()
                .filter(method -> method.getDeclaringClass().equals(schema))
                .filter(method -> getAnnotation(method, GENERATED_OPERATION) != null)
                .forEach(method -> addCompileError("Generated field metadata markers are compiler-owned.", schema, method));

        List<Declaration> declarations = new ArrayList<>();
        for (FieldNode field : schema.getFields()) {
            if (!field.getOwner().equals(schema)) continue;
            if (getAnnotation(field, GENERATED_DECLARATION) != null)
                addCompileError("Generated field metadata markers are compiler-owned.", field);
            List<AnnotationNode> annotations = field.getAnnotations().stream()
                    .filter(annotation -> getAnnotation(annotation.getClassNode(), METADATA) != null)
                    .toList();
            if (annotations.size() > 1) {
                addCompileError("Only one enum metadata annotation is supported on field '" + field.getName() + "'.", field);
            } else if (annotations.size() == 1) {
                Declaration declaration = declaration(annotations.get(0), field, transformation);
                if (declaration != null) declarations.add(declaration);
            }
        }
        return declarations;
    }

    private static Declaration declaration(AnnotationNode annotation, FieldNode field, DSLASTTransformation transformation) {
        if (!isOrdinaryField(field, transformation)) {
            addCompileError("Enum field metadata requires an ordinary scalar, List or Map field: " + field.getName(), field);
            return null;
        }
        AnnotationNode marker = getAnnotation(annotation.getClassNode(), METADATA);
        if (!(marker.getMember(VALUE) instanceof ClassExpression enumExpression) || !enumExpression.getType().isEnum()) {
            addCompileError("FieldMetadata must name an enum type.", field, annotation);
            return null;
        }
        ClassNode enumType = enumExpression.getType().redirect();
        if (field.getType().redirect().equals(enumType)) {
            addCompileError("Field '" + field.getName() + "' must use a metadata enum distinct from its value type.", field);
            return null;
        }
        String defaultConstant = declaredDefault(annotation.getClassNode().redirect(), enumType);
        if (defaultConstant == null) {
            addCompileError("Metadata annotation " + annotation.getClassNode().getName() + " must declare "
                    + enumType.getName() + " value() with an explicit enum default.", field, annotation);
            return null;
        }
        Expression override = annotation.getMember(VALUE);
        String effectiveConstant = override == null ? defaultConstant : enumConstant(override, enumType);
        if (effectiveConstant == null) {
            addCompileError("Field metadata override must be a constant of " + enumType.getName() + ".", field, annotation);
            return null;
        }
        return new Declaration(field, enumType, effectiveConstant);
    }

    private static boolean isOrdinaryField(FieldNode field, DSLASTTransformation transformation) {
        ClassNode type = field.getType().redirect();
        return !field.isStatic() && !transformation.shouldFieldBeIgnored(field)
                && getFieldType(field) == FieldType.DEFAULT && !type.isArray()
                && (!isCollection(type) || type.equals(ClassHelper.LIST_TYPE))
                && (!isMap(type) || type.equals(ClassHelper.make(Map.class)))
                && !transformation.isRelationshipField(field);
    }

    private static String declaredDefault(ClassNode annotation, ClassNode enumType) {
        if (annotation.isResolved()) {
            return Arrays.stream(annotation.getTypeClass().getDeclaredMethods())
                    .filter(member -> member.getName().equals(VALUE) && member.getParameterCount() == 0)
                    .filter(member -> member.getReturnType().getName().equals(enumType.getName()))
                    .map(Method::getDefaultValue)
                    .filter(Enum.class::isInstance)
                    .map(value -> ((Enum<?>) value).name())
                    .findFirst().orElse(null);
        }
        MethodNode member = annotation.getDeclaredMethod(VALUE, Parameter.EMPTY_ARRAY);
        if (member == null || !member.hasAnnotationDefault() || !member.getReturnType().redirect().equals(enumType))
            return null;
        if (member.getCode() instanceof ReturnStatement value)
            return enumConstant(value.getExpression(), enumType);
        if (member.getCode() instanceof ExpressionStatement value)
            return enumConstant(value.getExpression(), enumType);
        return null;
    }

    private static String enumConstant(Expression value, ClassNode enumType) {
        if (value instanceof PropertyExpression property
                && property.getObjectExpression() instanceof ClassExpression receiver
                && receiver.getType().redirect().equals(enumType)) {
            String name = property.getPropertyAsString();
            FieldNode field = name == null ? null : enumType.getField(name);
            if (field != null && (field.getModifiers() & ACC_ENUM) != 0) return name;
        }
        return null;
    }

    static void generate(ClassNode builder, List<Declaration> declarations) {
        for (Declaration declaration : declarations) {
            FieldNode field = declaration.field();
            String name = field.getName() + "$";
            MethodNode collision = findCollision(builder, name);
            if (collision != null) {
                addCompileError("Cannot generate field metadata operation '" + name + "' for field '" + field.getName()
                        + "': existing Builder operation " + collision.getDeclaringClass().getName() + "#"
                        + collision.getTypeDescriptor() + " can be called with one argument.", field);
                continue;
            }
            ClassNode schema = field.getOwner();
            if (schema.isAbstract() || DslAstHelper.isDSLObject(schema.getSuperClass())) {
                addCompileError("Enum field metadata requires a concrete standalone Schema: " + field.getName(), field);
                continue;
            }
            generate(builder, declaration, name);
        }
    }

    private static MethodNode findCollision(ClassNode builder, String name) {
        return Stream.concat(builder.getMethods(name).stream(),
                        builder.getAllInterfaces().stream().flatMap(type -> type.getDeclaredMethods(name).stream()))
                .filter(method -> method.getDeclaringClass().equals(builder) || !method.isPrivate())
                .filter(EnumFieldMetadata::acceptsOneArgument)
                .findFirst().orElse(null);
    }

    private static boolean acceptsOneArgument(MethodNode method) {
        Parameter[] parameters = method.getParameters();
        if (parameters.length == 0) return false;
        // Groovy treats a trailing array as varargs. Defaulted parameters can be omitted from either call shape.
        int fixed = parameters[parameters.length - 1].getType().isArray() ? parameters.length - 1 : parameters.length;
        return Arrays.stream(parameters, 0, fixed).filter(parameter -> !parameter.hasInitialExpression()).count() <= 1;
    }

    private static void generate(ClassNode builder, Declaration declaration, String name) {
        FieldNode field = declaration.field();
        ClassNode enumType = declaration.enumType();
        AnnotationNode marker = new AnnotationNode(GENERATED_DECLARATION);
        marker.setMember("type", classX(enumType));
        marker.setMember("defaultConstant", constX(declaration.defaultConstant()));
        field.addAnnotation(marker);

        MethodCallExpression write = callThisX(WRITE_METADATA, args(classX(field.getOwner()), constX(field.getName()), varX(VALUE)));
        // Link to the exported generated ABI, including when the Schema lives in a named module.
        write.setMethodTarget(DSLASTTransformation.GENERATED_KLUM_BUILDER.getDeclaredMethods(WRITE_METADATA).get(0));
        MethodNode operation = createPublicMethod(name)
                .returning(ClassHelper.VOID_TYPE)
                .withDocumentation(doc -> doc.title("Sets enum metadata for " + field.getName() + ".")
                        .param(VALUE, "the non-null enum metadata value"))
                .param(enumType.getPlainNodeReference(), VALUE)
                .statement(write)
                .addTo(builder);
        operation.setSourcePosition(field);
        operation.addAnnotation(new AnnotationNode(GENERATED_OPERATION));
    }

    record Declaration(FieldNode field, ClassNode enumType, String defaultConstant) {}
}
