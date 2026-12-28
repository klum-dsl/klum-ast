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
package fixture.validation.consumer;

import com.blackbuild.klum.ast.Validate;
import com.blackbuild.klum.ast.runtime.KlumConstruction;
import com.blackbuild.klum.ast.runtime.KlumException;
import com.blackbuild.klum.ast.runtime.KlumObjectSupport;
import com.blackbuild.klum.ast.runtime.KlumSchemaException;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationException;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationIssue;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationOrigin;
import fixture.validation.model.AbstractPolicy;
import fixture.validation.model.BrokenPolicy;
import fixture.validation.model.GroovyPolicy;
import fixture.validation.model.HiddenPolicy;
import fixture.validation.model.JavaPolicy;
import fixture.validation.model.ManyPolicy;
import fixture.validation.model.MissingArgumentPolicy;
import fixture.validation.model.WrongPolicy;
import fixture.validation.rules.GroovyLimits;
import fixture.validation.rules.InvalidRules;
import fixture.validation.rules.Limits;

import java.util.Map;
import java.util.Set;

public class Main {
    public static void main(String[] args) throws Exception {
        Module fixture = Limits.class.getModule();
        Module runtime = KlumObjectSupport.class.getModule();
        String rulePackage = Limits.class.getPackageName();
        if (fixture.isNamed()) {
            assert runtime.isNamed();
            assert !fixture.isExported(rulePackage);
            assert !fixture.isOpen(rulePackage, runtime);
            boolean exported = args[0].equals("qualified");
            assert fixture.isExported(rulePackage, runtime) == exported;
            if (!exported) {
                schemaFailure(() -> JavaPolicy.Create.With(Map.of("mode", "pass")),
                        Limits.Rules.class, IllegalAccessException.class);
                assert Limits.CONSTRUCTIONS.get() == 0;
                System.out.println("interface-rules-unexported=true");
                return;
            }
        } else {
            assert args[0].equals("classpath");
            assert Limits.class.getProtectionDomain().getCodeSource().getLocation().getPath().endsWith("java-rules.jar");
            assert GroovyLimits.class.getProtectionDomain().getCodeSource().getLocation().getPath().endsWith("groovy-rules.jar");
        }
        checkJavaRules();
        checkGroovyRules();
        checkInvalidRules();
        System.out.println("interface-rules-" + args[0] + "=true");
    }

    private static void checkJavaRules() throws Exception {
        assert KlumObjectSupport.of(JavaPolicy.Create.With(Map.of("mode", "pass"))).getValidation().getResult()
                .getIssues().isEmpty();
        checkFinding("checked", "check", "checked finding", Limits.CHECKED, Validate.Level.WARNING);
        checkFinding("unchecked", "check", "unchecked finding", Limits.UNCHECKED, Validate.Level.WARNING);
        checkFinding("assertion", "check", "assertion finding", null, Validate.Level.WARNING);
        checkFinding("advice", "advise", "advisory finding", null, Validate.Level.INFO);
        try {
            JavaPolicy.Create.With(Map.of("mode", "fatal"));
            throw new AssertionError("fatal error should propagate");
        } catch (LinkageError failure) {
            assert failure == Limits.FATAL;
        }
        assert Limits.CONSTRUCTIONS.get() == 6;
        assert Limits.CALLS.get() == 6;
    }

    private static void checkFinding(String mode, String method, String message, Exception cause, Validate.Level level)
            throws Exception {
        var validation = KlumObjectSupport.of(JavaPolicy.Create.With(Map.of("mode", mode))).getValidation();
        var result = validation.getResult();
        var origin = KlumValidationOrigin.methodRule(Limits.Rules.class.getDeclaredMethod(method));
        assert result.getIssues().size() == 1;
        KlumValidationIssue issue = result.getIssues().iterator().next();
        assert issue.getFullPath().equals(result.getBreadcrumbPath() + "#Rules." + method + "()");
        assert issue.getLevel() == level;
        assert issue.getMessage().equals(message);
        assert issue.getException() == cause;
        assert issue.getOrigins().equals(Set.of(origin));
        int calls = Limits.CALLS.get();
        int constructions = Limits.CONSTRUCTIONS.get();
        validation.verify();
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                validation.verify(level);
                throw new AssertionError("stored finding should fail verification");
            } catch (KlumValidationException failure) {
                assert failure.getValidationResults().get(0) == result;
                assert validation.getResult().getIssues().iterator().next() == issue;
            }
        }
        assert Limits.CALLS.get() == calls;
        assert Limits.CONSTRUCTIONS.get() == constructions;
    }

    private static void checkGroovyRules() {
        assert KlumObjectSupport.of(GroovyPolicy.Create.With(Map.of("minimum", 1))).getValidation().getResult()
                .getIssues().isEmpty();
        var result = KlumObjectSupport.of(GroovyPolicy.Create.With(Map.of("minimum", 0))).getValidation().getResult();
        assert result.getIssues().size() == 1;
        assert result.getIssues().iterator().next().getMessage().contains("positive minimum required");
        assert GroovyLimits.Rules.getCalls() == 2;
    }

    private static void checkInvalidRules() {
        schemaFailure(WrongPolicy.Create::One, InvalidRules.WrongReceiver.Rules.class, NoSuchMethodException.class);
        schemaFailure(HiddenPolicy.Create::One, InvalidRules.HiddenConstructor.Rules.class, NoSuchMethodException.class);
        schemaFailure(ManyPolicy.Create::One, InvalidRules.ManyConstructors.Rules.class, IllegalArgumentException.class);
        schemaFailure(AbstractPolicy.Create::One, InvalidRules.AbstractRule.Rules.class, IllegalArgumentException.class);
        schemaFailure(MissingArgumentPolicy.Create::One, InvalidRules.BrokenMethodSignature.Rules.class,
                NoClassDefFoundError.class);
        var failure = schemaFailure(() -> KlumConstruction.withoutAutomaticVerification(BrokenPolicy.Create::One),
                InvalidRules.BrokenConstructor.Rules.class, IllegalStateException.class);
        assert failure.getCause() == InvalidRules.BrokenConstructor.FAILURE;
    }

    private static KlumSchemaException schemaFailure(Runnable factory, Class<?> rule, Class<? extends Throwable> cause) {
        try {
            factory.run();
            throw new AssertionError("expected schema failure for " + rule.getName());
        } catch (KlumException traversalFailure) {
            assert traversalFailure.getCause() instanceof KlumSchemaException : traversalFailure;
            KlumSchemaException failure = (KlumSchemaException) traversalFailure.getCause();
            String contract = rule.getDeclaringClass().getName();
            assert failure.getMessage().contains(rule.getName());
            assert failure.getMessage().contains(contract);
            assert failure.getMessage().contains("public Rules(" + contract + ")");
            assert cause.isInstance(failure.getCause()) : failure;
            return failure;
        }
    }
}
