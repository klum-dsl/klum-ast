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
import com.blackbuild.klum.ast.runtime.internal.InternalKlumObjectSupport
import com.blackbuild.klum.ast.runtime.validation.KlumValidationException
import com.blackbuild.klum.ast.runtime.validation.KlumValidationOrigin
import spock.lang.Issue
import spock.lang.See
import spock.lang.Tag

@Issue('1151')
class ValidationResultContextTest extends AbstractDSLSpec {
    @Tag('documentary')
    @See('https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Validation.md#stored-result-context')
    def 'early-only findings gain completed context before validation and remain readable after completion'() {
        given:
        createClass '''
            package context
            import static com.blackbuild.klum.ast.runtime.KlumSchemaSupport.klumValidation
            @DSL class WorkerBase {
                static int validationRuns
                @Validate void countValidation() { validationRuns++ }
            }
            @DSL class SpecialWorker extends WorkerBase {
                @PostTree void reportEarly() { klumValidation.issue('check worker configuration', Validate.Level.WARNING) }
            }
            @DSL class SupplierBase { SpecialWorker worker }
            @DSL class Supplier extends SupplierBase {}
        '''
        def childBuilder
        def saved
        def originalIssue
        boolean transferred = false
        BuilderRelationshipLifetimeTest.observe(35) {
            saved = InternalKlumObjectSupport.getValidationResult(childBuilder)
            originalIssue = saved.issues.first()
            assert saved.modelType.empty
            assert saved.owningRelationship.empty
        }
        // Phase 45 is after allocation/transfer and before completed validation (50).
        BuilderRelationshipLifetimeTest.observe(45) {
            assert getClass('WorkerBase').validationRuns == 0
            assert saved.modelType.orElseThrow().is(getClass('SpecialWorker'))
            assert saved.owningRelationship.orElseThrow().declaringClass.is(getClass('SupplierBase'))
            assert saved.owningRelationship.orElseThrow().name == 'worker'
            transferred = true
        }

        when:
        def supplier = getClass('Supplier').Create.With {
            childBuilder = worker {}
        }
        def stored = KlumObjectSupport.of(supplier.worker).validation.result

        then:
        transferred
        saved.is(stored)
        stored.issues.first().is(originalIssue)
        stored.issues*.message == ['check worker configuration']
        stored.issues.first().origins == [KlumValidationOrigin.explicitReport(KlumValidationOrigin.ReportTarget.CURRENT)] as Set
        stored.issues.first().origins.first().declaringClass.empty
        stored.modelType.orElseThrow().is(getClass('SpecialWorker'))
        stored.owningRelationship.orElseThrow().name == 'worker'
        KlumObjectSupport.of(supplier).validation.verify().contains(stored)
        KlumObjectSupport.of(supplier.worker).validation.result.is(saved)
        getClass('WorkerBase').validationRuns == 1
        KlumObjectSupport.of(supplier).validation.result.modelType.orElseThrow().is(supplier.class)
        KlumObjectSupport.of(supplier).validation.result.owningRelationship.empty

        when: 'repeated relationship reads consume only retained declaration facts'
        def declarations = (1..3).collect { saved.owningRelationship.orElseThrow() }

        then:
        declarations.every {
            it.declaringClass.is(getClass('SupplierBase')) && it.name == 'worker'
        }
        declarations.toSet().size() == 1
        KlumObjectSupport.of(supplier.worker).validation.result.is(saved)
        saved.issues.size() == 1
        saved.issues.first().is(originalIssue)
        getClass('WorkerBase').validationRuns == 1
    }

    def 'completed inherited field failures retain immediate collection declarations without occurrences'() {
        given:
        createClass '''
            package context
            @DSL class WorkerBase { @Required String cron }
            @DSL class SpecialWorker extends WorkerBase {}
            @DSL class SupplierBase {
                List<SpecialWorker> workers
                @Field(keyMapping = { 'input.key' }) Map<String, SpecialWorker> indexed
            }
            @DSL class Supplier extends SupplierBase {}
        '''

        when:
        def workerType = getClass('SpecialWorker')
        getClass('Supplier').Create.With {
            workers = [workerType.Create.AsBuilder().With {}, workerType.Create.AsBuilder().With {}]
            indexed = ['input.key': workerType.Create.AsBuilder().With {}]
        }

        then:
        def failure = thrown(KlumValidationException)
        def children = failure.validationResults.findAll { it.modelType.orElse(null) == getClass('SpecialWorker') }
        children.size() == 3
        children.every { it.issues*.member == ['cron'] }
        children.every {
            it.issues.first().origins == [KlumValidationOrigin.field(getClass('WorkerBase').getDeclaredField('cron'))] as Set
        }
        children.every { it.owningRelationship.orElseThrow().declaringClass.is(getClass('SupplierBase')) }
        children.collect { it.owningRelationship.orElseThrow().name }.sort() == ['indexed', 'workers', 'workers']
        children.findAll { it.owningRelationship.orElseThrow().name == 'workers' }
                .collect { it.owningRelationship.orElseThrow() }.toSet().size() == 1
    }
}
