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
package com.blackbuild.klum.ast.validation.bean

import com.blackbuild.klum.ast.AbstractDSLSpec
import com.blackbuild.klum.ast.Validate
import com.blackbuild.klum.ast.runtime.KlumObjectSupport
import com.blackbuild.klum.ast.runtime.validation.KlumValidationException
import com.blackbuild.klum.ast.runtime.validation.KlumValidationOrigin
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import spock.lang.Issue
import spock.lang.See
import spock.lang.Tag

@Tag("documentary")
class BeanValidationDocumentaryTest extends AbstractDSLSpec {

    @Issue('1232')
    @See('https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Validation.md#constraints-on-interface-getters')
    def 'inherits Jakarta constraints on #relationship getters and verifies the stored result'() {
        given:
        createSecondaryClass '''
            package pk

            import com.blackbuild.klum.ast.validation.bean.Level
            import jakarta.validation.constraints.NotBlank

            interface Titled {
                @NotBlank(payload = Level.WARNING)
                String getTitle()

                @NotBlank
                String getSubtitle()
            }

            @DSL class Brochure implements Titled {
                String title
                String subtitle
            }

            @DSL class Flyer implements Titled {
                static final List<String> titleReads = []
                String heading
                String subtitle

                String getTitle() {
                    titleReads.add(heading)
                    heading
                }
            }

            @DSL class Campaign {
                Brochure brochure
                Flyer flyer
            }
        '''
        def flyer = getClass('pk.Flyer')
        def titleReads = flyer.getDeclaredField('titleReads').tap { it.accessible = true }.get(null)
        def campaign = getClass('pk.Campaign')
        def modelType = getClass("pk.${relationship.capitalize()}")
        def template = '{jakarta.validation.constraints.NotBlank.message}'

        when:
        def valid = campaign.Create.With {
            delegate."$relationship"([(titleInput): 'Spring', subtitle: 'Offers'])
        }."$relationship"
        def invalid = campaign.Create.With {
            delegate."$relationship"([(titleInput): '', subtitle: 'Offers'])
        }."$relationship"
        def validation = KlumObjectSupport.of(invalid).validation
        def result = validation.result
        def readsAfterCreation = titleReads.size()

        then:
        KlumObjectSupport.of(valid).validation.result.issues.empty
        modelType.getDeclaredMethod('getTitle').getAnnotation(NotBlank) == null
        result.modelType.orElseThrow() == modelType
        result.owningRelationship.orElseThrow().declaringClass == campaign
        result.owningRelationship.orElseThrow().name == relationship
        result.issues.size() == 1
        def issue = result.issues.first()
        issue.level == Validate.Level.WARNING
        issue.member == 'title'
        issue.fullPath == result.breadcrumbPath + '#title'
        issue.origins == [KlumValidationOrigin.beanConstraint(NotBlank, template, template)] as Set
        issue.origins.first().declaringClass.empty
        issue.origins.first().memberName.empty
        titleReads == expectedReads

        when:
        validation.verify()
        validation.verify(Validate.Level.WARNING)

        then:
        def warning = thrown(KlumValidationException)
        warning.validationResults.any { it.is(result) }
        validation.result.is(result)
        validation.result.issues.first().is(issue)
        titleReads.size() == readsAfterCreation

        when:
        validation.verify(Validate.Level.WARNING)

        then:
        def repeated = thrown(KlumValidationException)
        repeated.validationResults.any { it.is(result) }
        titleReads.size() == readsAfterCreation

        when:
        modelType.Create.With {
            delegate."$titleInput"('Spring')
            subtitle ''
        }

        then:
        def error = thrown(KlumValidationException)
        def errors = error.validationResults*.issues.flatten()
        errors*.member == ['subtitle']
        errors*.level == [Validate.Level.ERROR]

        where:
        relationship | titleInput | expectedReads
        'brochure'   | 'title'    | []
        'flyer'      | 'heading'  | ['Spring', '']
    }

    @Issue(['959', '1151'])
    @See('https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Annotation-Propagation.md#combining-propagation-with-bean-validation-composition')
    def 'combines propagated presence with a composed Pattern constraint'() {
        given: 'a separately compiled domain annotation with two independent responsibilities'
        createSecondaryClass '''
            package pk

            import com.blackbuild.klum.ast.PropagateAnnotation
            import com.blackbuild.klum.ast.Required
            import jakarta.validation.Constraint
            import jakarta.validation.Payload
            import jakarta.validation.constraints.Pattern
            import java.lang.annotation.ElementType
            import java.lang.annotation.Retention
            import java.lang.annotation.RetentionPolicy
            import java.lang.annotation.Target

            @PropagateAnnotation(Required)
            @Constraint(validatedBy = [])
            @Pattern(regexp = '[A-Z]{2}', message = 'Use two uppercase letters')
            @Retention(RetentionPolicy.RUNTIME)
            @Target(ElementType.FIELD)
            @interface ReleaseCode {
                String message() default 'Invalid release code'
                Class<?>[] groups() default []
                Class<? extends Payload>[] payload() default []
            }
        '''
        createClass '''
            package pk

            @DSL class Release {
                @ReleaseCode String code
            }
        '''

        when:
        def release = clazz.Create.With { code 'GA' }

        then:
        release.code == 'GA'
        clazz.getDeclaredField('code').getAnnotation(Pattern) == null
        clazz.getDeclaredField('code').getAnnotation(getClass('pk.ReleaseCode')) != null
        getClass('pk.ReleaseCode').getAnnotation(Pattern).regexp() == '[A-Z]{2}'

        when: 'a supplied value satisfies presence but fails the composed Pattern'
        clazz.Create.With { code 'bad' }

        then:
        def malformed = thrown(KlumValidationException)
        malformed.message.contains('Use two uppercase letters')
        malformed.validationResults*.issues.flatten().first().origins ==
                [KlumValidationOrigin.beanConstraint(Pattern, 'Use two uppercase letters', 'Use two uppercase letters')] as Set

        when: 'null is accepted by Pattern but rejected by the propagated Required rule'
        clazz.Create.One()

        then:
        def missing = thrown(KlumValidationException)
        missing.message.contains("Field 'code' must be set")
    }

    @Issue("491")
    @See("https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Validation.md#jsr380-validation")
    def "accepts a release with a satisfied Jakarta validation constraint"() {
        given:
        createClass '''
            package pk

            import jakarta.validation.constraints.Size

            @DSL
            class Release {
                @Size(min = 2, max = 4, message = 'Choose between two and four approvers')
                List<String> approvers
            }
        '''

        when:
        def release = clazz.Create.With {
            approvers 'dana', 'lee'
        }

        then:
        release.approvers == ['dana', 'lee']
    }

    @Issue(["491", "1151"])
    @See("https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Validation.md#validation-levels-and-jsr380")
    def "records a Jakarta constraint violation at its payload-selected level"() {
        given:
        createClass '''
            package pk

            import com.blackbuild.klum.ast.validation.bean.Level
            import jakarta.validation.constraints.Size

            @DSL
            class Release {
                @Size(min = 2, payload = Level.WARNING, message = 'Choose at least two approvers')
                List<String> approvers
            }
        '''

        when:
        def release = clazz.Create.With {
            approvers 'dana'
        }
        def result = KlumObjectSupport.of(release).validation.result

        then:
        result.has(Validate.Level.WARNING)
        result.issues*.member == ['approvers']
        result.issues*.level == [Validate.Level.WARNING]
        result.issues*.message == ['Choose at least two approvers']
        def origin = result.issues.first().origins.first()
        origin.kind == KlumValidationOrigin.Kind.BEAN_CONSTRAINT
        origin.beanConstraintType.orElseThrow() == Size
        origin.violationMessageTemplate.orElseThrow() == 'Choose at least two approvers'
        origin.descriptorMessageTemplate.orElseThrow() == 'Choose at least two approvers'
        origin.declaringClass.empty && origin.memberName.empty
    }
}
