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
import groovyjarjarasm.asm.AnnotationVisitor
import groovyjarjarasm.asm.ClassReader
import groovyjarjarasm.asm.ClassVisitor
import groovyjarjarasm.asm.ClassWriter
import groovyjarjarasm.asm.MethodVisitor
import groovyjarjarasm.asm.Opcodes
import org.codehaus.groovy.control.MultipleCompilationErrorsException
import spock.lang.Issue

@Issue('1132')
class RawDataTest extends AbstractDSLSpec {
    private URLClassLoader artifacts

    private Class schema(String marker = '@Struct.RawData') {
        createSecondaryClass("""
            package rawdata
            import com.blackbuild.klum.ast.*
            import java.lang.annotation.*
            @Struct.RawData @Retention(RetentionPolicy.RUNTIME)
            @Target([ElementType.FIELD, ElementType.METHOD, ElementType.ANNOTATION_TYPE])
            @interface ExternalData {}
            @ExternalData @Retention(RetentionPolicy.RUNTIME)
            @Target([ElementType.FIELD, ElementType.METHOD])
            @interface Configuration {}
            @DSL class Service {
                static List<String> events = []
                $marker Map<String, Object> configuration = [initial: true]
                @Struct.Ignore Map<String, Object> received
                Map<String, String> labels
                Map<String, Object> unmarked
                @Builder.Method $marker void settings(Map<String, Object> value) {
                    events << 'settings'
                    received = value
                }
                @Builder.Method void mark(String value) { events << value }
                @Builder.Method void unmarkedSettings(Map<String, Object> value) { received = value }
            }
        """)
        artifacts = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], getClass().classLoader)
        Class.forName('rawdata.Service', false, artifacts)
    }

    def cleanup() { artifacts?.close() }

    def 'empty supplied Map replaces initializer and method invokes once; omission preserves it: #marker'() {
        given:
        def service = schema(marker)

        when:
        def absent = service.Create.FromStruct([:])
        def empty = service.Create.FromStruct([configuration: [:], settings: [:]])
        def ordinary = service.Create.With { unmarked([a: new Date()]); label 'team', 'ops' }

        then:
        absent.configuration == [initial: true]
        empty.configuration == [:]
        empty.received == [:]
        service.events == ['settings']
        ordinary.unmarked.a instanceof Date
        ordinary.labels == [team: 'ops']

        where:
        marker << ['@Struct.RawData', '@Configuration']
    }

    @Issue('1195')
    def 'binary inherited RawData admission retains the ordinary Map descriptor with assignment enabled'() {
        given:
        createSecondaryClass('''
            package rawdata
            import com.blackbuild.klum.ast.*
            @DSL class PlainParent {
                @Struct.Ignore Map<String, Object> received
                @Builder.Method @Struct.RawData
                void settings(Map<String, Object> value) { received = value }
            }
            @DSL class StrategyParent {
                @Struct.Ignore Map<String, Object> received
                @Builder.Method @Struct.RawData @Builder.Assignment(AssignmentStrategy.SKIP_NULL_OR_NEUTRAL)
                void settings(Map<String, Object> value) { received = value }
            }
        ''')
        createSecondaryClass('''
            package rawdata
            import com.blackbuild.klum.ast.DSL
            @DSL class PlainChild extends PlainParent {}
            @DSL class StrategyChild extends StrategyParent {}
        ''')
        artifacts = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], getClass().classLoader)
        def plain = artifacts.loadClass('rawdata.PlainChild')
        def optedIn = artifacts.loadClass('rawdata.StrategyChild')
        def resolver = new InputContractResolver()

        when:
        def plainContract = resolver.read(plain).entries().settings
        def strategyContract = resolver.read(optedIn).entries().settings
        def payload = [settings: [team: 'platform']]

        then:
        plainContract.role() == strategyContract.role()
        plainContract.payload() == strategyContract.payload()
        plainContract.methods()*.parameterTypes*.toList() == [[Map]]
        strategyContract.methods()*.parameterTypes*.toList() == [[Map]]
        strategyContract.dispatch().declaringClass.name == 'rawdata.StrategyParent_DSL$Builder'
        plain.Create.FromStruct(payload).received == optedIn.Create.FromStruct(payload).received
    }

    def 'copies each acyclic container occurrence and preserves literal keys and order'() {
        given:
        def service = schema()
        def shared = [list: [false, null]]
        def input = ['a.b': shared, '$ref': shared, '<<': []]

        when:
        def model = service.Create.FromStruct([configuration: input])
        shared.list << 'later'
        input.clear()

        then:
        model.configuration.keySet().toList() == ['a.b', '$ref', '<<']
        model.configuration['a.b'].list == [false, null]
        !model.configuration['a.b'].is(model.configuration['$ref'])
        !model.configuration['a.b'].list.is(model.configuration['$ref'].list)
    }

    def 'copies realistic alternating nesting without retaining source containers'() {
        given:
        def service = schema()
        def tree = [leaf: 'value']
        64.times { tree = [children: [tree]] }
        def source = tree

        when:
        def copied
        service.Create.With {
            delegate.applyStruct([configuration: tree])
            copied = delegate.getInstanceAttribute('configuration')
        }

        then:
        64.times {
            assert copied.getClass() == LinkedHashMap
            assert copied.children.getClass() == ArrayList
            assert !copied.is(source)
            assert !copied.children.is(source.children)
            copied = copied.children[0]
            source = source.children[0]
        }
        copied == [leaf: 'value']
    }

    def 'traverses a sequential List by iteration rather than indexed access'() {
        given:
        def service = schema()
        def sequential = new LinkedList<Object>() {
            @Override Object get(int index) { throw new AssertionError('indexed access to sequential List') }
        }
        1000.times { sequential.add([value: it]) }

        when:
        def copied = service.Create.FromStruct([configuration: [rows: sequential]]).configuration.rows

        then:
        copied.getClass() == ArrayList
        copied.size() == 1000
        copied.first() == [value: 0G]
        copied.last() == [value: 999G]
        !copied.first().is(sequential.peekFirst())
    }

    def 'canonicalizes only exact supported finite numeric representations'() {
        given:
        def service = schema()
        def numbers = [a: (byte) 1, b: (short) 2, c: 3, d: Long.MAX_VALUE, big: 123456789012345678901234567890G,
                       decimal: new BigDecimal('1.234567890123456789E+200'), doubleValue: 0.1d, floatValue: 0.1f,
                       negativeZero: -0.0d, tiny: Double.MIN_VALUE, huge: Double.MAX_VALUE, text: '123']

        when:
        def result = service.Create.FromStruct([configuration: numbers]).configuration

        then:
        ['a', 'b', 'c', 'd', 'big'].every { result[it].getClass() == BigInteger }
        result.big == numbers.big
        result.decimal == numbers.decimal
        result.doubleValue == new BigDecimal(0.1d)
        result.floatValue == new BigDecimal((double) 0.1f)
        result.negativeZero == BigDecimal.ZERO
        result.tiny == new BigDecimal(Double.MIN_VALUE)
        result.huge == new BigDecimal(Double.MAX_VALUE)
        result.text.getClass() == String
    }

    def 'invalid deep leaf rejects before whole-field or method effect and retains earlier operations: #member #invalid'() {
        given:
        def service = schema()
        def body = [mark: 'before']
        body[member] = [nested: [invalid]]
        body.labels = [later: 'no']

        when:
        service.Create.FromStruct(body, 'external.json')

        then:
        def failure = thrown(KlumModelException)
        failure.message.contains('/' + member + '/nested/0')
        failure.message.contains('external.json')
        service.events == ['before']

        where:
        [member, invalid] << [['configuration', 'settings'], [new Date(), String, Double.NaN, Float.POSITIVE_INFINITY, new StringBuilder('x')]].combinations()
    }

    def 'cyclic container rejects while repeated containers remain legal: #kind'() {
        given:
        def service = schema()
        def map = [:]
        def list = []
        if (kind == 'map') {
            map.self = map
        }
        if (kind == 'mutual') { map.list = list; list << map }
        def body = [mark: 'before', settings: map]
        if (kind == 'enclosing') {
            map.outer = body
        }

        when:
        service.Create.FromStruct(body)

        then:
        def failure = thrown(KlumModelException)
        failure.message.contains('cyclic container')
        failure.message.contains('/settings/')
        service.events == ['before']

        where:
        kind << ['map', 'mutual', 'enclosing']
    }

    def 'root shapes and ordinary unmarked paths retain rejection: #member #input'() {
        given:
        def service = schema()

        when:
        service.Create.FromStruct([(member): input])

        then:
        thrown(KlumModelException)

        where:
        member                 | input
        'configuration'        | null
        'configuration'        | []
        'configuration'        | '8080'
        'settings'             | false
        'settings'             | [(1): 'wrong key']
        'unmarked'             | [:]
        'unmarkedSettings'     | [:]
        'labels'               | [a: null]
    }

    def 'explicit invalid target fails compilation: #type'() {
        when:
        createClass "@DSL class Invalid { @Struct.RawData $type configuration }"

        then:
        def failure = thrown(MultipleCompilationErrorsException)
        failure.message.contains('exact Map<String, Object>')

        where:
        type << ['Map', 'Map<String, String>', 'Map<String, List<Object>>', 'Object', 'List<Object>', 'Map<String, ?>']
    }
    def 'missing or contradictory paired capability rejects before runtime use: #target #damage'() {
        given:
        schema()
        artifacts.close()
        File contract = new File(compilerConfiguration.targetDirectory, 'rawdata/Service_DSL$Builder.class')
        String targetMethod = target
        String damagedMember = damage
        def writer = new ClassWriter(0)
        new ClassReader(contract.bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, name, descriptor, signature, exceptions)) {
                    @Override AnnotationVisitor visitAnnotation(String annotation, boolean visible) {
                        def delegate = super.visitAnnotation(annotation, visible)
                        if (name != targetMethod || !annotation.contains('GeneratedInput$')) {
                            return delegate
                        }
                        new AnnotationVisitor(Opcodes.ASM9, delegate) {
                            @Override void visit(String member, Object value) {
                                if (member == damagedMember) {
                                    return
                                }
                                super.visit(member, value)
                            }
                        }
                    }
                }
            }
        }, 0)
        contract.bytes = writer.toByteArray()
        artifacts = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], getClass().classLoader)

        when:
        new InputContractResolver().read(Class.forName('rawdata.Service', false, artifacts))

        then:
        def failure = thrown(KlumModelException)
        failure.message.contains('recompile')
        failure.message.contains('rawdata.Service')

        where:
        target             | damage
        'getConfiguration' | 'rawData'
        'getConfiguration' | 'role'
        'settings'         | 'rawData'
        'settings'         | 'role'
    }

    def 'RawData does not grant a missing or ineligible Builder projection: #declaration'() {
        when:
        createClass "@DSL class Invalid { @Struct.RawData $declaration }"

        then:
        def failure = thrown(MultipleCompilationErrorsException)
        failure.message.contains('one-payload @Builder.Method') || failure.message.contains('Builder-only methods must not be private')

        where:
        declaration << ['void configure(Map<String, Object> value) {}',
                        '@Builder.Method private void configure(Map<String, Object> value) {}',
                        '@Builder.Method static void configure(Map<String, Object> value) {}',
                        '@Builder.Method void configure(List<Object> value) {}']
    }

}
