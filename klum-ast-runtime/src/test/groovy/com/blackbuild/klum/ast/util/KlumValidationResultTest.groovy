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

import com.blackbuild.klum.ast.Validate
import com.blackbuild.klum.ast.runtime.validation.KlumValidationException
import com.blackbuild.klum.ast.runtime.validation.KlumValidationIssue
import com.blackbuild.klum.ast.runtime.validation.KlumValidationResult
import com.blackbuild.klum.ast.runtime.validation.InstanceValidator
import com.blackbuild.klum.ast.runtime.validation.KlumValidationOrigin
import spock.lang.Issue
import spock.lang.Specification


class KlumValidationResultTest extends Specification {

    @Issue("1151")
    def "legacy results expose absent context without changing stored issues"() {
        given:
        def result = new KlumValidationResult("external")
        def issue = new KlumValidationIssue("external", "member", "reported", null, Validate.Level.WARNING)

        when:
        result.addIssue(issue)

        then:
        result.modelType.empty
        result.owningRelationship.empty
        result.issues.first().is(issue)
        result.message == "external:\n- WARNING #member: reported"
    }

    def "empty validation result"() {
        when:
        def result = new KlumValidationResult("path")

        then:
        result.maxLevel == Validate.Level.NONE
        result.message == "path: NONE"
        result.messageWithFullPaths == ""
    }

    def "validation result with problems"() {
        when:
        def result = new KlumValidationResult("path")
        result.addIssue(new KlumValidationIssue("path", "field1", "Error message 1", null, Validate.Level.ERROR))
        result.addIssue(new KlumValidationIssue("path", "method1()", "Warning message 2", null, Validate.Level.WARNING))

        then:
        result.maxLevel == Validate.Level.ERROR
        result.message == """path:
- ERROR #field1: Error message 1
- WARNING #method1(): Warning message 2"""
        result.messageWithFullPaths == """ERROR path#field1: Error message 1
WARNING path#method1(): Warning message 2"""
    }

    def "results are sorted by level and member"() {
        when:
        def result = new KlumValidationResult("path")
        result.addIssue(new KlumValidationIssue("path", "method2()", "Warning message 2", null, Validate.Level.WARNING))
        result.addIssue(new KlumValidationIssue("path", "field1", "Error message 1", null, Validate.Level.ERROR))
        result.addIssue(new KlumValidationIssue("path", "field3", "Info message 3", null, Validate.Level.INFO))
        result.addIssue(new KlumValidationIssue("path", "method2()", "Error message 4", null, Validate.Level.ERROR))

        then:
        result.maxLevel == Validate.Level.ERROR
        result.message == """path:
- ERROR #field1: Error message 1
- ERROR #method2(): Error message 4
- WARNING #method2(): Warning message 2
- INFO #field3: Info message 3"""
        result.messageWithFullPaths == """ERROR path#field1: Error message 1
ERROR path#method2(): Error message 4
WARNING path#method2(): Warning message 2
INFO path#field3: Info message 3"""
    }

    def "filtered output"() {
        when:
        def result = new KlumValidationResult("path")
        result.addIssue(new KlumValidationIssue("path", "method2()", "Warning message 2", null, Validate.Level.WARNING))
        result.addIssue(new KlumValidationIssue("path", "field1", "Error message 1", null, Validate.Level.ERROR))
        result.addIssue(new KlumValidationIssue("path", "field3", "Info message 3", null, Validate.Level.INFO))
        result.addIssue(new KlumValidationIssue("path", "method2()", "Error message 4", null, Validate.Level.ERROR))

        then:
        result.maxLevel == Validate.Level.ERROR
        result.getMessage(Validate.Level.WARNING) == """path:
- ERROR #field1: Error message 1
- ERROR #method2(): Error message 4
- WARNING #method2(): Warning message 2"""
        result.getMessageWithFullPaths(Validate.Level.WARNING) == """ERROR path#field1: Error message 1
ERROR path#method2(): Error message 4
WARNING path#method2(): Warning message 2"""
    }

    @Issue("657")
    def "public validation APIs declare and throw the canonical exception"() {
        given:
        def result = new KlumValidationResult("path")
        result.addIssue(new KlumValidationIssue("path", "field", "Error", null, Validate.Level.ERROR))

        when:
        result.throwOn(Validate.Level.ERROR)

        then:
        def exception = thrown(KlumValidationException)
        exception.class == KlumValidationException
        KlumValidationResult.getMethod("throwOn", Validate.Level).exceptionTypes == [KlumValidationException] as Class[]
        KlumValidationResult.getMethod("throwOn", List, Validate.Level).exceptionTypes == [KlumValidationException] as Class[]

        when:
        KlumValidationResult.throwOn([result], Validate.Level.ERROR)

        then:
        def aggregateException = thrown(KlumValidationException)
        aggregateException.class == KlumValidationException
    }

    @Issue('1151')
    def 'parameterized methods cannot be represented as no-argument rule origins'() {
        when:
        KlumValidationOrigin.methodRule(OriginFixture.getDeclaredMethod('rule', String))

        then:
        def failure = thrown(IllegalArgumentException)
        failure.message.contains('no parameters')
    }

    @Issue('1151')
    def 'comparator collisions retain distinct origins and unavailable presence without changing the representative'() {
        given:
        def result = new KlumValidationResult('path')
        def x = KlumValidationOrigin.field(OriginFixture.getDeclaredField('x'))
        def y = KlumValidationOrigin.methodRule(OriginFixture.getDeclaredMethod('rule'))
        def cause = new IllegalArgumentException('first cause')
        def first = new KlumValidationIssue('path', 'claimed', 'same finding', cause, Validate.Level.WARNING, x)
        def equal = new KlumValidationIssue('path', 'claimed', 'same finding', cause, Validate.Level.WARNING)
        def later = new KlumValidationIssue('path', 'claimed', 'same finding', new IllegalStateException('later'), Validate.Level.WARNING, y)
        def hash = first.hashCode()
        def view = first.origins
        result.addIssue(first)
        def message = result.message

        when:
        result.addIssue(later)
        result.addIssue(new KlumValidationIssue('path', 'claimed', 'same finding', null, Validate.Level.WARNING,
                KlumValidationOrigin.field(OriginFixture.getDeclaredField('x'))))
        result.addIssue(new KlumValidationIssue('path', 'claimed', 'same finding', null, Validate.Level.WARNING))

        then:
        result.issues.size() == 1
        result.issues.first().is(first)
        first.exception.is(cause)
        first.equals(equal)
        first.hashCode() == hash
        first.compareTo(later) == 0
        !first.equals(later)
        result.message == message
        result.maxLevel == Validate.Level.WARNING
        view == [x, y, KlumValidationOrigin.unavailable()] as Set
        x.declaringClass.orElseThrow().is(OriginFixture)
        x.memberName.orElseThrow() == 'x'
        y.memberName.orElseThrow() == 'rule'

        when:
        view.clear()

        then:
        thrown(UnsupportedOperationException)

        when:
        result.addIssue(new KlumValidationIssue('path', 'other', 'earlier severity', null, Validate.Level.ERROR))

        then:
        result.issues*.member == ['other', 'claimed']
    }

    @Issue('1151')
    def 'unavailable first contributors retain later known origins while suppressed collisions add nothing'() {
        given:
        def result = new KlumValidationResult('path')
        def first = new KlumValidationIssue('path', 'claimed', 'same finding', null, Validate.Level.WARNING)
        def x = KlumValidationOrigin.field(OriginFixture.getDeclaredField('x'))
        def y = KlumValidationOrigin.methodRule(OriginFixture.getDeclaredMethod('rule'))
        InstanceValidator legacy = { ignored, target -> target.addIssue(first) } as InstanceValidator
        legacy.validateInstance(new Object(), result)
        result.addIssue(new KlumValidationIssue('path', 'claimed', 'same finding', null, Validate.Level.WARNING, x))
        result.suppressIssues('claimed', Validate.Level.WARNING)

        when:
        result.addIssue(new KlumValidationIssue('path', 'claimed', 'same finding', null, Validate.Level.WARNING, y))
        result.addIssue(new KlumValidationIssue('path', 'ignored', 'none', null, Validate.Level.NONE, y))

        then:
        result.issues.first().is(first)
        first.origins == [KlumValidationOrigin.unavailable(), x] as Set
        result.issues.size() == 1
    }

    @Issue('1151')
    def 'read-only issue views retain set equality and hash code and navigable query behavior'() {
        given:
        def result = new KlumValidationResult('path')
        def issue = new KlumValidationIssue('path', 'x', 'failure', null, Validate.Level.WARNING)
        result.addIssue(issue)
        def view = result.issues

        expect:
        view.equals([issue] as Set)
        view.hashCode() == ([issue] as Set).hashCode()
        (view as NavigableSet).ceiling(issue).is(issue)

        when:
        (view as NavigableSet).descendingSet().pollFirst()

        then:
        thrown(UnsupportedOperationException)
        result.issues.first().is(issue)
    }

    @Issue('1151')
    def 'issue views are live but reject collection mutation through #operation'() {
        given:
        def result = new KlumValidationResult('path')
        def view = result.issues
        def issue = new KlumValidationIssue('path', 'x', 'failure', null, Validate.Level.WARNING)
        result.addIssue(issue)

        expect:
        view.size() == 1

        when:
        mutate(view, issue)

        then:
        thrown(UnsupportedOperationException)
        result.issues.first().is(issue)

        where:
        operation         | mutate
        'add'             | { items, candidate -> items.add(candidate) }
        'iterator.remove' | { items, candidate -> def iterator = items.iterator(); iterator.next(); iterator.remove() }
    }

    @Issue('1151')
    def 'Bean facts aggregate as immutable values and survive same-version serialization without provider objects'() {
        given:
        def result = new KlumValidationResult('path')
        def x = KlumValidationOrigin.beanConstraint(Deprecated, 'actual', 'default')
        def differentType = KlumValidationOrigin.beanConstraint(Override, 'actual', 'default')
        def differentViolation = KlumValidationOrigin.beanConstraint(Deprecated, 'other', 'default')
        def differentDefault = KlumValidationOrigin.beanConstraint(Deprecated, 'actual', 'other')
        def cause = new IllegalArgumentException('first cause')
        def first = new KlumValidationIssue('path', 'member', 'same', cause, Validate.Level.WARNING, x)
        result.addIssue(first)

        when:
        [differentType, differentViolation, differentDefault, x, KlumValidationOrigin.unavailable()].each { origin ->
            result.addIssue(new KlumValidationIssue('path', 'member', 'same', null, Validate.Level.WARNING, origin))
        }
        result.suppressIssues('member', Validate.Level.WARNING)
        result.addIssue(new KlumValidationIssue('path', 'member', 'same', null, Validate.Level.WARNING,
                KlumValidationOrigin.beanConstraint(Override, 'suppressed', 'default')))
        def bytes = new ByteArrayOutputStream()
        new ObjectOutputStream(bytes).withCloseable { it.writeObject(result) }
        def restored = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray())).withCloseable { it.readObject() }

        then:
        result.issues.size() == 1
        result.issues.first().is(first)
        first.exception.is(cause)
        first.origins == [x, differentType, differentViolation, differentDefault, KlumValidationOrigin.unavailable()] as Set
        x == KlumValidationOrigin.beanConstraint(Deprecated, 'actual', 'default')
        x.hashCode() == KlumValidationOrigin.beanConstraint(Deprecated, 'actual', 'default').hashCode()
        x.declaringClass.empty && x.memberName.empty
        restored.issues.first().origins == first.origins
        restored.issues.first().exception.message == 'first cause'
        restored.message == result.message
        KlumValidationOrigin.unavailable().beanConstraintType.empty
        KlumValidationOrigin.explicitReport(KlumValidationOrigin.ReportTarget.CURRENT).violationMessageTemplate.empty
        KlumValidationOrigin.field(OriginFixture.getDeclaredField('x')).descriptorMessageTemplate.empty
    }

    @Issue('1151')
    def 'Bean origin rejects an ordinary Class from a dynamic caller'() {
        when:
        KlumValidationOrigin.beanConstraint(String, 'actual', 'default')

        then:
        IllegalArgumentException error = thrown()
        error.message == 'constraintType must be an annotation type'
    }

    private static class OriginFixture {
        String x
        void rule() {}
        void rule(String ignored) {}
    }

}
