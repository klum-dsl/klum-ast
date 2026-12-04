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
class FixedDefaultsDocumentaryTest extends AbstractDSLSpec {
    @See("https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Default-Values.md#fixed-values")
    def "uses a fixed inherited value and records replacement warnings"() {
        given:
        compileDomains()
        createSecondaryClass """
            package fixeddefaults
            @DSL @FixedReplicas class OrderApplication extends Application {}
            @DSL @FixedReplicas class MatchingDefaults extends OrderApplication {}
            @DSL @OrdinaryReplicas(replicas = 4) @FixedReplicas class CompetingDefault extends Application {}
            @DSL class Sibling extends Application {}
        """
        def binaries = binaries()
        def order = binaries.loadClass('fixeddefaults.OrderApplication')
        def ordinary = binaries.loadClass('fixeddefaults.CompetingDefault')

        expect:
        order.Create.FromStruct([:]).replicas == 1
        issues(order.Create.FromStruct(['replica-count': 1])).empty
        issues(ordinary.Create.With {}).empty
        binaries.loadClass('fixeddefaults.MatchingDefaults').Create.With {}.replicas == 1
        binaries.loadClass('fixeddefaults.Sibling').Create.FromStruct(['replica-count': 2]).replicas == 2

        when:
        def normalized = [
            order.Create.With { replicas 2 },
            order.Create.FromStruct(['replica-count': 2]),
            order.Create.With { applyStruct(['replica-count': 2]) },
            ordinary.Create.With { replicas 4 }
        ]

        then:
        normalized.every { it.replicas == 1 }
        normalized.every { issues(it)*.level == [Validate.Level.WARNING] }
        normalized.every { issues(it)*.member == ['replicas'] }

        cleanup:
        binaries?.close()
    }

    def "field defaults and Default callbacks observe the authoritative fixed value"() {
        given:
        compileDomains()
        createSecondaryClass """
            package fixeddefaults
            @DSL @FixedReplicas class Derived extends Application {
                @Default(code = { replicas * 2 }) Integer workers
                Integer observed
                @Default void observe() { observed = replicas }
            }
        """
        def binaries = binaries()

        when:
        def model = binaries.loadClass('fixeddefaults.Derived').Create.FromStruct(['replica-count': 3])

        then:
        model.replicas == 1
        model.workers == 2
        model.observed == 1
        issues(model)*.level == [Validate.Level.WARNING]

        cleanup:
        binaries?.close()
    }

    def "ordinary fallbacks leave a fixed zero available to derived defaults"() {
        given:
        compileDomains()
        createClass """
            package fixeddefaults
            @DSL @FixedReplicas(replicas = 0) @OrdinaryReplicas(replicas = 4)
            class FixedZero {
                @Default(code = { 7 }) Integer replicas
                @Default(code = { replicas + 1 }) Integer workers
            }
        """

        when:
        def model = clazz.Create.With {}

        then:
        model.replicas == 0
        model.workers == 1
        issues(model).empty
    }

    def "a Default callback that overwrites a fixed value fails validation"() {
        given:
        compileDomains()
        createClass """
            package fixeddefaults
            @DSL @FixedReplicas class Mutation extends Application {
                @Default void mutate() { replicas = 3 }
            }
        """

        when:
        clazz.Create.With {}

        then:
        def failure = thrown(KlumValidationException)
        failure.message.contains("Completed value differs from the fixed value for 'replicas'")
    }

    def "a later mutation to a fixed value is a completed Model validation error"() {
        given:
        compileDomains()
        createSecondaryClass """
            package fixeddefaults
            @DSL @FixedReplicas class LateMutation extends Application {
                @PostTree void changeReplicas() { replicas = 3 }
            }
        """
        def binaries = binaries()

        when:
        binaries.loadClass('fixeddefaults.LateMutation').Create.FromStruct([:])

        then:
        def failure = thrown(KlumValidationException)
        failure.message.contains("Completed value differs from the fixed value for 'replicas' from @fixeddefaults.FixedReplicas")

        cleanup:
        binaries?.close()
    }

    def "conflicting fixed declarations report both origins"() {
        given:
        compileDomains()
        createClass """
            package fixeddefaults
            @DSL @FixedReplicas class OrderApplication extends Application {}
            @DSL @FixedReplicas(replicas = 2) class Different extends OrderApplication {}
        """

        when:
        getClass('Different').Create.With {}

        then:
        def visitor = thrown(KlumVisitorException)
        assert visitor.cause instanceof KlumSchemaException
        def failure = visitor.cause
        failure.message.contains("Conflicting fixed values for 'replicas'")
        failure.message.contains('fixeddefaults.OrderApplication')
        failure.message.contains('fixeddefaults.Different')
    }

    def "a descendant static field does not change the inherited fixed instance field"() {
        given:
        compileDomains()
        createSecondaryClass '''
            package fixeddefaults
            @DSL @FixedReplicas class OrderApplication extends Application {}
        '''
        createSecondaryClass '''
            package fixeddefaults
            @DSL class StaticShadow extends OrderApplication {
                private static Integer replicas = 9
                static Integer staticValue() { replicas }
            }
        '''
        def binaries = binaries()
        def schema = binaries.loadClass('fixeddefaults.StaticShadow')

        when:
        def model = schema.Create.FromStruct(['replica-count': 2])

        then:
        model.getReplicas() == 1
        schema.staticValue() == 9
        issues(model)*.level == [Validate.Level.WARNING]

        cleanup:
        binaries?.close()
    }

    def "rejects a fixed default annotation member that matches no stored field"() {
        given:
        compileDomains()

        when:
        createClass """
            package fixeddefaults
            @DSL @FixedReplicas class Misconfigured { Integer repilcas }
        """

        then:
        def failure = thrown(MultipleCompilationErrorsException)
        failure.message.contains('Fixed default @fixeddefaults.FixedReplicas.replicas must target a stored scalar Model field of the same type')
    }

    def "rejects a fixed default on a field requiring raw Struct input through a domain annotation"() {
        given:
        compileDomains()

        when:
        createClass """
            package fixeddefaults
            import java.lang.annotation.*
            @Struct.Required
            @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.FIELD)
            @interface ExplicitReplicaCount {}
            @DSL @FixedReplicas class Misconfigured { @ExplicitReplicaCount Integer replicas }
        """

        then:
        def failure = thrown(MultipleCompilationErrorsException)
        failure.message.contains("Fixed field 'replicas' cannot also require raw Struct input")
    }

    def "rejects a package-private fixed default domain annotation"() {
        given:
        createSecondaryClass '''
            package fixeddefaults
            import com.blackbuild.klum.ast.layer3.DefaultValues
            import groovy.transform.PackageScope
            import java.lang.annotation.*
            @PackageScope
            @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE)
            @DefaultValues(fixed = true)
            @interface NonPublicFixed { int replicas() default 1 }
        '''

        when:
        createClass '''
            package fixeddefaults
            @DSL @NonPublicFixed class Application { Integer replicas }
        '''

        then:
        def failure = thrown(MultipleCompilationErrorsException)
        failure.message.contains('Fixed default annotation @fixeddefaults.NonPublicFixed must be public')
    }

    def "concise fixed defaults bind to primitive storage and preserve replacement warning policy"() {
        given:
        createSecondaryClass '''
            package fixeddefaults
            import com.blackbuild.klum.ast.layer3.DefaultValues
            import java.lang.annotation.*
            @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE)
            @DefaultValues(fixed = true, valueTarget = 'replicas')
            @interface ReplicaLimit { int value() default 1 }
        '''
        createClass '''
            package fixeddefaults
            @DSL @ReplicaLimit
            class PrimitiveApplication { int replicas }
        '''

        when:
        def absent = clazz.Create.With {}
        def initial = clazz.Create.With { replicas 0 }
        def assigned = clazz.Create.With { replicas 3 }

        then:
        [absent, initial, assigned]*.replicas == [1, 1, 1]
        issues(absent).empty
        issues(initial).empty
        issues(assigned)*.level == [Validate.Level.WARNING]
        issues(assigned)*.member == ['replicas']
    }

    def "fixed string and enum values coexist with owner-provided defaults"() {
        given:
        createSecondaryClass '''
            package fixeddefaults
            import com.blackbuild.klum.ast.layer3.DefaultValues
            import java.lang.annotation.*
            enum Mode { SAFE, FAST }
            @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE)
            @DefaultValues(fixed = true)
            @interface ReleasePolicy { String channel(); Mode mode() }
        '''
        createSecondaryClass '''
            package fixeddefaults
            interface ReleaseDefaults { String getChannel(); String getRepository() }
            @DSL class Product implements ReleaseDefaults {
                String channel
                String repository
                Release release
            }
            @DSL @OwnerProvidedDefaults(ReleaseDefaults)
            @ReleasePolicy(channel = '', mode = Mode.SAFE)
            class Release implements ReleaseDefaults {
                @Owner Product product
                String channel
                String repository
                Mode mode
            }
        '''

        and:
        def fast = getClass('Mode').FAST

        when:
        def release = getClass('Product').Create.With {
            channel 'owner-channel'
            repository 'owner-repository'
            release { mode fast }
        }.release

        then:
        release.channel == ''
        release.mode.name() == 'SAFE'
        release.repository == 'owner-repository'
        issues(release)*.member == ['mode']
    }

    def "rejects a fixed domain with #reason"() {
        given:
        createSecondaryClass """
            package fixeddefaults
            import com.blackbuild.klum.ast.layer3.DefaultValues
            import java.lang.annotation.*
            @Retention(RetentionPolicy.$retention) @Target(ElementType.TYPE)
            @DefaultValues(fixed = true, ignoreUnknownFields = $ignoreUnknown)
            @interface Policy { String channel() default 'stable' }
        """

        when:
        createClass """
            package fixeddefaults
            @DSL @Policy class Application { $field }
        """

        then:
        def failure = thrown(MultipleCompilationErrorsException)
        failure.message.contains(diagnostic)

        where:
        reason                     | retention | ignoreUnknown | field                                      | diagnostic
        'class retention'          | 'CLASS'   | false         | 'String channel'                           | 'must have runtime retention'
        'ignored unknown members'  | 'RUNTIME' | true          | 'String channel'                           | 'must resolve every member to a stored Model field'
        'a construction key'       | 'RUNTIME' | false         | '@Key String channel'                      | 'must target a stored scalar Model field of the same type'
        'a construction-only field'| 'RUNTIME' | false         | '@Field(FieldType.BUILDER) String channel' | 'must target a stored scalar Model field of the same type'
        'a mismatched scalar'       | 'RUNTIME' | false         | 'Integer channel'                          | 'must target a stored scalar Model field of the same type'
    }

    private void compileDomains() {
        createSecondaryClass """
            package fixeddefaults
            import com.blackbuild.klum.ast.layer3.DefaultValues
            import java.lang.annotation.*
            @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE)
            @DefaultValues(fixed = true)
            @interface FixedReplicas { int replicas() default 1 }
            @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE)
            @DefaultValues
            @interface OrdinaryReplicas { int replicas() }
        """
        createSecondaryClass """
            package fixeddefaults
            @DSL class Application {
                @Struct.Name('replica-count') Integer replicas
            }
        """
    }

    private URLClassLoader binaries() {
        new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], oldLoader)
    }

    private static Collection issues(Object model) {
        KlumObjectSupport.of(model).validation.result.issues
    }
}
