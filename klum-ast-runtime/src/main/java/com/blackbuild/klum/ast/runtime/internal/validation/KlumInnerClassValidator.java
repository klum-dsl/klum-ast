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
package com.blackbuild.klum.ast.runtime.internal.validation;

import com.blackbuild.klum.ast.Validate;
import com.blackbuild.klum.ast.runtime.KlumSchemaException;
import com.blackbuild.klum.ast.runtime.internal.LifecycleHelper;
import com.blackbuild.klum.ast.runtime.internal.process.PhaseDriver;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationIssue;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationOrigin;
import org.codehaus.groovy.runtime.InvokerHelper;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

public class KlumInnerClassValidator extends KlumAnnotationsValidator {

    @Override
    protected void doValidateInstance() {
        LifecycleHelper.getLifecycleClasses(instance.getClass(), Validate.class).forEach(this::validateInnerClass);
        Set<Class<?>> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Class<?> modelType = instance.getClass(); modelType != null; modelType = modelType.getSuperclass()) {
            for (Class<?> contract : modelType.getInterfaces()) {
                validateInterface(contract, visited);
            }
        }
    }

    private void validateInterface(Class<?> contract, Set<Class<?>> visited) {
        if (!visited.add(contract)) return;

        for (Class<?> ruleClass : contract.getDeclaredClasses()) {
            if (ruleClass.isAnnotationPresent(Validate.class)) {
                validateInterfaceRule(ruleClass);
            }
        }
        for (Class<?> parent : contract.getInterfaces()) {
            validateInterface(parent, visited);
        }
    }

    private void validateInnerClass(Class<?> validatorClass) {
        try {
            Object validatorInstance = validatorClass.getConstructor(validatorClass.getDeclaringClass()).newInstance(instance);
            ruleMethods(validatorClass)
                    .forEach(method -> validateMethod(validatorInstance, method));
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException | NoSuchMethodException e) {
            throw new KlumSchemaException(e);
        }

    }

    private void validateInterfaceRule(Class<?> ruleClass) {
        Object receiver = instantiateInterfaceRule(ruleClass);
        interfaceRuleMethods(ruleClass).forEach(method -> invokeInterfaceRule(receiver, method));
    }

    private List<Method> interfaceRuleMethods(Class<?> ruleClass) {
        try {
            return ruleMethods(ruleClass)
                    .filter(method -> method.getDeclaringClass() == ruleClass)
                    .toList();
        } catch (SecurityException | LinkageError failure) {
            throw interfaceRuleError(ruleClass, "cannot discover rule methods", failure);
        }
    }

    private Object instantiateInterfaceRule(Class<?> ruleClass) {
        int modifiers = ruleClass.getModifiers();
        try {
            if (!Modifier.isPublic(modifiers) || !Modifier.isStatic(modifiers)
                    || Modifier.isAbstract(modifiers) || ruleClass.getSuperclass() != Object.class) {
                throw new IllegalArgumentException("Expected a public, concrete, static class directly extending Object");
            }

            Constructor<?>[] constructors = ruleClass.getDeclaredConstructors();
            if (constructors.length != 1) {
                throw new IllegalArgumentException("Expected exactly one declared constructor, found " + constructors.length);
            }

            Constructor<?> constructor = ruleClass.getConstructor(ruleClass.getDeclaringClass());
            return constructor.newInstance(instance);
        } catch (InvocationTargetException failure) {
            throw interfaceRuleError(ruleClass, "constructor failed", failure.getCause());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            throw interfaceRuleError(ruleClass, "cannot instantiate rule", failure);
        }
    }

    private Stream<Method> ruleMethods(Class<?> ruleClass) {
        return Arrays.stream(ruleClass.getMethods())
                .filter(method -> LifecycleHelper.isValidLifecycleClassMethod(method, Validate.class));
    }

    private void invokeInterfaceRule(Object receiver, Method method) {
        String member = ruleMember(receiver, method);
        Validate.Level level = getValidationLevelForMethod(method);
        KlumValidationOrigin origin = KlumValidationOrigin.methodRule(method);
        try {
            PhaseDriver.getContext().setMember(member);
            method.invoke(receiver);
        } catch (InvocationTargetException invocation) {
            Throwable failure = invocation.getCause();
            if (failure instanceof Error error && !(error instanceof AssertionError)) throw error;
            validationResult.addIssue(failedRule(member, level, origin, failure));
        } catch (IllegalAccessException | IllegalArgumentException failure) {
            throw interfaceRuleError(receiver.getClass(), "cannot access " + method.getName() + "()", failure);
        } finally {
            PhaseDriver.getContext().setMember(null);
        }
    }

    private KlumSchemaException interfaceRuleError(Class<?> ruleClass, String operation, Throwable cause) {
        Class<?> contract = ruleClass.getDeclaringClass();
        return new KlumSchemaException("Interface validation rule " + ruleClass.getName() + " declared by "
                + contract.getName() + " requires public " + ruleClass.getSimpleName() + "(" + contract.getName()
                + "): " + operation + " (" + cause + ")", cause);
    }

    private String ruleMember(Object receiver, Method method) {
        return receiver.getClass().getSimpleName() + "." + method.getName() + "()";
    }

    private void validateMethod(Object validatorInstance, Method method) {
        Validate.Level level = getValidationLevelForMethod(method);
        Optional<KlumValidationIssue> issue = withExceptionCheck(
                ruleMember(validatorInstance, method),
                level,
                KlumValidationOrigin.methodRule(method),
                () -> InvokerHelper.invokeMethod(validatorInstance, method.getName(), null)
        );

        issue.ifPresent(validationResult::addIssue);
    }

    private Validate.Level getValidationLevelForMethod(Method method) {
        Validate validate = method.getAnnotation(Validate.class);

        if (validate != null) return validate.level();

        return getValidateAnnotationOrDefault(method.getDeclaringClass()).level();
    }
}
