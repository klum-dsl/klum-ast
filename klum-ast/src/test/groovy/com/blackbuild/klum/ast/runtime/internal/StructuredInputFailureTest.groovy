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
import com.blackbuild.klum.ast.runtime.StructuredInputFailure
import com.blackbuild.klum.ast.runtime.StructuredInputFailure.Category
import com.blackbuild.klum.ast.runtime.StructuredInputFailure.Operation
import com.blackbuild.klum.ast.runtime.StructuredInputFailure.SchemaMember
import com.blackbuild.klum.ast.runtime.StructuredInputFailure.SelectedConverter
import spock.lang.Issue

@Issue('1152')
class StructuredInputFailureTest extends AbstractDSLSpec {
    def 'rejects one inherited renamed Map value without changing the existing wrapper'() {
        given:
        createSecondaryClass('''
            package tracer
            import com.blackbuild.klum.ast.*

            class Plan {}
            class AdaptedPlan extends Plan {}
            class Adapter {
                static final IllegalArgumentException SENTINEL = new IllegalArgumentException('sentinel')
                static AdaptedPlan fromString(String raw) { throw SENTINEL }
            }

            @DSL class Base {
                @Struct.Name('run/~plans')
                @Converters([Adapter])
                Map<String, Plan> schedules
            }
            @DSL class Service extends Base {}
        ''')
        String label = 'opaque: X/../~ ü'
        String pointer = '/run~1~0plans/a~1b~0c'

        when:
        new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], getClass().classLoader).withCloseable { artifacts ->
            Class service = artifacts.loadClass('tracer.Service')
            Throwable sentinel = artifacts.loadClass('tracer.Adapter').SENTINEL
            try {
                service.Create.FromStruct(['run/~plans': ['a/b~c': 'reject']], label)
                assert false: 'Expected the sentinel failure'
            } catch (KlumModelException failure) {
                assert failure.class == KlumModelException
                assert failure.cause.is(sentinel)
                assert failure.breadCrumbPath == '$/t.Service.FromStruct'
                assert failure.message == "$label at '$pointer', external name 'run/~plans', public Builder " +
                        'tracer.Base_DSL$Builder: expected successful invocation of public abstract tracer.Plan ' +
                        'tracer.Base_DSL$Builder.schedule(java.lang.String,java.lang.String); actual [Ljava.lang.Object; at $/t.Service.FromStruct'

                def context = failure.getStructuredInputFailure()
                assert context.getCategory() == Category.SELECTED_INVOCATION_FAILED
                assert context.getSourceLabel() == label
                assert context.getPointer() == pointer
                assert context.getExternalName() == 'run/~plans'
                SchemaMember member = context.getSchemaMember()
                assert member.getDeclaringType() == 'tracer.Base'
                assert member.getName() == 'schedules'
                assert member.getDescriptor() == null
                Operation operation = context.getOperation()
                assert operation.getDeclaringType() == 'tracer.Base_DSL$Builder'
                assert operation.getName() == 'schedule'
                assert operation.getDescriptor() == '(Ljava/lang/String;Ljava/lang/String;)Ltracer/Plan;'
                SelectedConverter converter = context.getSelectedConverter()
                assert converter.getDeclaringType() == 'tracer.Adapter'
                assert converter.getName() == 'fromString'
                assert converter.getDescriptor() == '(Ljava/lang/String;)Ltracer/AdaptedPlan;'
                assert converter.getTargetType() == 'tracer.Plan'
                assert context.getExpectedPayload() == 'String'

                def opaque = new KlumModelException('opaque wrapper', failure) {
                    @Override
                    StructuredInputFailure getStructuredInputFailure() { context }
                }
                def wrapper = StructuredInputFailures.wrap('Struct wrapper', opaque, null)
                assert wrapper.cause.is(opaque)
                assert wrapper.structuredInputFailure == null
                assert ObjectStreamClass.lookup(KlumModelException).serialVersionUID == 5188433732195049703L
                def bytes = new ByteArrayOutputStream()
                new ObjectOutputStream(bytes).withCloseable { it.writeObject(failure) }
                new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray())).withCloseable {
                    def restored = it.readObject()
                    assert restored.class == KlumModelException
                    assert restored.message == failure.message
                    assert restored.breadCrumbPath == failure.breadCrumbPath
                    assert restored.cause.class == sentinel.class
                    assert restored.cause.message == sentinel.message
                    assert restored.getStructuredInputFailure() == null
                }
            }
        }

        then:
        noExceptionThrown()
    }

    def 'root location is empty while a missing construction key has no reached pointer'() {
        given:
        createClass('''
            package failurelocation
            import com.blackbuild.klum.ast.DSL
            import com.blackbuild.klum.ast.Key
            @DSL class Service { @Key String name }
        ''')
        def artifacts = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], getClass().classLoader)
        def service = artifacts.loadClass('failurelocation.Service')

        when:
        service.Create.FromStruct(input as Map, 'service.yaml')

        then:
        def failure = thrown(KlumModelException)
        with(failure.structuredInputFailure) {
            category == Category.PAYLOAD_REJECTED
            pointer == location
            schemaMember?.name == member
        }

        cleanup:
        artifacts?.close()

        where:
        input | location | member
        null  | ''       | null
        [:]   | null     | 'name'
    }
}
