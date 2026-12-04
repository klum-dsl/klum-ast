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
import com.blackbuild.klum.ast.runtime.KlumSchemaException
import com.blackbuild.klum.ast.runtime.internal.layer3.KlumVisitorException
import com.blackbuild.klum.ast.runtime.validation.KlumValidationException
import org.codehaus.groovy.control.MultipleCompilationErrorsException
import spock.lang.Issue
import spock.lang.See
import spock.lang.Tag

@Issue("1107")
@Tag("documentary")
class OwningFixedDefaultsDocumentaryTest extends AbstractDSLSpec {
    @See("https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Default-Values.md#fixed-values-on-an-owning-field")
    def "owning fields specialize the same child independently across creation routes"() {
        given:
        compileSchema()
        def binaries = binaries()
        def deployment = binaries.loadClass('owningfixed.Deployment')

        when:
        def imported = deployment.Create.FromStruct([
                one: ['replica-count': 9], two: ['replica-count': 9], free: ['replica-count': 9],
                nodes: [first: ['replica-count': 9]], cohort: [['replica-count': 9, name: 'first']]
        ])
        def authored = deployment.Create.With {
            one { replicas 9 }
            two { applyStruct(['replica-count': 9]) }
            free { replicas 9 }
        }

        then:
        [imported, authored].every { model ->
            [model.one.replicas, model.two.replicas, model.free.replicas] == [1, 2, 9] &&
                    [model.one.workers, model.two.workers, model.free.workers] == [2, 4, 18]
        }
        [imported.one, imported.two, imported.nodes.first, imported.cohort.first()].every {
            KlumObjectSupport.of(it).validation.result.issues*.level == [Validate.Level.WARNING]
        }
        imported.nodes.first.replicas == 3
        imported.cohort.first().replicas == 4
        KlumObjectSupport.of(imported.free).validation.result.issues.empty
        deployment.Create.FromStruct([:]).one == null
        binaries.loadClass('owningfixed.Service').Create.FromStruct([name: 'root', 'replica-count': 9]).replicas == 9

        cleanup:
        binaries?.close()
    }

    def "completed validation rejects a later mutation at the fixed placement only"() {
        given:
        compileSchema()
        def binaries = binaries()
        def deployment = binaries.loadClass('owningfixed.Deployment')

        when:
        deployment.Create.FromStruct([one: [mutate: true]])

        then:
        def failure = thrown(KlumValidationException)
        failure.message.contains("Completed value differs from the fixed value for 'replicas'")
        failure.message.contains('owningfixed.Placements#one')

        cleanup:
        binaries?.close()
    }

    def "conflicting class and placement values identify both declarations"() {
        given:
        compileSchema()
        def binaries = binaries()

        when:
        binaries.loadClass('owningfixed.Conflict').Create.With { service {} }

        then:
        def failure = thrown(KlumVisitorException)
        failure.cause instanceof KlumSchemaException
        failure.cause.message.contains('owningfixed.ClassFixed')
        failure.cause.message.contains('owningfixed.Conflict#service')

        cleanup:
        binaries?.close()
    }

    def "an optional link applies the placement policy only to an owned child"() {
        given:
        compileSchema()
        def binaries = binaries()
        def placement = binaries.loadClass('owningfixed.OptionalPlacement')
        def external = binaries.loadClass('owningfixed.LinkedService').Create.With { replicas 9 }

        expect:
        placement.Create.With { service { replicas 9 } }.service.replicas == 1
        def linked = placement.Create.With { service external }.service
        linked.is(external)
        linked.replicas == 9

        cleanup:
        binaries?.close()
    }

    def "rejects a fixed value at an aggregation-only placement"() {
        given:
        compileSchema()

        when:
        createClass '''
            package owningfixed
            @DSL class Invalid {
                @Field(FieldType.LINK) @FixedReplicas(replicas = 1) Service service
            }
        '''

        then:
        def failure = thrown(MultipleCompilationErrorsException)
        failure.message.contains('Fixed defaults require an owning field with a concrete DSL child type')
    }

    private void compileSchema() {
        createSecondaryClass '''
            package owningfixed
            import com.blackbuild.klum.ast.layer3.DefaultValues
            import java.lang.annotation.*
            @Retention(RetentionPolicy.RUNTIME) @Target([ElementType.TYPE, ElementType.FIELD])
            @DefaultValues(fixed = true)
            @interface FixedReplicas { int replicas() }
        '''
        createSecondaryClass '''
            package owningfixed
            @DSL class Settings {
                @Key String name
                @Struct.Name('replica-count') Integer replicas
                @Default(code = { replicas * 2 }) Integer workers
                boolean mutate
                @PostTree void update() { if (mutate) replicas = 9 }
            }
            @DSL class Service extends Settings {}
            @DSL @FixedReplicas(replicas = 1) class ClassFixed { Integer replicas }
            @DSL class Placements {
                @Field(key = Field.FieldName) @FixedReplicas(replicas = 1) Service one
                @Field(key = Field.FieldName) @FixedReplicas(replicas = 2) Service two
                @Field(key = Field.FieldName) Service free
                @FixedReplicas(replicas = 3) Map<String, Service> nodes
                @FixedReplicas(replicas = 4) List<Service> cohort
            }
            @DSL class Deployment extends Placements {}
            @DSL class Conflict { @FixedReplicas(replicas = 2) ClassFixed service }
            @DSL class LinkedService { Integer replicas }
            @DSL class OptionalPlacement {
                @Field(FieldType.OPTIONAL_LINK) @FixedReplicas(replicas = 1) LinkedService service
            }
        '''
    }

    private URLClassLoader binaries() {
        new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], oldLoader)
    }
}
