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

import com.blackbuild.klum.ast.runtime.KlumModelException
import com.blackbuild.klum.ast.runtime.KlumObjectSupport
import groovy.transform.NamedParams
import org.codehaus.groovy.control.MultipleCompilationErrorsException
import spock.lang.Issue
import spock.lang.See
import spock.lang.Tag

import java.util.concurrent.Callable
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

@Issue('1111')
class EnumFieldMetadataTest extends AbstractDSLSpec {

    @Tag('documentary')
    @See('https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Advanced-Techniques.md#enum-field-metadata')
    def 'records an explicit origin independently of field values'() {
        given:
        createServicePlan()
        def origin = Origin

        when:
        def servicePlan = ServicePlan.Create.With {
            note(null)
            labels([tier: 'backend'])
            labels$(origin.MANUAL)
            metadata(['payload'])
            metadata$(origin.IMPORTED)
        }
        def metadata = KlumObjectSupport.of(servicePlan).getMetadata()

        then:
        servicePlan.note == null
        servicePlan.labels == [tier: 'backend']
        servicePlan.metadata == ['payload']
        metadata.of('note', Origin).orElseThrow() == Origin.UNSPECIFIED
        metadata.of('labels', Origin).orElseThrow() == Origin.MANUAL
        metadata.of('metadata', Origin).orElseThrow() == Origin.IMPORTED
        metadata.of('unknown', Origin).empty
    }

    @Tag('documentary')
    @See('https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Advanced-Techniques.md#copying-enum-field-metadata')
    def 'copies the effective origin when a field is always replaced'() {
        given:
        createServicePlan()
        def origin = Origin
        def donor = ServicePlan.Create.With {
            labels([tier: 'backend'])
        }

        when:
        def copy = ServicePlan.Create.With {
            labels([tier: 'backend'])
            labels$(origin.MANUAL)
            copyFrom donor
        }

        then:
        copy.labels == [tier: 'backend']
        KlumObjectSupport.of(copy).metadata.of('labels', origin).orElseThrow() == origin.IMPORTED
    }

    def 'a null scalar and empty containers replace their markers but null containers skip'() {
        given:
        createServicePlan()
        def origin = Origin
        def emptyDonor = ServicePlan.Create.With {
            note$(origin.MANUAL)
            labels$(origin.MANUAL)
            metadata$(origin.IMPORTED)
        }
        def nullDonor = ServicePlan.Create.With {
            labels = null
            metadata = null
            labels$(origin.UNSPECIFIED)
            metadata$(origin.MANUAL)
        }

        when:
        def emptied = ServicePlan.Create.With {
            note('existing')
            labels([tier: 'backend'])
            metadata(['existing'])
            copyFrom emptyDonor
        }
        def skipped = ServicePlan.Create.With {
            labels([tier: 'backend'])
            metadata(['existing'])
            labels$(origin.MANUAL)
            metadata$(origin.IMPORTED)
            copyFrom nullDonor
        }

        then:
        emptied.note == null
        emptied.labels == [:]
        emptied.metadata == []
        def transferred = KlumObjectSupport.of(emptied).metadata
        transferred.of('note', origin).orElseThrow() == origin.MANUAL
        transferred.of('labels', origin).orElseThrow() == origin.MANUAL
        transferred.of('metadata', origin).orElseThrow() == origin.IMPORTED

        and:
        skipped.labels == [tier: 'backend']
        skipped.metadata == ['existing']
        def retained = KlumObjectSupport.of(skipped).metadata
        retained.of('labels', origin).orElseThrow() == origin.MANUAL
        retained.of('metadata', origin).orElseThrow() == origin.IMPORTED
    }

    def 'other strategies retain recipient metadata and later writes leave the donor unchanged'() {
        given:
        createServicePlan()
        def origin = Origin
        def donor = ServicePlan.Create.With {
            note('same')
            note$(origin.IMPORTED)
            description('from donor')
            description$(origin.IMPORTED)
            metadata(['donor item'])
            metadata$(origin.IMPORTED)
        }

        when:
        def copied = ServicePlan.Create.With {
            note('same')
            note$(origin.MANUAL)
            description$(origin.MANUAL)
            copyFrom donor
        }
        def edited = ServicePlan.Create.With {
            copyFrom donor
            note$(origin.MANUAL)
            metadata(['recipient item'])
            metadata$(origin.UNSPECIFIED)
        }

        then:
        copied.note == 'same'
        copied.description == 'from donor'
        def copiedMetadata = KlumObjectSupport.of(copied).metadata
        copiedMetadata.of('note', origin).orElseThrow() == origin.IMPORTED
        copiedMetadata.of('description', origin).orElseThrow() == origin.MANUAL

        and:
        edited.metadata == ['donor item', 'recipient item']
        donor.metadata == ['donor item']
        def editedMetadata = KlumObjectSupport.of(edited).metadata
        editedMetadata.of('note', origin).orElseThrow() == origin.MANUAL
        editedMetadata.of('metadata', origin).orElseThrow() == origin.UNSPECIFIED
        def original = KlumObjectSupport.of(donor).metadata
        original.of('note', origin).orElseThrow() == origin.IMPORTED
        original.of('metadata', origin).orElseThrow() == origin.IMPORTED
    }

    def 'a different Schema, Template or Map can replace values while the marker stays local'() {
        given:
        createServicePlan()
        def origin = Origin
        def otherSchema = OtherPlan.Create.With {
            note('other Schema')
            note$(origin.IMPORTED)
        }
        def model = ServicePlan.Create.With {
            note('completed Model')
            note$(origin.IMPORTED)
        }
        def template = ServicePlan.Create.Template.With { note('Template') }

        when:
        def copies = [otherSchema, template, [note: 'Map']].collect { donor ->
            ServicePlan.Create.With {
                note$(origin.MANUAL)
                copyFrom donor
            }
        }
        def templateCopy = ServicePlan.Create.Template.With { copyFrom model }
        def fromTemplate = ServicePlan.Create.With { copyFrom templateCopy }

        then:
        copies*.note == ['other Schema', 'Template', 'Map']
        copies.every { KlumObjectSupport.of(it).metadata.of('note', origin).orElseThrow() == origin.MANUAL }
        fromTemplate.note == 'completed Model'
        KlumObjectSupport.of(fromTemplate).metadata.of('note', origin).orElseThrow() == origin.UNSPECIFIED
    }

    def 'a failed field replacement keeps the recipient marker'() {
        given:
        createServicePlan()
        def origin = Origin
        def donor = ServicePlan.Create.With {
            metadata = [123]
            metadata$(origin.IMPORTED)
        }
        KlumModelException rejection

        when:
        def copy = ServicePlan.Create.With {
            metadata(['existing'])
            metadata$(origin.MANUAL)
            try {
                copyFrom donor
            } catch (KlumModelException failure) {
                rejection = failure
            }
        }

        then:
        rejection?.message?.contains('is not of expected type class java.lang.String')
        KlumObjectSupport.of(copy).metadata.of('metadata', origin).orElseThrow() == origin.MANUAL
    }

    private void createServicePlan() {
        createClass '''
            import com.blackbuild.klum.ast.copy.Overwrite
            import com.blackbuild.klum.ast.copy.OverwriteStrategy

            @DSL
            @Overwrite(
                singles = @Overwrite.Single(OverwriteStrategy.Single.ALWAYS_REPLACE),
                maps = @Overwrite.Map(OverwriteStrategy.Map.ALWAYS_REPLACE),
                collections = @Overwrite.Collection(OverwriteStrategy.Collection.ALWAYS_REPLACE)
            )
            class ServicePlan {
                @WithOrigin String note
                @WithOrigin(Origin.IMPORTED) Map<String, String> labels
                @WithOrigin List<String> metadata
                @Overwrite.Single(OverwriteStrategy.Single.REPLACE)
                @WithOrigin String description
            }

            @DSL class OtherPlan {
                @WithOrigin String note
            }

            enum Origin { MANUAL, UNSPECIFIED, IMPORTED }

            @FieldMetadata(Origin)
            @interface WithOrigin {
                Origin value() default Origin.UNSPECIFIED
            }
        '''
    }

    def 'a failed null write retains the last override and writing the default restores it'() {
        given:
        createClass '''
            @DSL class ServicePlan {
                @WithOrigin(Origin.IMPORTED) Map<String, String> labels
            }
            enum Origin { MANUAL, UNSPECIFIED, IMPORTED }
            @FieldMetadata(Origin)
            @interface WithOrigin {
                Origin value() default Origin.UNSPECIFIED
            }
        '''
        def origin = Origin
        KlumModelException rejection

        when:
        def overridden = ServicePlan.Create.With {
            labels$(origin.MANUAL)
            labels = null
            try {
                labels$(null)
            } catch (KlumModelException exception) {
                rejection = exception
            }
        }
        def reset = ServicePlan.Create.With {
            labels$(origin.MANUAL)
            labels$(origin.IMPORTED)
        }

        then:
        rejection.message.contains('non-null enum value: labels')
        overridden.labels == null
        KlumObjectSupport.of(overridden).metadata.of('labels', origin).orElseThrow() == origin.MANUAL
        KlumObjectSupport.of(reset).metadata.of('labels', origin).orElseThrow() == origin.IMPORTED

        when: 'even recording the declaration default on a Template is rejected'
        ServicePlan.Create.Template.With {
            labels$(origin.IMPORTED)
        }

        then:
        def failure = thrown(KlumModelException)
        failure.message.contains('Cannot write field metadata on a Template Builder: labels')
    }

    def 'an existing #kind one-argument form owns the suffix name'() {
        when:
        createClass """
            @DSL class ServicePlan ${parent ? 'extends Parent' : ''} {
                @WithOrigin String note
                ${operation}
            }
            ${parent}
            enum Origin { UNSPECIFIED }
            @FieldMetadata(Origin)
            @interface WithOrigin {
                Origin value() default Origin.UNSPECIFIED
            }
        """

        then:
        def failure = thrown(MultipleCompilationErrorsException)
        failure.message.contains("Cannot generate field metadata operation 'note\$' for field 'note'")
        failure.message.contains('can be called with one argument')

        where:
        kind        | operation                                                                  | parent
        'direct'    | '@Builder.Method void note$(String value) {}'                               | ''
        'defaulted' | '@Builder.Method void note$(String value, boolean flag = false) {}'         | ''
        'varargs'   | '@Builder.Method void note$(String first, String... rest) {}'               | ''
        'generated' | 'String note$'                                                              | ''
        'inherited' | ''                                                                          | '@DSL class Parent { @Builder.Method void note$(String value) {} }'
    }

    def 'requires an exact typed annotation default even on an overridden field'() {
        when:
        createClass """
            @DSL class ServicePlan {
                @WithOrigin(Origin.IMPORTED) String note
            }
            enum Origin { UNSPECIFIED, IMPORTED }
            @FieldMetadata(Origin)
            @interface WithOrigin {
                ${member}
            }
        """

        then:
        def failure = thrown(MultipleCompilationErrorsException)
        failure.message.contains('must declare Origin value() with an explicit enum default')

        where:
        member << ['Origin value()', 'String value() default "invalid"']
    }

    def 'rejects metadata on fields outside the supported declaration scope'() {
        when:
        createClass """
            @DSL class ServicePlan {
                ${field}
            }
            @DSL class Relationship { String name }
            enum Origin { UNSPECIFIED }
            @FieldMetadata(Origin)
            @interface WithOrigin {
                Origin value() default Origin.UNSPECIFIED
            }
            @FieldMetadata(Origin)
            @interface AnotherOrigin {
                Origin value() default Origin.UNSPECIFIED
            }
        """

        then:
        def failure = thrown(MultipleCompilationErrorsException)
        failure.message.contains(reason)

        where:
        field                                            | reason
        '@WithOrigin @Field(FieldType.BUILDER) String f'  | 'requires an ordinary scalar, List or Map field'
        '@WithOrigin Relationship f'                     | 'requires an ordinary scalar, List or Map field'
        '@WithOrigin Set<String> f'                      | 'requires an ordinary scalar, List or Map field'
        '@WithOrigin @AnotherOrigin String f'            | 'Only one enum metadata annotation is supported'
    }

    def 'a shared enum type keeps payload and metadata calls independent'() {
        given:
        createClass '''
            @DSL class ServicePlan {
                @WithOrigin Origin origin
            }
            enum Origin { UNSPECIFIED, IMPORTED, MANUAL }
            @FieldMetadata(Origin)
            @interface WithOrigin {
                Origin value() default Origin.UNSPECIFIED
            }
        '''
        def binaries = new URLClassLoader([compilerConfiguration.targetDirectory.toURI().toURL()] as URL[], oldLoader)
        def schema = binaries.loadClass('ServicePlan')
        def originType = binaries.loadClass('Origin')

        when:
        def direct = schema.Create.With {
            origin(originType.IMPORTED)
            origin$(originType.MANUAL)
        }
        def named = schema.Create.With(origin: originType.IMPORTED)
        def structured = schema.Create.FromStruct(origin: 'IMPORTED')

        then:
        direct.origin == originType.IMPORTED
        KlumObjectSupport.of(direct).metadata.of('origin', originType).orElseThrow() == originType.MANUAL
        [named, structured].every {
            it.origin == originType.IMPORTED &&
                    KlumObjectSupport.of(it).metadata.of('origin', originType).orElseThrow() == originType.UNSPECIFIED
        }

        cleanup:
        binaries?.close()
    }

    def 'an inherited metadata signature leaves the child helper available to Named Maps'() {
        given:
        createClass '''
            @DSL class ServicePlan {
                @WithOrigin String note
            }
            @DSL class DerivedPlan extends ServicePlan {
                @Builder.Method void note$(String value) { note = value }
            }
            enum Origin { UNSPECIFIED, IMPORTED }
            @FieldMetadata(Origin)
            @interface WithOrigin {
                Origin value() default Origin.UNSPECIFIED
            }
        '''
        def origin = Origin
        def derived = DerivedPlan.Create.With(['note$': 'child helper'])
        def factoryType = DerivedPlan.getField('Create').type
        def namedMap = factoryType.getMethod('With', Map).parameters[0].getAnnotation(NamedParams)

        expect:
        derived.note == 'child helper'
        KlumObjectSupport.of(derived).metadata.of('note', origin).empty
        namedMap.value().find { it.value() == 'note$' }.type() == String

        when:
        DerivedPlan.Create.With {
            note$(origin.IMPORTED)
        }

        then:
        def failure = thrown(KlumModelException)
        failure.message.contains('requires the exact declaring Schema: ServicePlan.note')

        when:
        DerivedPlan.Create.With(['note$': origin.IMPORTED])

        then:
        def namedFailure = thrown(KlumModelException)
        namedFailure.message.contains('requires the exact declaring Schema: ServicePlan.note')
    }

    def 'metadata writes require the owning live Construction session'() {
        given:
        createClass '''
            @DSL class ServicePlan {
                @WithOrigin String note
            }
            enum Origin { UNSPECIFIED, IMPORTED }
            @FieldMetadata(Origin)
            @interface WithOrigin {
                Origin value() default Origin.UNSPECIFIED
            }
        '''
        def origin = Origin
        def schema = ServicePlan
        def captured
        KlumModelException wrongThread

        when:
        def model = schema.Create.With {
            def receiver = delegate
            captured = receiver
            def attempt = new FutureTask<KlumModelException>({ ->
                KlumModelException rejection
                schema.Create.With {
                    try {
                        receiver.note$(origin.IMPORTED)
                    } catch (KlumModelException failure) {
                        rejection = failure
                    }
                }
                rejection
            } as Callable<KlumModelException>)
            new Thread(attempt).start()
            wrongThread = attempt.get(10, TimeUnit.SECONDS)
        }

        then:
        wrongThread?.message?.contains('no active Construction session on this thread')
        KlumObjectSupport.of(model).metadata.of('note', origin).orElseThrow() == origin.UNSPECIFIED

        when:
        captured.note$(origin.IMPORTED)

        then:
        def expired = thrown(KlumModelException)
        expired.message.contains('Construction session has completed')
    }
}
