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
import org.codehaus.groovy.ast.ClassNode;
import org.codehaus.groovy.ast.GenericsType;
import org.codehaus.groovy.ast.MethodNode;
import org.codehaus.groovy.ast.Parameter;
import org.codehaus.groovy.ast.expr.MethodCallExpression;
import org.codehaus.groovy.ast.expr.VariableExpression;
import org.codehaus.groovy.control.SourceUnit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.blackbuild.klum.ast.compiler.internal.common.CommonAstHelper.addCompileError;
import static org.codehaus.groovy.ast.ClassHelper.VOID_TYPE;
import static org.codehaus.groovy.ast.ClassHelper.make;
import static org.codehaus.groovy.ast.tools.GeneralUtils.*;

/** Generates the explicit strategy-first overload for opted-in authored Map setters. */
final class BuilderAssignment {

    private static final String MUTATION_GUARD = "$klum$assertMutable";
    private static final ClassNode STRATEGY = make(AssignmentStrategy.class);
    private static final ClassNode OPT_IN = make(Builder.Assignment.class);
    private static final ClassNode BUILDER_METHOD = make(Builder.Method.class);

    private BuilderAssignment() { }

    static void generate(ClassNode model, ClassNode builder, SourceUnit source) {
        model.getMethods().stream()
                .filter(method -> method.getDeclaringClass().equals(model))
                .filter(BuilderAssignment::optsIn)
                .forEach(method -> reportIneligible(source, method));

        // Collect before modifying the Builder method table.
        builder.getMethods().stream()
                .filter(method -> method.getDeclaringClass().equals(builder))
                .filter(BuilderAssignment::optsIn)
                .toList()
                .forEach(method -> generate(builder, source, method));
    }

    private static boolean optsIn(MethodNode method) {
        return !method.getAnnotations(OPT_IN).isEmpty();
    }

    private static void generate(ClassNode builder, SourceUnit source, MethodNode setter) {
        if (!isEligible(setter)) {
            reportIneligible(source, setter);
            return;
        }
        if (builder.getMethods(setter.getName()).stream().anyMatch(BuilderAssignment::hasStrategySignature)) {
            addCompileError(source, "Assignment overload conflicts with an existing " + setter.getName()
                    + "(AssignmentStrategy, Map) method.", setter);
            return;
        }

        Parameter strategy = param(STRATEGY, "strategy");
        Parameter payload = param(setter.getParameters()[0].getOriginType(), "value");
        VariableExpression value = varX(payload);
        VariableExpression mode = varX(strategy);
        MethodCallExpression guard = callX(varX("this"), MUTATION_GUARD);
        guard.setMethodTarget(make(GeneratedKlumBuilder.class).getDeclaredMethod(MUTATION_GUARD, Parameter.EMPTY_ARRAY));
        MethodCallExpression assign = callX(varX("this"), setter.getName(), args(value));
        assign.setMethodTarget(setter);

        MethodBuilder.createPublicMethod(setter.getName())
                .returning(VOID_TYPE)
                .params(strategy, payload)
                .sourceLinkTo(setter)
                .documentationTitle("Applies an explicit assignment strategy before calling the ordinary setter.")
                .statement(guard)
                .statement(callX(classX(Objects.class), "requireNonNull", args(mode, constX("strategy"))))
                .statement(ifS(
                        orX(eqX(mode, propX(classX(STRATEGY), "SET")),
                                andX(notNullX(value), notX(callX(value, "isEmpty")))),
                        stmt(assign)))
                .addTo(builder)
                .putNodeMetaData(BuilderAssignment.class, Boolean.TRUE);
    }

    static boolean isOverload(MethodNode method) {
        return Boolean.TRUE.equals(method.getNodeMetaData(BuilderAssignment.class));
    }

    private static boolean isEligible(MethodNode method) {
        return method.isPublic() && !method.isStatic() && !method.isAbstract()
                && method.getReturnType().equals(VOID_TYPE)
                && !method.getAnnotations(BUILDER_METHOD).isEmpty()
                && method.getParameters().length == 1
                && !method.getParameters()[0].hasInitialExpression()
                && isTypedMap(method.getParameters()[0].getOriginType())
                && method.getExceptions().length == 0;
    }

    private static boolean isTypedMap(ClassNode type) {
        GenericsType[] arguments = type.getGenericsTypes();
        return type.redirect().getName().equals(Map.class.getName())
                && arguments != null && arguments.length == 2
                && Arrays.stream(arguments).noneMatch(argument -> argument.isWildcard() || argument.isPlaceholder());
    }

    private static boolean hasStrategySignature(MethodNode method) {
        List<Parameter> parameters = new ArrayList<>(List.of(method.getParameters()));
        // Groovy generates shortened signatures by omitting defaulted parameters from right to left.
        for (int i = parameters.size() - 1; i >= 0 && parameters.size() > 2; i--) {
            if (parameters.get(i).hasInitialExpression())
                parameters.remove(i);
        }
        return parameters.size() == 2
                && parameters.get(0).getOriginType().redirect().equals(STRATEGY)
                && parameters.get(1).getOriginType().redirect().getName().equals(Map.class.getName());
    }

    private static void reportIneligible(SourceUnit source, MethodNode method) {
        addCompileError(source, "@Builder.Assignment requires a public void @Builder.Method with one typed Map "
                + "parameter, no default argument and no declared exceptions.", method);
    }
}
