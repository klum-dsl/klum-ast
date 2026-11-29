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
import org.codehaus.groovy.control.CompilationUnit
import org.codehaus.groovy.control.CompilerConfiguration
import org.codehaus.groovy.control.MultipleCompilationErrorsException
import spock.lang.Issue

@Issue('1132')
class RawDataQualificationTest extends AbstractDSLSpec {

    private URLClassLoader artifacts

    def cleanup() { artifacts?.close() }

    def 'RawData preserves whole-value replacement through active Builder Template and copy entry points'() {
        given:
        createClass '''
            package rawqualification
            import com.blackbuild.klum.ast.*
            @DSL class Service {
                static List<String> events = []
                @Struct.RawData Map<String, Object> configuration = [initial: true]
                @Struct.RawData @Builder.Method void settings(Map<String, Object> value) {
                    events << 'settings'
                    configuration = value
                }
                @PostCreate void created() { events << 'create' }
                @PostApply void applied() { events << 'apply' }
                @PostTree void tree() { events << 'tree' }
            }
        '''
        artifacts = binaries()
        def service = Class.forName('rawqualification.Service', false, artifacts)
        def initialConfiguration
        def activeFirst
        def activeAfterOmission
        def activeAfterEmpty
        def activeEvents

        when:
        def active = service.Create.With {
            initialConfiguration = delegate.getInstanceAttribute('configuration')
            delegate.applyStruct([configuration: [first: true]], 'first.json')
            activeFirst = delegate.getInstanceAttribute('configuration')
            delegate.applyStruct([:], 'omitted.json')
            activeAfterOmission = delegate.getInstanceAttribute('configuration')
            delegate.applyStruct([settings: [:]], 'empty.json')
            activeAfterEmpty = delegate.getInstanceAttribute('configuration')
        }
        activeEvents = service.events.toList()
        service.events.clear()
        def template = service.Create.Template.FromStruct([configuration: [template: [enabled: false]]], 'template.json')
        def recipients = []
        service.Template.With(template) {
            recipients << service.Create.One()
            recipients << service.Create.One()
        }
        def donor = service.Create.FromStruct([configuration: [donor: [value: 3]]])
        def copy = service.Create.With { copyFrom donor }

        then:
        active.configuration == [:]
        initialConfiguration == [initial: true]
        activeFirst == [first: true]
        !activeFirst.is(initialConfiguration)
        activeAfterOmission.is(activeFirst)
        activeAfterEmpty == [:]
        !activeAfterEmpty.is(activeAfterOmission)
        activeEvents == ['create', 'apply', 'apply', 'settings', 'apply', 'apply', 'tree']
        recipients*.configuration == [[template: [enabled: false]], [template: [enabled: false]]]
        !recipients[0].configuration.is(recipients[1].configuration)
        !recipients[0].configuration.template.is(recipients[1].configuration.template)
        !recipients[0].configuration.is(template.configuration)
        !recipients[0].configuration.template.is(template.configuration.template)
        !recipients[1].configuration.is(template.configuration)
        !recipients[1].configuration.template.is(template.configuration.template)
        copy.configuration == donor.configuration
        !copy.configuration.is(donor.configuration)
        !copy.configuration.donor.is(donor.configuration.donor)

    }

    def 'composed RawData survives separately compiled inheritance and uses effective naming'() {
        given:
        def parentDirectory = tempFolder.newFolder('raw-data-parent')
        def configuration = new CompilerConfiguration(compilerConfiguration)
        configuration.targetDirectory = parentDirectory
        def parentLoader = new GroovyClassLoader(getClass().classLoader, configuration)
        def parent = new CompilationUnit(configuration, null, parentLoader)
        parent.addSource('RawBase.groovy', '''
            package inheritedraw
            import com.blackbuild.klum.ast.*
            import java.lang.annotation.*
            @Struct.RawData
            @Retention(RetentionPolicy.RUNTIME)
            @Target([ElementType.FIELD, ElementType.METHOD, ElementType.ANNOTATION_TYPE])
            @interface RawValue {}
            @RawValue
            @Retention(RetentionPolicy.RUNTIME)
            @Target([ElementType.FIELD, ElementType.METHOD])
            @interface ExternalValue {}
            @DSL abstract class RawBase {
                @ExternalValue Map<String, Object> configuration = [base: true]
                @Struct.Ignore Map<String, Object> inheritedReceived
                @Struct.Ignore Map<String, Object> methodReceived
                @ExternalValue @Builder.Method void inheritedExternal(Map<String, Object> value) { inheritedReceived = value }
                @ExternalValue @Builder.Method void setExternal(Map<String, Object> value) { methodReceived = value }
            }
        ''')
        parent.compile()
        loader.addClasspath(parentDirectory.absolutePath)
        def child = new CompilationUnit(compilerConfiguration, null, loader)
        child.addSource('RawService.groovy', '''
            package inheritedraw
            import com.blackbuild.klum.ast.*
            @DSL @Struct.Naming(Struct.Naming.Profile.KEBAB_CASE)
            class RawService extends RawBase {
                String displayName
            }
        ''')
        child.compile()
        artifacts = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL(),
                parentDirectory.toURI().toURL()] as URL[], getClass().classLoader)
        def service = Class.forName('inheritedraw.RawService', false, artifacts)

        when:
        def contract = new InputContractResolver().read(service)
        def model = service.Create.FromStruct(['configuration': [from: 'field'], 'inherited-external': [from: 'parent'],
                                               'set-external': [from: 'method'],
                                               'display-name': 'visible'])

        then:
        contract.entries().keySet() == ['configuration', 'display-name', 'inherited-external', 'set-external'] as Set
        contract.entries().configuration.source() == 'inheritedraw.RawBase#configuration'
        contract.entries().get('inherited-external').source().contains('RawBase#inheritedExternal')
        contract.entries().get('set-external').source().contains('RawBase#setExternal')
        model.configuration == [from: 'field']
        model.inheritedReceived == [from: 'parent']
        model.methodReceived == [from: 'method']
        model.displayName == 'visible'

        cleanup:
        artifacts?.close()
        parentLoader?.close()
    }

    def 'RawData rejects nonexact excluded colliding and inaccessible declarations: #declaration'() {
        when:
        createClass("""
            @DSL class Service {
                $declaration
            }
        """)

        then:
        def failure = thrown(MultipleCompilationErrorsException)
        failure.message.contains('RawData')

        where:
        declaration << [
                '@Struct.RawData transient Map<String, Object> configuration',
                '@Struct.RawData @Builder.Method void configure(Map<String, Object> value, String second) {}',
                '@Struct.RawData @Builder.Method void configure(Map<String, Object>... value) {}',
                '@Struct.RawData @Builder.Method void configure(Object value) {}'
        ]
    }

    def 'RawData marker does not override an ignored field admission'() {
        given:
        createClass '''
            import com.blackbuild.klum.ast.*
            @DSL class Service {
                @Struct.RawData @Struct.Ignore Map<String, Object> configuration
            }
        '''
        artifacts = binaries()
        def service = Class.forName('Service', false, artifacts)

        when:
        service.Create.FromStruct([configuration: [outside: true]])

        then:
        def failure = thrown(KlumModelException)
        failure.message.contains('configuration')
    }

    def 'RawData resolves inherited overrides with their exact child name and admission intent'() {
        given:
        createClass '''
            package rawcollision
            import com.blackbuild.klum.ast.*
            @DSL class Base {
                @Struct.Ignore String route
                @Struct.RawData @Builder.Method void configuration(Map<String, Object> value) { route = 'base' }
            }
            @DSL class RenamedService extends Base {
                @Override @Struct.RawData @Struct.Name('child-configuration') @Builder.Method
                void configuration(Map<String, Object> value) { route = 'child' }
            }
            @DSL class ExcludedService extends Base {
                @Override @Struct.Ignore @Builder.Method void configuration(Map<String, Object> value) { route = 'excluded' }
            }
        '''
        artifacts = binaries()
        def renamed = Class.forName('rawcollision.RenamedService', false, artifacts)
        def excluded = Class.forName('rawcollision.ExcludedService', false, artifacts)

        when:
        def renamedContract = new InputContractResolver().read(renamed)
        def model = renamed.Create.FromStruct(['child-configuration': [:]])

        then:
        renamedContract.entries().keySet() == ['child-configuration'] as Set
        renamedContract.entries()['child-configuration'].source().contains('rawcollision.RenamedService#configuration')
        model.route == 'child'

        when:
        renamed.Create.FromStruct([configuration: [:]], 'obsolete-name.json')

        then:
        def failure = thrown(KlumModelException)
        failure.message.contains('configuration')

        when:
        def excludedContract = new InputContractResolver().read(excluded)
        excluded.Create.FromStruct([configuration: [:]], 'excluded-name.json')

        then:
        excludedContract.entries().isEmpty()
        thrown(KlumModelException)
    }

    private URLClassLoader binaries() {
        new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], getClass().classLoader)
    }
}
