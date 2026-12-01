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
package com.blackbuild.klum.ast.runtime.internal.validation.bean

import com.blackbuild.klum.ast.Validate
import com.blackbuild.klum.ast.validation.bean.Level
import com.blackbuild.klum.ast.runtime.internal.AbstractRuntimeTest
import com.blackbuild.klum.ast.runtime.validation.KlumValidationException
import com.blackbuild.klum.ast.runtime.validation.KlumValidationResult
import com.blackbuild.klum.ast.runtime.internal.validation.SingleObjectValidationHandler
import com.blackbuild.klum.ast.runtime.validation.KlumValidationOrigin
import com.blackbuild.klum.ast.validation.bean.internal.JSR380Validator
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.DecimalMin
import spock.lang.Issue

@Issue("258")
class JSR380ValidatorTest extends AbstractRuntimeTest {

    void "empty validation works"() {
        given:
        createInstance('''
            package pk

            @DSL
            class Foo extends TestObject {
            }
        ''')

        when:
        validateX(instance)

        then:
        noExceptionThrown()
    }

    void "simple validation with JBV 3.0 annotations"() {
        given:
        createInstance('''
            package pk

import jakarta.validation.constraints.Min
            import com.blackbuild.klum.ast.validation.bean.Level

            @DSL
            class Foo extends TestObject {
                // since we don't use AST-Transformation, we need to explicitly use assert
                @Min(20L)
                int value
            }
        ''')

        when:
        validateX(instance)

        then:
        thrown(KlumValidationException)

        when:
        createInstance()
        instance.value = 200
        validateX(instance)

        then:
        noExceptionThrown()
    }

    void "simple validation with inheritance"() {
        given:
        createClass('''
            package pk

import jakarta.validation.constraints.Min
            import com.blackbuild.klum.ast.validation.bean.Level

            @DSL
            class Foo extends TestObject {
                // since we don't use AST-Transformation, we need to explicitly use assert
                @Min(20L)
                int value
            }
            
            @DSL
            class Bar extends Foo {
                // since we don't use AST-Transformation, we need to explicitly use assert
                @Min(20L)
                int value2
            }
        ''')
        createInstanceOf("pk.Bar")

        when:
        validateX(instance)

        then:
        thrown(KlumValidationException)

        when: "only parent value satisfied"
        createInstanceOf("pk.Bar")
        instance.value = 200
        validateX(instance)

        then:
        thrown(KlumValidationException)

        when: "only child value satisfied"
        createInstanceOf("pk.Bar")
        instance.value2 = 200
        validateX(instance)

        then:
        thrown(KlumValidationException)

        when: "both values satisfied"
        createInstanceOf("pk.Bar")
        instance.value = 200
        instance.value2 = 200
        validateX(instance)

        then:
        noExceptionThrown()
    }

    void "simple validation different levels"() {
        given:
        createInstance('''
            package pk

            import jakarta.validation.constraints.Min
            import com.blackbuild.klum.ast.validation.bean.Level

            @DSL
            class Foo extends TestObject {
                @Min(value = 20L, payload = Level.WARNING)
                int value
            }
        ''')

        when:
        def result = validate(instance)

        then:
        result.has(Validate.Level.WARNING)
        result.issues.size() == 1
        result.issues.first().member == "value"
    }

    @Issue('1151')
    def 'provider facts distinguish inherited and repeated constraints while retaining comparator collisions'() {
        given:
        createClass('''
            package pk
            import jakarta.validation.constraints.Min
            import jakarta.validation.constraints.DecimalMin
            import com.blackbuild.klum.ast.validation.bean.Level

            class Parent extends TestObject {
                @Min(value = 20L, message = 'minimum {value}', payload = Level.WARNING)
                int inherited
            }
            @DSL class Foo extends Parent {
                @Min.List([
                    @Min(value = 10L, message = 'too small'),
                    @Min(value = 20L, message = 'too small')
                ])
                @DecimalMin(value = '30', message = 'too small')
                int value
            }
        ''')
        createInstanceOf('pk.Foo')
        def result = new KlumValidationResult('source')

        when:
        new JSR380Validator().validateInstance(instance, result)
        def inherited = result.issues.find { it.member == 'inherited' }
        def multiple = result.issues.find { it.member == 'value' }

        then:
        result.issues.size() == 2
        inherited.level == Validate.Level.WARNING
        inherited.message == 'minimum 20'
        inherited.origins == [KlumValidationOrigin.beanConstraint(Min, 'minimum {value}', 'minimum {value}')] as Set
        multiple.level == Validate.Level.ERROR
        multiple.message == 'too small'
        multiple.exception == null
        multiple.origins == [KlumValidationOrigin.beanConstraint(Min, 'too small', 'too small'),
                             KlumValidationOrigin.beanConstraint(DecimalMin, 'too small', 'too small')] as Set
        result.issues.every { issue -> issue.origins.every { origin ->
            origin.kind == KlumValidationOrigin.Kind.BEAN_CONSTRAINT &&
                    origin.declaringClass.empty && origin.memberName.empty &&
                    origin.reportTarget.empty && origin.relationshipConstraintType.empty
        } }
    }

    @Issue('1151')
    def 'class and cascaded container constraints retain provider facts without moving result ownership'() {
        given:
        createClass('''
            package pk
            import jakarta.validation.*
            import jakarta.validation.constraints.Min
            import java.lang.annotation.*

            @Constraint(validatedBy = RejectValidator)
            @Retention(RetentionPolicy.RUNTIME)
            @Target([ElementType.TYPE])
            @interface Reject {
                String message() default 'descriptor default'
                Class<?>[] groups() default []
                Class<? extends Payload>[] payload() default []
            }
            class RejectValidator implements ConstraintValidator<Reject, Object> {
                boolean isValid(Object value, ConstraintValidatorContext context) {
                    context.disableDefaultConstraintViolation()
                    context.buildConstraintViolationWithTemplate('actual violation').addConstraintViolation()
                    false
                }
            }
            class Child {
                @Min(5L) int slots
            }
            @Reject
            @DSL class Foo extends TestObject {
                @Valid List<Child> children = [new Child()]
            }
        ''')
        createInstanceOf('pk.Foo')
        def result = new KlumValidationResult('source')

        when:
        new JSR380Validator().validateInstance(instance, result)
        def classIssue = result.issues.find { it.member == '' }
        def cascade = result.issues.find { it.member == 'children[0].slots' }

        then:
        result.issues.size() == 2
        result.modelType.empty // A legacy result is not reassigned to the cascaded leaf.
        result.breadcrumbPath == 'source'
        classIssue.message == 'actual violation'
        classIssue.origins == [KlumValidationOrigin.beanConstraint(getClass('pk.Reject'),
                'actual violation', 'descriptor default')] as Set
        cascade.origins == [KlumValidationOrigin.beanConstraint(Min,
                '{jakarta.validation.constraints.Min.message}', '{jakarta.validation.constraints.Min.message}')] as Set
        result.issues.every { it.breadcrumbPath == 'source' && it.exception == null }
    }

    private static void validateX(Object instance) {
        def validator = new SingleObjectValidationHandler(instance)
        validator.execute().throwOn(Validate.Level.ERROR)
    }

    private static KlumValidationResult validate(Object instance) {
        def validator = new SingleObjectValidationHandler(instance)
        return validator.execute()
    }
}
