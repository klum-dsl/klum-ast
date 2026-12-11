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

import com.blackbuild.klum.ast.AssignmentStrategy;
import com.blackbuild.klum.ast.Builder;
import com.blackbuild.klum.ast.runtime.generated.GeneratedKlumBuilder;
import groovy.transform.CompileDynamic;
import groovy.transform.CompileStatic;
import groovy.transform.TypeChecked;
import org.codehaus.groovy.ast.AnnotationNode;
import org.codehaus.groovy.ast.ClassNode;
import org.codehaus.groovy.ast.FieldNode;
import org.codehaus.groovy.ast.GenericsType;
import org.codehaus.groovy.ast.MethodNode;
import org.codehaus.groovy.ast.Parameter;
import org.codehaus.groovy.ast.expr.Expression;
import org.codehaus.groovy.ast.expr.MethodCallExpression;
import org.codehaus.groovy.ast.expr.PropertyExpression;
import org.codehaus.groovy.ast.expr.VariableExpression;
import org.codehaus.groovy.control.SourceUnit;
import org.codehaus.groovy.transform.GroovyASTTransformationClass;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static com.blackbuild.klum.ast.compiler.internal.ast.DslAstHelper.createGeneratedAnnotation;
import static com.blackbuild.klum.ast.compiler.internal.ast.GeneratedDslSupport.hasGeneratedTag;
import static com.blackbuild.klum.ast.compiler.internal.common.CommonAstHelper.addCompileError;
import static org.codehaus.groovy.ast.ClassHelper.STRING_TYPE;
import static org.codehaus.groovy.ast.ClassHelper.VOID_TYPE;
import static org.codehaus.groovy.ast.ClassHelper.isPrimitiveType;
import static org.codehaus.groovy.ast.ClassHelper.make;
import static org.codehaus.groovy.ast.tools.GeneralUtils.*;
import static groovyjarjarasm.asm.Opcodes.ACC_FINAL;
import static groovyjarjarasm.asm.Opcodes.ACC_PRIVATE;
import static groovyjarjarasm.asm.Opcodes.ACC_PUBLIC;
import static groovyjarjarasm.asm.Opcodes.ACC_PROTECTED;
import static groovyjarjarasm.asm.Opcodes.ACC_SYNCHRONIZED;
import static groovyjarjarasm.asm.Opcodes.ACC_SYNTHETIC;

/** Generates strategy-first overloads and applies declaration policies to authored Map setters. */
final class BuilderAssignment {

    private static final String VALUE = "value";
    private static final String STRING_SETTER = BuilderAssignment.class.getName() + ".stringSetter";
    private static final String DISPATCH_TAG = "assignment-dispatch";
    private static final String OVERLOAD_TAG = "assignment-overload";
    private static final String BODY_PREFIX = "$klum$assignmentBody$";
    private static final String DISPATCH_PREFIX = "$klum$assignmentDispatch$";
    private static final Set<String> TYPE_CHECKING_ANNOTATIONS = Set.of(
            CompileStatic.class.getName(), CompileDynamic.class.getName(), TypeChecked.class.getName());
    private static final ClassNode LOCAL_TRANSFORM = make(GroovyASTTransformationClass.class);
    private static final String MUTATION_GUARD = "$klum$assertMutable";
    private static final ClassNode STRATEGY = make(AssignmentStrategy.class);
    private static final ClassNode OPT_IN = make(Builder.Assignment.class);
    private static final ClassNode BUILDER_METHOD = make(Builder.Method.class);

    private BuilderAssignment() { }

    static List<FieldNode> optedInFields(ClassNode model) {
        return model.getFields().stream()
                .filter(field -> field.getOwner().equals(model) && !field.getAnnotations(OPT_IN).isEmpty())
                .toList();
    }

    static void recordStringSetter(FieldNode field, MethodNode setter) {
        if (setter == null || !setter.isPublic() || field.isStatic()
                || !STRING_TYPE.equals(field.getOriginType()) || field.getAnnotations(OPT_IN).isEmpty()) return;

        // An exact String is a scalar regardless of Schema-level relationship options.
        field.setNodeMetaData(STRING_SETTER, setter);
    }

    static void generate(ClassNode model, ClassNode builder, List<FieldNode> assignmentFields, SourceUnit source) {
        model.getMethods().stream()
                .filter(method -> method.getDeclaringClass().equals(model))
                .filter(method -> !assignmentDeclarations(method).isEmpty())
                .forEach(method -> reportIneligible(source, method));

        List<MethodNode> declared = builder.getMethods().stream()
                .filter(method -> method.getDeclaringClass().equals(builder))
                .toList();
        declared.forEach(method -> checkInheritedOverloads(builder, source, method));
        declared.forEach(method -> generateMapOverload(builder, source, method));
        assignmentFields.forEach(field -> generateStringOverload(builder, source, field));
    }

    private static void checkInheritedOverloads(ClassNode builder, SourceUnit source, MethodNode method) {
        MethodNode overload = builder.getSuperClass().getMethods(method.getName()).stream()
                .filter(BuilderAssignment::isOverload)
                .findFirst().orElse(null);
        if (overload == null) return;

        List<Parameter> conflict = conflictingCall(method);
        if (!conflict.isEmpty()) reportConflict(source, method, conflict, payloadType(overload, 1), method);
    }

    private static void generateStringOverload(ClassNode builder, SourceUnit source, FieldNode field) {
        MethodNode setter = field.getNodeMetaData(STRING_SETTER);
        if (setter == null || builder.getDeclaredMethod(setter.getName(), setter.getParameters()) != setter) {
            addCompileError(source, "@Builder.Assignment on a field requires a public generated String setter.", field);
            return;
        }
        if (declarationStrategy(field.getAnnotations(OPT_IN).get(0)) != AssignmentStrategy.SET) {
            addCompileError(source, "@Builder.Assignment on a String field does not support a declaration default. "
                    + "Use an explicit strategy on the call.", field);
            return;
        }
        if (!hasConflictingCall(builder, source, setter)) {
            addStrategyOverload(builder, setter, setter);
        }
    }

    private static List<AnnotationNode> assignmentDeclarations(MethodNode method) {
        List<AnnotationNode> declarations = new ArrayList<>();
        for (AnnotationNode annotation : method.getAnnotations()) {
            ClassNode type = annotation.getClassNode();
            if (type.equals(OPT_IN)) {
                declarations.add(annotation);
            } else {
                declarations.addAll(type.getAnnotations(OPT_IN));
            }
        }
        return declarations;
    }

    private static void generateMapOverload(ClassNode builder, SourceUnit source, MethodNode setter) {
        List<AnnotationNode> declarations = assignmentDeclarations(setter);
        if (declarations.size() > 1) {
            addCompileError(source, "Conflicting assignment strategies on " + setter.getName()
                    + ". Declare one direct or domain assignment strategy.", setter);
            return;
        }

        boolean optedIn = !declarations.isEmpty();
        if (optedIn && !isEligibleMapSetter(setter)) {
            reportIneligible(source, setter);
            return;
        }
        if (!isMapOperation(setter)) return;

        MethodNode inheritedDispatch = inheritedDispatch(builder, setter);
        if (!optedIn && inheritedDispatch == null) return;
        if (inheritedDispatch == null && hasConflictingCall(builder, source, setter)) return;

        AssignmentStrategy strategy = optedIn ? declarationStrategy(declarations.get(0)) : AssignmentStrategy.SET;
        if (strategy != AssignmentStrategy.SET) {
            validateBodyTransforms(source, setter);
        }
        MethodNode target = strategy == AssignmentStrategy.SET ? setter : wrapSetter(builder, setter, strategy);
        // An explicitly opted-in parent must let a descendant replace the policy-free behavior.
        MethodNode dispatch = addDispatchMethod(builder, setter, target);
        if (inheritedDispatch == null) {
            addStrategyOverload(builder, setter, dispatch);
        }
    }

    private static AssignmentStrategy declarationStrategy(AnnotationNode declaration) {
        if (declaration.getMember(VALUE) instanceof PropertyExpression strategy) {
            for (AssignmentStrategy candidate : AssignmentStrategy.values()) {
                if (candidate.name().equals(strategy.getPropertyAsString())) return candidate;
            }
        }
        return AssignmentStrategy.SET;
    }

    private static MethodNode inheritedDispatch(ClassNode builder, MethodNode setter) {
        for (ClassNode parent = builder.getSuperClass(); parent != null; parent = parent.getSuperClass()) {
            MethodNode dispatch = parent.getDeclaredMethod(DISPATCH_PREFIX + setter.getName(), setter.getParameters());
            if (dispatch != null && dispatch.isProtected() && (dispatch.getModifiers() & ACC_SYNTHETIC) != 0
                    && hasGeneratedTag(dispatch, DISPATCH_TAG)) {
                return dispatch;
            }
        }
        return null;
    }

    private static void validateBodyTransforms(SourceUnit source, MethodNode setter) {
        for (AnnotationNode annotation : setter.getAnnotations()) {
            ClassNode type = annotation.getClassNode();
            String name = type.getName();
            if (!type.getAnnotations(LOCAL_TRANSFORM).isEmpty()
                    && !TYPE_CHECKING_ANNOTATIONS.contains(name)) {
                addCompileError(source, "Cannot apply an assignment default to " + setter.getName()
                        + " with method transform @" + type.getNameWithoutPackage()
                        + ". Use an explicit assignment strategy on the call instead.", setter);
            }
        }
    }

    private static MethodNode wrapSetter(ClassNode builder, MethodNode setter, AssignmentStrategy strategy) {
        Parameter original = setter.getParameters()[0];
        Parameter publicParameter = param(original.getOriginType(), original.getName());
        publicParameter.addAnnotations(original.getAnnotations());

        MethodNode body = builder.addMethod(BODY_PREFIX + setter.getName(),
                ACC_PRIVATE | ACC_SYNTHETIC | (setter.getModifiers() & ACC_SYNCHRONIZED),
                VOID_TYPE, new Parameter[]{original}, ClassNode.EMPTY_ARRAY, setter.getCode());
        body.setSynthetic(true);
        body.setSourcePosition(setter);
        body.setGenericsTypes(setter.getGenericsTypes());
        setter.getAnnotations().stream()
                .filter(annotation -> TYPE_CHECKING_ANNOTATIONS.contains(annotation.getClassNode().getName()))
                .forEach(body::addAnnotation);

        VariableExpression value = varX(publicParameter);
        setter.setParameters(new Parameter[]{publicParameter});
        // A super call applies this declaration's policy and body, even if a child overrides the virtual bridge.
        Expression accepted = strategy == AssignmentStrategy.SKIP_NULL
                ? notNullX(value) : andX(notNullX(value), notEmpty(value));
        setter.setCode(block(stmt(mutationGuard()), ifS(accepted, stmt(callSetter(body, value)))));
        return body;
    }

    private static MethodNode addDispatchMethod(ClassNode builder, MethodNode setter, MethodNode target) {
        Parameter parameter = param(setter.getParameters()[0].getOriginType(), VALUE);
        MethodNode method = builder.addMethod(DISPATCH_PREFIX + setter.getName(),
                ACC_PROTECTED | ACC_SYNTHETIC, VOID_TYPE, new Parameter[]{parameter}, ClassNode.EMPTY_ARRAY,
                stmt(callSetter(target, varX(parameter))));
        method.setSynthetic(true);
        method.addAnnotation(createGeneratedAnnotation(BuilderAssignment.class, List.of(DISPATCH_TAG)));
        method.setGenericsTypes(setter.getGenericsTypes());
        return method;
    }

    private static void addStrategyOverload(ClassNode builder, MethodNode setter, MethodNode target) {
        Parameter strategy = param(STRATEGY, "strategy");
        Parameter payload = param(setter.getParameters()[0].getOriginType(), VALUE);
        VariableExpression value = varX(payload);
        VariableExpression mode = varX(strategy);

        MethodBuilder overload = MethodBuilder.createPublicMethod(setter.getName())
                .mod(ACC_PUBLIC | ACC_FINAL)
                .returning(setter.getReturnType())
                .params(strategy, payload)
                .setGenericsTypes(setter.getGenericsTypes())
                .sourceLinkTo(setter)
                .documentationTitle("Applies an explicit assignment strategy before calling the ordinary setter.")
                .statement(mutationGuard())
                .statement(callX(classX(Objects.class), "requireNonNull", args(mode, constX("strategy"))));
        Expression acceptsNonNullValue = orX(strategyIs(mode, AssignmentStrategy.SKIP_NULL), notEmpty(value));
        Expression accepted = orX(strategyIs(mode, AssignmentStrategy.SET),
                andX(notNullX(value), acceptsNonNullValue));
        MethodCallExpression assign = callSetter(target, value);
        if (setter.getReturnType().equals(VOID_TYPE)) {
            overload.statement(ifS(accepted, stmt(assign)));
        } else {
            overload.doReturn(ternaryX(accepted, assign, value));
        }
        overload.addTo(builder)
                .addAnnotation(createGeneratedAnnotation(BuilderAssignment.class, List.of(OVERLOAD_TAG)));
    }

    private static Expression strategyIs(VariableExpression mode, AssignmentStrategy strategy) {
        return eqX(mode, propX(classX(STRATEGY), strategy.name()));
    }

    private static MethodCallExpression mutationGuard() {
        MethodCallExpression guard = callX(varX("this"), MUTATION_GUARD);
        guard.setMethodTarget(make(GeneratedKlumBuilder.class).getDeclaredMethod(MUTATION_GUARD, Parameter.EMPTY_ARRAY));
        return guard;
    }

    private static Expression notEmpty(VariableExpression value) {
        return notX(callX(value, "isEmpty"));
    }

    private static MethodCallExpression callSetter(MethodNode target, VariableExpression payload) {
        MethodCallExpression call = callX(varX("this"), target.getName(), args(payload));
        call.setMethodTarget(target);
        return call;
    }

    static boolean isOverload(MethodNode method) {
        return hasGeneratedTag(method, OVERLOAD_TAG);
    }

    private static boolean isEligibleMapSetter(MethodNode method) {
        return isMapOperation(method)
                && !method.getAnnotations(BUILDER_METHOD).isEmpty()
                && !method.getParameters()[0].hasInitialExpression()
                && isTypedMap(method.getParameters()[0].getOriginType())
                && method.getExceptions().length == 0;
    }

    private static boolean isMapOperation(MethodNode method) {
        return method.isPublic() && !method.isStatic() && !method.isAbstract()
                && method.getReturnType().equals(VOID_TYPE)
                && method.getParameters().length == 1
                && method.getParameters()[0].getOriginType().redirect().getName().equals(Map.class.getName());
    }

    private static boolean isTypedMap(ClassNode type) {
        GenericsType[] arguments = type.getGenericsTypes();
        return type.redirect().getName().equals(Map.class.getName())
                && arguments != null && arguments.length == 2
                && Arrays.stream(arguments).noneMatch(argument -> argument.isWildcard() || argument.isPlaceholder());
    }

    private static boolean hasConflictingCall(ClassNode builder, SourceUnit source, MethodNode setter) {
        for (MethodNode method : builder.getMethods(setter.getName())) {
            if (!isVisibleIn(builder, method)) continue;
            List<Parameter> conflict = conflictingCall(method);
            if (!conflict.isEmpty()) {
                reportConflict(source, method, conflict, payloadType(setter, 0), setter);
                return true;
            }
        }
        return false;
    }

    private static boolean isVisibleIn(ClassNode builder, MethodNode method) {
        ClassNode owner = method.getDeclaringClass();
        return owner.equals(builder) || method.isPublic() || method.isProtected()
                || !method.isPrivate() && Objects.equals(owner.getPackageName(), builder.getPackageName());
    }

    private static List<Parameter> conflictingCall(MethodNode method) {
        List<Parameter> parameters = new ArrayList<>(List.of(method.getParameters()));
        if (acceptsTwoNulls(parameters)) return parameters;

        // Groovy generates shortened signatures by omitting defaulted parameters from right to left.
        for (int i = parameters.size() - 1; i >= 0 && parameters.size() > 1; i--) {
            if (parameters.get(i).hasInitialExpression()) {
                parameters.remove(i);
                if (acceptsTwoNulls(parameters)) return parameters;
            }
        }
        return List.of();
    }

    private static boolean acceptsTwoNulls(List<Parameter> parameters) {
        if (parameters.size() == 2) {
            return parameters.stream().noneMatch(parameter -> isPrimitiveType(parameter.getOriginType()));
        }
        // Groovy also treats a trailing array as varargs. Two nulls can fill it or leave it empty.
        if (parameters.size() == 1) {
            return parameters.get(0).getOriginType().isArray();
        }
        return parameters.size() == 3 && parameters.get(2).getOriginType().isArray()
                && !isPrimitiveType(parameters.get(0).getOriginType())
                && !isPrimitiveType(parameters.get(1).getOriginType());
    }

    private static ClassNode payloadType(MethodNode method, int index) {
        return method.getParameters()[index].getOriginType();
    }

    private static void reportConflict(SourceUnit source, MethodNode existing, List<Parameter> parameters,
                                       ClassNode payloadType, MethodNode site) {
        String argumentTypes = parameters.stream()
                .map(parameter -> simpleTypeName(parameter.getOriginType()))
                .collect(Collectors.joining(", "));
        String name = existing.getName();
        addCompileError(source, "The existing " + name + "(" + argumentTypes
                + ") on " + existing.getDeclaringClass().getName() + " conflicts with generated "
                + name + "(AssignmentStrategy, " + simpleTypeName(payloadType) + ").", site);
    }

    private static String simpleTypeName(ClassNode type) {
        return type.isArray() ? simpleTypeName(type.getComponentType()) + "[]" : type.getNameWithoutPackage();
    }

    private static void reportIneligible(SourceUnit source, MethodNode method) {
        addCompileError(source, "@Builder.Assignment requires a public void @Builder.Method with one typed Map "
                + "parameter, no default argument and no declared exceptions.", method);
    }
}
