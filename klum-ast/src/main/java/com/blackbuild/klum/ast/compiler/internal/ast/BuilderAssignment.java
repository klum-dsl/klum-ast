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
import groovy.lang.Newify;
import groovy.transform.CompileDynamic;
import groovy.transform.CompileStatic;
import groovy.transform.ConditionalInterrupt;
import groovy.transform.NullCheck;
import groovy.transform.Synchronized;
import groovy.transform.ThreadInterrupt;
import groovy.transform.TypeChecked;
import groovy.transform.WithReadLock;
import groovy.transform.WithWriteLock;
import org.codehaus.groovy.ast.ASTNode;
import org.codehaus.groovy.ast.AnnotatedNode;
import org.codehaus.groovy.ast.AnnotationNode;
import org.codehaus.groovy.ast.ClassNode;
import org.codehaus.groovy.ast.FieldNode;
import org.codehaus.groovy.ast.GenericsType;
import org.codehaus.groovy.ast.MethodNode;
import org.codehaus.groovy.ast.Parameter;
import org.codehaus.groovy.ast.expr.ArgumentListExpression;
import org.codehaus.groovy.ast.expr.Expression;
import org.codehaus.groovy.ast.expr.MethodCallExpression;
import org.codehaus.groovy.ast.expr.PropertyExpression;
import org.codehaus.groovy.ast.expr.VariableExpression;
import org.codehaus.groovy.ast.stmt.EmptyStatement;
import org.codehaus.groovy.ast.stmt.Statement;
import org.codehaus.groovy.control.CompilePhase;
import org.codehaus.groovy.control.SourceUnit;
import org.codehaus.groovy.transform.GroovyASTTransformationClass;
import org.codehaus.groovy.transform.NullCheckASTTransformation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static com.blackbuild.klum.ast.compiler.internal.ast.DslAstHelper.createGeneratedAnnotation;
import static com.blackbuild.klum.ast.compiler.internal.ast.GeneratedDslSupport.hasGeneratedTag;
import static com.blackbuild.klum.ast.compiler.internal.common.CommonAstHelper.addCompileError;
import static org.codehaus.groovy.control.CompilePhase.CANONICALIZATION;
import static org.codehaus.groovy.ast.ClassHelper.CLOSURE_TYPE;
import static org.codehaus.groovy.ast.ClassHelper.MAP_TYPE;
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

/** Generates strategy-first overloads and applies declaration policies to eligible Builder setters. */
final class BuilderAssignment {

    private static final String VALUE = "value";
    private static final String STRING_SETTER = BuilderAssignment.class.getName() + ".stringSetter";
    private static final String DISPATCH_TAG = "assignment-dispatch";
    private static final String OVERLOAD_TAG = "assignment-overload";
    private static final String SCOPE_TAG = "assignment-scope";
    private static final String SCOPE_METHOD = "withAssignmentPolicy";
    private static final String BODY_PREFIX = "$klum$assignmentBody$";
    private static final String DISPATCH_PREFIX = "$klum$assignmentDispatch$";
    private static final Set<String> TYPE_CHECKING_ANNOTATIONS = Set.of(
            CompileStatic.class.getName(), CompileDynamic.class.getName(), TypeChecked.class.getName());
    private static final Set<String> SET_METHOD_TRANSFORMS = Set.of(
            Synchronized.class.getName(), WithReadLock.class.getName(), WithWriteLock.class.getName(),
            ThreadInterrupt.class.getName(), ConditionalInterrupt.class.getName(),
            NullCheck.class.getName(), Newify.class.getName());
    private static final ClassNode NULL_CHECK = make(NullCheck.class);
    private static final ClassNode LOCAL_TRANSFORM = make(GroovyASTTransformationClass.class);
    private static final ClassNode GENERATED_BUILDER = make(GeneratedKlumBuilder.class);
    private static final ClassNode STRATEGY = make(AssignmentStrategy.class);
    private static final ClassNode OPT_IN = make(Builder.Assignment.class);
    private static final ClassNode BUILDER_METHOD = make(Builder.Method.class);

    private BuilderAssignment() { }

    static List<FieldNode> optedInFields(ClassNode model) {
        return model.getFields().stream()
                .filter(field -> field.getOwner().equals(model) && !assignmentDeclarations(field).isEmpty())
                .toList();
    }

    static void recordStringSetter(FieldNode field, MethodNode setter) {
        if (setter == null || !setter.isPublic() || field.isStatic()
                || !STRING_TYPE.equals(field.getOriginType())) return;

        // An exact String is a scalar regardless of Schema-level relationship options.
        field.setNodeMetaData(STRING_SETTER, setter);
    }

    static void generate(ClassNode model, ClassNode builder, List<FieldNode> assignmentFields, SourceUnit source,
                         Consumer<Runnable> afterCanonicalization) {
        List<AnnotationNode> classDeclarations = assignmentDeclarations(model);
        if (reportConflictingDeclarations(source, model, model.getNameWithoutPackage(), classDeclarations)) return;
        AssignmentStrategy classStrategy = classDeclarations.isEmpty() ? AssignmentStrategy.SET
                : declarationStrategy(classDeclarations.get(0), AssignmentStrategy.SET);

        model.getMethods().stream()
                .filter(method -> method.getDeclaringClass().equals(model))
                .filter(method -> !assignmentDeclarations(method).isEmpty())
                .forEach(method -> reportIneligible(source, method));

        List<MethodNode> declared = builder.getMethods().stream()
                .filter(method -> method.getDeclaringClass().equals(builder))
                .toList();
        declared.forEach(method -> checkInheritedOverloads(builder, source, method));
        declared.forEach(method -> generateMapOverload(model, builder, source, method, classStrategy, afterCanonicalization));
        declared.forEach(method -> inheritStringDispatch(builder, method));
        assignmentFields.forEach(field -> generateStringAssignment(builder, source, field, classStrategy));
        generateScope(model, builder, source);
    }

    private static void generateScope(ClassNode model, ClassNode builder, SourceUnit source) {
        // Groovy can dispatch to Builder operations and static Schema fallbacks across Java access boundaries.
        List<MethodNode> candidates = new ArrayList<>(builder.getMethods(SCOPE_METHOD));
        model.getMethods(SCOPE_METHOD).stream()
                .filter(MethodNode::isStatic)
                .forEach(candidates::add);
        for (MethodNode method : candidates) {
            if (isScope(method)) continue;
            List<Parameter> conflict = findCall(method, parameters -> acceptsTwoNulls(parameters)
                    && (parameters.size() != 1 || !isPrimitiveType(parameters.get(0).getOriginType().getComponentType())));
            if (conflict.isEmpty()) continue;
            reportConflict(source, method, conflict, "AssignmentStrategy, Closure",
                    method.getLineNumber() > 0 ? method : model);
            return;
        }

        MethodBuilder.createPublicMethod(SCOPE_METHOD)
                .returning(VOID_TYPE)
                .param(STRATEGY, "strategy")
                .delegatingClosureParam(builder, MethodBuilder.ClosureDefaultValue.NONE)
                .documentationTitle("Runs Builder configuration with a receiver-local assignment strategy.")
                .statement(builderHook("$klum$withAssignmentPolicy", args(varX("strategy"), varX("closure")),
                        param(STRATEGY, "strategy"), param(CLOSURE_TYPE, "closure")))
                .addTo(builder)
                .addAnnotation(createGeneratedAnnotation(BuilderAssignment.class, List.of(SCOPE_TAG)));
    }

    private static void checkInheritedOverloads(ClassNode builder, SourceUnit source, MethodNode method) {
        MethodNode overload = builder.getSuperClass().getMethods(method.getName()).stream()
                .filter(BuilderAssignment::isOverload)
                .findFirst().orElse(null);
        if (overload == null) return;

        List<Parameter> conflict = conflictingCall(method);
        if (!conflict.isEmpty()) reportConflict(source, method, conflict, payloadType(overload, 1), method);
    }

    private static void generateStringAssignment(ClassNode builder, SourceUnit source, FieldNode field,
                                                 AssignmentStrategy classStrategy) {
        MethodNode setter = field.getNodeMetaData(STRING_SETTER);
        if (setter == null || builder.getDeclaredMethod(setter.getName(), setter.getParameters()) != setter) {
            addCompileError(source, "@Builder.Assignment on a field requires a public generated String setter.", field);
            return;
        }
        List<AnnotationNode> declarations = assignmentDeclarations(field);
        if (reportConflictingDeclarations(source, field, field.getName(), declarations)
                || hasConflictingCall(builder, source, setter)) return;

        AssignmentStrategy strategy = declarationStrategy(declarations.get(0), classStrategy);
        MethodNode target = addDispatchMethod(builder, setter, wrapSetter(builder, source, setter, strategy, Runnable::run));
        addStrategyOverload(builder, setter, target);
    }

    private static void inheritStringDispatch(ClassNode builder, MethodNode method) {
        if (method.getReturnType().equals(STRING_TYPE)) {
            inheritOrdinaryDispatch(builder, method, STRING_TYPE);
        }
    }

    private static void inheritOrdinaryDispatch(ClassNode builder, MethodNode method, ClassNode payloadType) {
        if (!method.isPublic() || method.isStatic() || method.isAbstract()) return;
        List<Parameter> signature = findCall(method, parameters -> parameters.size() == 1
                && parameters.get(0).getOriginType().equals(payloadType));
        if (signature.isEmpty()) return;

        MethodNode inheritedSetter = builder.getSuperClass().getMethod(method.getName(), signature.toArray(Parameter[]::new));
        if (inheritedSetter == null || inheritedDispatch(builder, inheritedSetter) == null) return;

        // Bind to the inherited JVM signature so virtual dispatch also finds Groovy's late-generated default-argument methods.
        addDispatchMethod(builder, inheritedSetter, inheritedSetter);
    }

    private static List<AnnotationNode> assignmentDeclarations(AnnotatedNode site) {
        List<AnnotationNode> declarations = new ArrayList<>();
        for (AnnotationNode annotation : site.getAnnotations()) {
            ClassNode type = annotation.getClassNode();
            if (type.equals(OPT_IN)) {
                declarations.add(annotation);
            } else {
                declarations.addAll(type.getAnnotations(OPT_IN));
            }
        }
        return declarations;
    }

    private static void generateMapOverload(ClassNode model, ClassNode builder, SourceUnit source, MethodNode setter,
                                            AssignmentStrategy classStrategy, Consumer<Runnable> afterCanonicalization) {
        List<AnnotationNode> declarations = assignmentDeclarations(setter);
        if (reportConflictingDeclarations(source, setter, setter.getName(), declarations)) return;

        boolean optedIn = !declarations.isEmpty();
        if (optedIn && !isEligibleMapSetter(setter)) {
            reportIneligible(source, setter);
            return;
        }
        if (!isMapOperation(setter)) {
            inheritDefaultArgumentMapDispatch(builder, setter);
            return;
        }

        MethodNode inheritedDispatch = inheritedDispatch(builder, setter);
        if (!optedIn && inheritedDispatch == null) return;
        if (inheritedDispatch == null && hasConflictingCall(builder, source, setter)) return;

        AssignmentStrategy strategy = optedIn ? declarationStrategy(declarations.get(0), classStrategy)
                : AssignmentStrategy.SET;
        if (optedIn && !validateBodyTransforms(source, setter, strategy)) return;

        // Groovy's local transform registrations follow the source annotation even after the method moves.
        Consumer<Runnable> installPolicy = setter.getAnnotations().stream()
                .anyMatch(annotation -> registeredTransformAt(model, annotation, CANONICALIZATION))
                ? afterCanonicalization : Runnable::run;
        MethodNode target = optedIn ? wrapSetter(builder, source, setter, strategy, installPolicy) : setter;
        // An explicitly opted-in parent must let a descendant replace the policy-free behavior.
        MethodNode dispatch = addDispatchMethod(builder, setter, target);
        if (inheritedDispatch == null) {
            addStrategyOverload(builder, setter, dispatch);
        }
    }

    private static void inheritDefaultArgumentMapDispatch(ClassNode builder, MethodNode method) {
        if (method.getParameters().length > 1 && method.getReturnType().equals(VOID_TYPE)) {
            inheritOrdinaryDispatch(builder, method, MAP_TYPE);
        }
    }

    private static boolean reportConflictingDeclarations(SourceUnit source, AnnotatedNode site, String name,
                                                         List<AnnotationNode> declarations) {
        if (declarations.size() <= 1) return false;
        addCompileError(source, "Conflicting assignment strategies on " + name
                + ". Declare one direct or domain assignment strategy.", site);
        return true;
    }

    private static AssignmentStrategy declarationStrategy(AnnotationNode declaration, AssignmentStrategy fallback) {
        // Compiler annotation members distinguish omission from an explicitly encoded SET, including in binaries.
        Expression value = declaration.getMember(VALUE);
        if (value == null) return fallback;
        if (value instanceof PropertyExpression strategy) {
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

    private static boolean validateBodyTransforms(SourceUnit source, MethodNode setter, AssignmentStrategy strategy) {
        for (AnnotationNode annotation : setter.getAnnotations()) {
            ClassNode type = annotation.getClassNode();
            String name = type.getName();
            if (!type.getAnnotations(LOCAL_TRANSFORM).isEmpty()
                    && !TYPE_CHECKING_ANNOTATIONS.contains(name)
                    && !(strategy == AssignmentStrategy.SET && SET_METHOD_TRANSFORMS.contains(name))) {
                String policy = strategy == AssignmentStrategy.SET ? "assignment scope" : "assignment default";
                addCompileError(source, "Cannot apply an " + policy + " to " + setter.getName()
                        + " with method transform @" + type.getNameWithoutPackage()
                        + ". Move the transformed behavior to a separate helper and call it from the setter.", setter);
                return false;
            }
        }
        return true;
    }

    private static boolean registeredTransformAt(ClassNode model, AnnotationNode annotation, CompilePhase phase) {
        return model.getTransforms(phase).values().stream().anyMatch(nodes -> nodes.contains(annotation));
    }

    private static MethodNode wrapSetter(ClassNode builder, SourceUnit source, MethodNode setter, AssignmentStrategy strategy,
                                         Consumer<Runnable> installPolicy) {
        Parameter original = setter.getParameters()[0];
        Parameter publicParameter = param(original.getOriginType(), original.getName());
        publicParameter.addAnnotations(original.getAnnotations());

        MethodNode body = builder.addMethod(BODY_PREFIX + setter.getName(),
                ACC_PRIVATE | ACC_SYNTHETIC | (setter.getModifiers() & ACC_SYNCHRONIZED),
                setter.getReturnType(), new Parameter[]{original}, ClassNode.EMPTY_ARRAY, EmptyStatement.INSTANCE);
        body.setSynthetic(true);
        body.setSourcePosition(setter);
        body.setGenericsTypes(setter.getGenericsTypes());
        setter.getAnnotations().stream()
                .filter(annotation -> TYPE_CHECKING_ANNOTATIONS.contains(annotation.getClassNode().getName()))
                .forEach(body::addAnnotation);
        VariableExpression value = varX(publicParameter);
        VariableExpression mode = varX("$klum$policy$" + original.getName(), STRATEGY);
        Statement ordinary = block(declS(mode, builderHook("$klum$assignmentPolicyOr",
                        args(propX(classX(STRATEGY), strategy.name())), param(STRATEGY, "fallback"))),
                assignWhenAccepted(body, value, accepts(mode, value)));
        installPolicy.accept(() -> {
            body.setCode(setter.getCode());
            preserveNullChecks(source, setter, body);
            setter.setParameters(new Parameter[]{publicParameter});
            // An ordinary super call evaluates the policy and body of this declaration.
            setter.setCode(ordinary);
        });
        return body;
    }

    private static void preserveNullChecks(SourceUnit source, MethodNode setter, MethodNode body) {
        for (AnnotationNode annotation : setter.getAnnotations(NULL_CHECK)) {
            // Groovy's later transform targets the source method; apply the check to its accepted body instead.
            new NullCheckASTTransformation().visit(new ASTNode[]{annotation, body}, source);
            NullCheckASTTransformation.markAsProcessed(setter);
        }
    }

    private static MethodNode addDispatchMethod(ClassNode builder, MethodNode setter, MethodNode target) {
        Parameter parameter = param(setter.getParameters()[0].getOriginType(), VALUE);
        MethodCallExpression assign = callSetter(target, varX(parameter));
        MethodNode method = builder.addMethod(DISPATCH_PREFIX + setter.getName(),
                ACC_PROTECTED | ACC_SYNTHETIC, setter.getReturnType(), new Parameter[]{parameter}, ClassNode.EMPTY_ARRAY,
                setter.getReturnType().equals(VOID_TYPE) ? stmt(assign) : returnS(assign));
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
                .documentationTitle("Applies the supplied assignment strategy for this call.")
                .statement(builderHook("$klum$assertAssignmentMutable", ArgumentListExpression.EMPTY_ARGUMENTS))
                .statement(callX(classX(Objects.class), "requireNonNull", args(mode, constX("strategy"))));
        overload.statement(assignWhenAccepted(target, value, accepts(mode, value)));
        overload.addTo(builder)
                .addAnnotation(createGeneratedAnnotation(BuilderAssignment.class, List.of(OVERLOAD_TAG)));
    }

    private static Statement assignWhenAccepted(MethodNode target, VariableExpression value, Expression accepted) {
        MethodCallExpression assign = callSetter(target, value);
        return target.getReturnType().equals(VOID_TYPE)
                ? ifS(accepted, stmt(assign)) : returnS(ternaryX(accepted, assign, value));
    }

    private static Expression strategyIs(VariableExpression mode, AssignmentStrategy strategy) {
        return eqX(mode, propX(classX(STRATEGY), strategy.name()));
    }

    private static Expression accepts(VariableExpression mode, VariableExpression value) {
        Expression acceptsNonNullValue = orX(strategyIs(mode, AssignmentStrategy.SKIP_NULL), notX(callX(value, "isEmpty")));
        return orX(strategyIs(mode, AssignmentStrategy.SET), andX(notNullX(value), acceptsNonNullValue));
    }

    private static MethodCallExpression builderHook(String name, Expression arguments, Parameter... signature) {
        MethodCallExpression call = callX(varX("this"), name, arguments);
        call.setMethodTarget(GENERATED_BUILDER.getDeclaredMethod(name, signature));
        return call;
    }

    private static MethodCallExpression callSetter(MethodNode target, VariableExpression payload) {
        MethodCallExpression call = callX(varX("this"), target.getName(), args(payload));
        call.setMethodTarget(target);
        return call;
    }

    static boolean isOverload(MethodNode method) {
        return hasGeneratedTag(method, OVERLOAD_TAG);
    }

    static boolean isScope(MethodNode method) {
        return hasGeneratedTag(method, SCOPE_TAG);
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
        return findCall(method, BuilderAssignment::acceptsTwoNulls);
    }

    private static List<Parameter> findCall(MethodNode method, Predicate<List<Parameter>> matches) {
        List<Parameter> parameters = new ArrayList<>(List.of(method.getParameters()));
        if (matches.test(parameters)) return parameters;

        // Groovy generates shortened signatures by omitting defaulted parameters from right to left.
        for (int i = parameters.size() - 1; i >= 0 && parameters.size() > 1; i--) {
            if (parameters.get(i).hasInitialExpression()) {
                parameters.remove(i);
                if (matches.test(parameters)) return parameters;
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
        reportConflict(source, existing, parameters, "AssignmentStrategy, " + simpleTypeName(payloadType), site);
    }

    private static void reportConflict(SourceUnit source, MethodNode existing, List<Parameter> parameters,
                                       String generatedParameters, AnnotatedNode site) {
        String argumentTypes = parameters.stream()
                .map(parameter -> simpleTypeName(parameter.getOriginType()))
                .collect(Collectors.joining(", "));
        String name = existing.getName();
        addCompileError(source, "The existing " + name + "(" + argumentTypes
                + ") on " + existing.getDeclaringClass().getName() + " conflicts with generated "
                + name + "(" + generatedParameters + ").", site);
    }

    private static String simpleTypeName(ClassNode type) {
        return type.isArray() ? simpleTypeName(type.getComponentType()) + "[]" : type.getNameWithoutPackage();
    }

    private static void reportIneligible(SourceUnit source, MethodNode method) {
        addCompileError(source, "@Builder.Assignment requires a public void @Builder.Method with one typed Map "
                + "parameter, no default argument and no declared exceptions.", method);
    }
}
