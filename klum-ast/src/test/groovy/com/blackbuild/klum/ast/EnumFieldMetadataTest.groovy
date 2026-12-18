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
import org.codehaus.groovy.control.MultipleCompilationErrorsException
import spock.lang.Issue
import spock.lang.See
import spock.lang.Tag

@Issue('1111')
class EnumFieldMetadataTest extends AbstractDSLSpec {

    @Tag('documentary')
    @See('https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Advanced-Techniques.md#enum-field-metadata')
    def 'records an explicit origin independently of field values'() {
        given:
        createClass '''
            @DSL
            class ServicePlan {
                @WithOrigin
                String note

                @WithOrigin(Origin.IMPORTED)
                Map<String, String> labels

                @WithOrigin
                List<String> metadata
            }

            enum Origin { MANUAL, UNSPECIFIED, IMPORTED }

            @FieldMetadata(Origin)
            @interface WithOrigin {
                Origin value() default Origin.UNSPECIFIED
            }
        '''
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
        '@WithOrigin Origin f'                           | 'must use a metadata enum distinct from its value type'
        '@WithOrigin @AnotherOrigin String f'            | 'Only one enum metadata annotation is supported'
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

        expect:
        derived.note == 'child helper'
        KlumObjectSupport.of(derived).metadata.of('note', origin).empty

        when:
        DerivedPlan.Create.With {
            note$(origin.IMPORTED)
        }

        then:
        def failure = thrown(KlumModelException)
        failure.message.contains('requires the exact declaring Schema: ServicePlan.note')
    }
}
