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
package com.blackbuild.klum.ast.runtime.internal

import com.blackbuild.klum.ast.AbstractDSLSpec
import com.blackbuild.klum.ast.runtime.KlumModelException
import com.blackbuild.klum.ast.runtime.internal.process.BreadcrumbCollector
import spock.lang.Issue

@Issue('1132')
class RawDataFieldAssignmentTest extends AbstractDSLSpec {
    private URLClassLoader artifacts

    private Class schema() {
        createClass '''
            package rawassignment
            import com.blackbuild.klum.ast.*

            @DSL class Service {
                static List<String> events = []
                @Struct.RawData @Struct.Name('external') Map<String, Object> configuration = [initial: true]
                @Struct.Ignore Map<String, Object> external = [decoy: true]
                @Builder.Method void setInstanceAttribute(String name, Object value) {
                    events << 'authored attribute helper'
                }
                @PostCreate void created() { events << 'create' }
                @PostApply void applied() { events << 'apply' }
                @PostTree void tree() { events << 'tree' }
            }
        '''
        artifacts = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], getClass().classLoader)
        Class.forName('rawassignment.Service', false, artifacts)
    }

    def cleanup() { artifacts?.close() }

    def 'compiler association replaces only the authorized field with ordinary assignment normalization'() {
        given:
        def service = schema()
        def entry = new InputContractResolver().read(service).entries().external
        def input = [count: 3, nested: [null, false, '4']]
        def captured

        when:
        def model = service.Create.With {
            captured = delegate
            delegate.setConfiguration([ordinary: true])
            assert delegate.getInstanceAttribute('configuration') == [ordinary: true]
            delegate.applyStruct([external: input], 'field.json')
            assert delegate.getInstanceAttribute('configuration') == [count: 3G, nested: [null, false, '4']]
            assert delegate.getInstanceAttribute('configuration').count.getClass() == BigInteger
            assert delegate.getInstanceAttribute('configuration').getClass() == LinkedHashMap
            assert !delegate.getInstanceAttribute('configuration').is(input)
            assert delegate.getInstanceAttribute('external') == [decoy: true]
        }

        then:
        entry.source() == 'rawassignment.Service#configuration'
        entry.operation() == 'configuration'
        model.configuration == [count: 3G, nested: [null, false, '4']]
        model.external == [decoy: true]
        captured.getInstanceAttribute('configuration') == model.configuration
        service.events == ['create', 'apply', 'apply', 'tree']
    }

    def 'successful whole replacement records exactly one field attribution event: #input'() {
        given:
        def service = schema()
        def collector = Spy(BreadcrumbCollector.instance)
        def ordinaryCollector
        def stored

        when:
        service.Create.With {
            ordinaryCollector = BreadcrumbCollector.instance
            BreadcrumbCollector.INSTANCE.set(collector)
            try {
                // Direct internal entry avoids counting the public applyStruct call itself.
                StructuredInputSupport.applyToBuilder(delegate, [external: input], 'replacement.json')
                stored = delegate.getInstanceAttribute('configuration')
            } finally {
                BreadcrumbCollector.INSTANCE.set(ordinaryCollector)
            }
        }

        then:
        1 * collector.setVerb('configuration') >> { String verb -> callRealMethod() }
        stored == input
        service.events == ['create', 'apply', 'apply', 'tree']

        where:
        input << [[:], [nested: [false, null, 3G]]]
    }

    def 'caught invalid argument retains live Builder storage and does not execute a lifecycle callback'() {
        given:
        def service = schema()
        def failure
        def retained

        when:
        def model = service.Create.With {
            delegate.setConfiguration([prior: [value: 'kept']])
            retained = delegate.getInstanceAttribute('configuration')
            try {
                delegate.applyStruct([external: [first: 'checked', nested: [new Date()]]], 'invalid.json')
            } catch (KlumModelException invalid) {
                failure = invalid
            }
            assert delegate.getInstanceAttribute('configuration').is(retained)
            assert delegate.getInstanceAttribute('configuration') == [prior: [value: 'kept']]
            assert delegate.getInstanceAttribute('external') == [decoy: true]
            assert service.events == ['create']
        }

        then:
        failure instanceof KlumModelException
        failure.message.contains('/external/nested/0')
        model.configuration == [prior: [value: 'kept']]
        service.events == ['create', 'apply', 'tree']
    }

    def 'expired Builder rejects whole replacement before mutation'() {
        given:
        def service = schema()
        def builder
        def model = service.Create.With { builder = delegate }
        def before = builder.getInstanceAttribute('configuration')
        def events = new ArrayList(service.events)

        when:
        builder.applyStruct([external: [:]], 'expired.json')

        then:
        def failure = thrown(KlumModelException)
        failure.message.contains('Construction session')
        builder.getInstanceAttribute('configuration').is(before)
        model.configuration == [initial: true]
        service.events == events

        when:
        builder.setConfiguration([:])

        then:
        def ordinary = thrown(KlumModelException)
        ordinary.message.contains('Construction session')
        builder.getInstanceAttribute('configuration').is(before)
    }

    def 'sealed Builder in a current session rejects replacement and ordinary assignment'() {
        given:
        def service = schema()
        def completed = service.Create.One()
        def rawFailure
        def ordinaryFailure
        service.events.clear()

        when:
        service.Create.With {
            def sealedBuilder = FactoryHelper.createBuilder(service, null)
            sealedBuilder.sealTo(completed)
            def before = sealedBuilder.getInstanceAttribute('configuration')
            def events = new ArrayList(service.events)
            try {
                sealedBuilder.applyStruct([external: [:]], 'sealed.json')
            } catch (KlumModelException invalid) {
                rawFailure = invalid
            }
            assert sealedBuilder.getInstanceAttribute('configuration').is(before)
            try {
                sealedBuilder.setConfiguration([:])
            } catch (KlumModelException invalid) {
                ordinaryFailure = invalid
            }
            assert sealedBuilder.getInstanceAttribute('configuration').is(before)
            assert service.events == events
        }

        then:
        rawFailure.message.contains('unsealed ordinary generated Builder')
        ordinaryFailure.message.contains('sealed Builder cannot be configured')
        completed.configuration == [initial: true]
        service.events == ['create', 'apply', 'tree']
    }
}
