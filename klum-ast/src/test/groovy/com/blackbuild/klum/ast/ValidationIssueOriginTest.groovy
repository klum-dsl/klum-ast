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
import com.blackbuild.klum.ast.runtime.validation.KlumValidationOrigin
import spock.lang.Issue
import spock.lang.See
import spock.lang.Tag

@Issue('1151')
class ValidationIssueOriginTest extends AbstractDSLSpec {
    @Tag('documentary')
    @See('https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Validation.md#stored-issue-origins')
    def 'reads inherited field and closure declarations independently of result context'() {
        given:
        createClass '''
            package origins
            @DSL class WorkerBase {
                @Required(level = Validate.Level.WARNING) String cron
                @Validate(value = { it > 0 }, level = Validate.Level.WARNING) int slots
            }
            @DSL class SpecialWorker extends WorkerBase {}
            @DSL class Supplier { SpecialWorker worker }
        '''

        when:
        def supplier = getClass('Supplier').Create.With { worker {} }
        def result = KlumObjectSupport.of(supplier.worker).validation.result
        def declarations = result.issues.collect { it.origins.first() }

        then:
        result.modelType.orElseThrow().is(getClass('SpecialWorker'))
        result.owningRelationship.orElseThrow().declaringClass.is(getClass('Supplier'))
        result.owningRelationship.orElseThrow().name == 'worker'
        result.issues*.member == ['cron', 'slots']
        declarations.every { it.kind == KlumValidationOrigin.Kind.FIELD }
        declarations.every { it.declaringClass.orElseThrow().is(getClass('WorkerBase')) }
        declarations*.memberName*.orElseThrow() == ['cron', 'slots']
        result.issues.every { it.origins.size() == 1 }
        KlumObjectSupport.of(supplier.worker).validation.result.is(result)
    }

    def 'a reporter and field failure combine origins without assigning the later cause to the first report'() {
        given:
        createClass '''
            package origins
            import static com.blackbuild.klum.ast.runtime.KlumSchemaSupport.klumValidation
            @DSL class Worker {
                @Validate(value = { Worker.reportAndFail() }, level = Validate.Level.WARNING)
                String cron
                static boolean reportAndFail() {
                    klumValidation.issue('same finding', Validate.Level.WARNING)
                    throw new IllegalArgumentException('same finding')
                }
            }
        '''

        when:
        def worker = clazz.Create.One()
        def result = KlumObjectSupport.of(worker).validation.result
        def issue = result.issues.first()

        then:
        result.issues.size() == 1
        issue.message == 'same finding'
        issue.exception == null
        issue.origins == [KlumValidationOrigin.explicitReport(KlumValidationOrigin.ReportTarget.CURRENT),
                          KlumValidationOrigin.field(clazz.getDeclaredField('cron'))] as Set
    }

    def 'method origins name discovered declarations while dynamic dispatch and collision counts stay unchanged'() {
        given:
        createClass '''
            package origins
            @DSL class WorkerBase {
                static int inheritedRuns
                static int collisionRuns
                @Validate(level = Validate.Level.WARNING)
                void inheritedRule() { throw new IllegalStateException('base body must not run') }
                @Validate(level = Validate.Level.WARNING)
                void collisionRule() { throw new IllegalStateException('base body must not run') }
            }
            @DSL class SpecialWorker extends WorkerBase {
                @Override void inheritedRule() {
                    inheritedRuns++
                    throw new IllegalArgumentException('inherited finding')
                }
                @Override @Validate(level = Validate.Level.WARNING)
                void collisionRule() {
                    collisionRuns++
                    throw new IllegalArgumentException('same finding')
                }
                @Validate(level = Validate.Level.WARNING)
                class Rules {
                    void scheduled() { assert false : 'inner rule finding' }
                }
            }
        '''

        when:
        def worker = getClass('SpecialWorker').Create.One()
        def result = KlumObjectSupport.of(worker).validation.result
        def inherited = result.issues.find { it.member == 'inheritedRule()' }
        def collision = result.issues.find { it.member == 'collisionRule()' }
        def inner = result.issues.find { it.member == 'Rules.scheduled()' }

        then:
        getClass('WorkerBase').inheritedRuns == 1
        getClass('WorkerBase').collisionRuns == 2
        result.issues.size() == 3
        inherited.origins == [KlumValidationOrigin.methodRule(getClass('WorkerBase').getDeclaredMethod('inheritedRule'))] as Set
        collision.origins == [getClass('WorkerBase'), getClass('SpecialWorker')].collect {
            KlumValidationOrigin.methodRule(it.getDeclaredMethod('collisionRule'))
        } as Set
        inner.origins.first().kind == KlumValidationOrigin.Kind.METHOD_RULE
        inner.origins.first().declaringClass.orElseThrow().is(getClass('SpecialWorker$Rules'))
        inner.origins.first().memberName.orElseThrow() == 'scheduled'
        inherited.exception.message == 'inherited finding'
        collision.exception.message == 'same finding'
        inner.message.contains('inner rule finding')

        when:
        (1..3).each { KlumObjectSupport.of(worker).validation.verify() }

        then:
        getClass('WorkerBase').inheritedRuns == 1
        getClass('WorkerBase').collisionRuns == 2
        KlumObjectSupport.of(worker).validation.result.is(result)
    }
}
