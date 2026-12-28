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
package com.blackbuild.klum.ast

import com.blackbuild.klum.ast.runtime.KlumObjectSupport
import com.blackbuild.klum.ast.runtime.validation.KlumValidationException
import com.blackbuild.klum.ast.runtime.validation.KlumValidationOrigin
import org.codehaus.groovy.control.MultipleCompilationErrorsException
import spock.lang.Issue
import spock.lang.See
import spock.lang.Tag

@Issue('1232')
class InterfaceValidationDocumentaryTest extends AbstractDSLSpec {

    @Tag('documentary')
    @See('https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Validation.md#validation-classes-in-interfaces')
    def 'validates an implementing Model with shared interface rules (#mode)'() {
        given:
        createSecondaryClass """
            package rules

            import groovy.transform.CompileStatic

            class Runs {
                static int limits
                static int second
                static int schema
            }

            interface OrderLimits {
                int getMinUnits()
                int getMaxUnits()

                @Validate(level = Validate.Level.WARNING)
                class Rules {
                    private final OrderLimits model

                    public Rules(OrderLimits model) {
                        this.model = model
                    }

                    ${checking}
                    void check() {
                        Runs.limits++
                        assert model.minUnits <= model.maxUnits : 'Minimum exceeds maximum'
                    }

                    private void privateHelper() { throw new AssertionError('private helper') }

                    static void staticHelper() { throw new AssertionError('static helper') }

                    void helper(int unused) { throw new AssertionError('parameterized helper') }
                }
            }

            interface Left extends OrderLimits {}
            interface Right extends OrderLimits {}

            interface PolicyLimits extends Left, Right {
                @Validate(level = Validate.Level.WARNING)
                class Rules {
                    private final PolicyLimits model

                    public Rules(PolicyLimits model) {
                        this.model = model
                    }

                    ${checking}
                    void check() {
                        Runs.second++
                        assert model.minUnits <= model.maxUnits : 'Minimum exceeds maximum'
                    }
                }
            }

            @DSL abstract class BasePolicy implements PolicyLimits {
                int minUnits
                int maxUnits

                @Validate
                class SchemaRules {
                    void checkSchema() { Runs.schema++ }
                }
            }

            @DSL class OrderPolicy extends BasePolicy {}

            @DSL class UnrelatedPolicy {
                int minUnits
                int maxUnits
            }
        """
        def policy = getClass('rules.OrderPolicy')
        def runs = getClass('rules.Runs')
        def firstRule = getClass('rules.OrderLimits$Rules')
        def secondRule = getClass('rules.PolicyLimits$Rules')

        when:
        def unrelated = getClass('rules.UnrelatedPolicy').Create.With(minUnits: 3, maxUnits: 1)
        def valid = policy.Create.With(minUnits: 1, maxUnits: 3)
        def invalid = policy.Create.With(minUnits: 3, maxUnits: 1)
        def validation = KlumObjectSupport.of(invalid).validation
        def result = validation.result

        then:
        KlumObjectSupport.of(unrelated).validation.result.issues.empty
        KlumObjectSupport.of(valid).validation.result.issues.empty
        [runs.limits, runs.second, runs.schema] == [2, 2, 2]
        result.issues.size() == 1
        def issue = result.issues.first()
        issue.level == Validate.Level.WARNING
        issue.fullPath == result.breadcrumbPath + '#Rules.check()'
        issue.message.contains('Minimum exceeds maximum')
        issue.exception == null
        issue.origins == [firstRule, secondRule].collect {
            KlumValidationOrigin.methodRule(it.getDeclaredMethod('check'))
        } as Set

        when:
        validation.verify()
        validation.verify(Validate.Level.WARNING)

        then:
        def failure = thrown(KlumValidationException)
        failure.validationResults.any { it.is(result) }
        validation.result.is(result)
        validation.result.issues.first().is(issue)
        [runs.limits, runs.second, runs.schema] == [2, 2, 2]

        where:
        mode      | checking
        'dynamic' | ''
        'static'  | '@CompileStatic'
    }

    def 'rejects #shape in an interface validation class at compile time'() {
        when:
        createSecondaryClass """
            package rules

            import groovy.transform.TupleConstructor

            class RuleBase {}
            interface Parent {}
            interface Contract extends Parent {
                @Validate
                ${modifiers} Rules ${inheritance} {
                    ${constructor}
                }
            }
        """

        then:
        def failure = thrown(MultipleCompilationErrorsException)
        failure.message.contains(diagnostic)

        where:
        shape             | modifiers             | inheritance        | constructor                                                  | diagnostic
        'missing'         | 'class'               | ''                 | ''                                                           | 'exactly one declared constructor'
        'private'         | 'class'               | ''                 | 'private Rules(Contract model) {}'                           | 'public Rules(rules.Contract)'
        'Object receiver' | 'class'               | ''                 | 'public Rules(Object model) {}'                              | 'public Rules(rules.Contract)'
        'parent receiver' | 'class'               | ''                 | 'public Rules(Parent model) {}'                              | 'public Rules(rules.Contract)'
        'overloaded'      | 'class'               | ''                 | 'public Rules(Contract model) {}; public Rules() {}'          | 'exactly one declared constructor'
        'defaulted'       | 'class'               | ''                 | 'public Rules(Contract model = null) {}'                     | 'public Rules(rules.Contract)'
        'varargs'         | 'class'               | ''                 | 'public Rules(Contract... model) {}'                         | 'public Rules(rules.Contract)'
        'abstract'        | 'abstract class'      | ''                 | 'public Rules(Contract model) {}'                            | 'public, concrete, static class directly extending Object'
        'derived'         | 'class'               | 'extends RuleBase' | 'public Rules(Contract model) {}'                            | 'public, concrete, static class directly extending Object'
        'generated'       | '@TupleConstructor(defaults = false) class' | '' | 'Contract model'                                      | 'exactly one declared constructor'
    }
}
