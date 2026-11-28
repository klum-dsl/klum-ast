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

import com.blackbuild.klum.ast.runtime.validation.KlumValidationException
import spock.lang.Issue

/** Ordinary generated calls only: the reference contract for the separate compact Struct proposal. */
@Issue('1033')
class KeyedProducerCharacterizationTest extends AbstractDSLSpec {

    def setup() {
        createClass '''
            package keyedprobe

            @DSL class Catalog {
                String region = 'home'
                @Field(members = 'entry') Map<String, Entry> entries
                @PostCreate void created() { Audit.root = this }
            }

            @DSL class Entry {
                @Key String name
                @Owner Catalog catalog
                int allocation = Audit.allocate(this)
                String value = 'initial'
                String detail
                @Default(code = { Audit.defaultRegion(allocation, catalog) }) String region

                @PostCreate void created() {
                    Audit.record('create', this)
                    Audit.fail('create', name)
                }
                @PostApply void applied() {
                    Audit.record('apply', this)
                    Audit.fail('apply', name)
                }
                @PostTree void tree() { Audit.record('tree', this) }
                @Validate void validateEntry() {
                    Audit.models << this
                    Audit.record('validate', this)
                    if (!value || !detail || value == 'invalid') throw Audit.problem
                }

                @Builder.Method void configured(String ignored) {
                    Audit.events << "configure:$name".toString()
                    Audit.fail('configure', name)
                }

                static Entry fromText(String outerKey, String compactPayload) {
                    Audit.events << "produce:$outerKey:$compactPayload".toString()
                    String[] parts = compactPayload.split('#', -1)
                    if (parts.length != 2 || parts.any { it.trim().isEmpty() }) throw Audit.problem
                    def result = Entry.Create.With(outerKey, value: parts[0], detail: parts[1], configured: 'now')
                    Audit.events << "return:$outerKey".toString()
                    return result
                }
            }

            class Audit {
                static Object root
                static List<Object> allocations = []
                static List<Object> models = []
                static List<String> events = []
                static String failureStage
                static final IllegalArgumentException problem = new IllegalArgumentException('reference failed')
                static int allocate(Object child) {
                    allocations << child
                    events << "allocate:${allocations.size()}".toString()
                    allocations.size()
                }
                static String defaultRegion(int allocation, Object owner) {
                    events << "default:$allocation:${owner != null}".toString()
                    owner.region
                }
                static void record(String stage, Object child) {
                    events << "$stage:${child.allocation}:${child.name}:${child.value}:${child.detail}:${child.catalog != null}:${child.region}".toString()
                }
                static void fail(String stage, String name) {
                    if (failureStage == stage && name == 'target') throw problem
                }
            }
        '''
    }

    def 'ordinary #first to #second overlay preserves the reference identity and lifecycle'() {
        given:
        def audit = getClass('Audit')
        def before
        def after
        def other
        def last
        List<String> reached

        when:
        def model = clazz.Create.With {
            entry('before') { value 'other'; detail 'kept' }
            other = entries.before
            if (first == 'compact') {
                entry('target', 'one#first')
            } else {
                entry('target') { value 'one'; detail 'first' }
            }
            before = entries.target
            assert before.is(audit.allocations[1])
            assert !before.catalog
            assert before.region == null
            entry('after') { value 'other'; detail 'last' }
            last = entries.after
            if (second == 'compact') {
                entry('target', 'two#second')
            } else {
                entry('target') { value 'two'; detail 'second' }
            }
            after = entries.target
            assert after.is(before) == reuse
            assert entries.before.is(other)
            assert entries.after.is(last)
            assert entries.keySet().toList() == ['before', 'target', 'after']
            reached = new ArrayList<>(audit.events)
        }

        then:
        after.is(before) == reuse
        audit.allocations.size() == (reuse ? 3 : 4)
        reached == overlayEvents(first, second)
        audit.events == reached + finalEvents(reuse ? 2 : 4)
        model.entries.keySet().toList() == ['before', 'target', 'after']
        model.entries.target.name == 'target'
        model.entries.target.value == 'two'
        model.entries.target.detail == 'second'
        model.entries.before.value == 'other'
        model.entries.before.detail == 'kept'
        model.entries.after.detail == 'last'
        model.entries.values().every { it.catalog.is(model) && it.region == 'home' }
        after.completedModel.is(model.entries.target)
        other.completedModel.is(model.entries.before)
        !after.is(model.entries.target)
        audit.models.size() == 3
        audit.models.every { child -> model.entries[child.name].is(child) }

        where:
        first     | second    | reuse
        'body'    | 'body'    | true
        'compact' | 'body'    | true
        'body'    | 'compact' | false
        'compact' | 'compact' | false
    }

    def 'failed ordinary production at #stage retains attachment and reached effects after #first'() {
        given:
        def audit = getClass('Audit')
        def previous
        def other
        def last
        List<String> reached

        when:
        clazz.Create.With {
            entry('before') { value 'other'; detail 'kept' }
            other = entries.before
            if (first == 'compact') {
                entry('target', 'old#kept')
            } else {
                entry('target') { value 'old'; detail 'kept' }
            }
            previous = entries.target
            entry('after') { value 'other'; detail 'last' }
            last = entries.after
            reached = new ArrayList<>(audit.events)
            audit.failureStage = stage
            entry('target', payload)
            entry('unreached', 'never#called')
        }

        then:
        def failure = thrown(Exception)
        deepest(failure).is(audit.problem)
        audit.root.entries.target.is(previous)
        audit.root.entries.before.is(other)
        audit.root.entries.after.is(last)
        audit.root.entries.keySet().toList() == ['before', 'target', 'after']
        previous.value == 'old'
        previous.detail == 'kept'
        audit.allocations.size() == (stage == 'parse' ? 3 : 4)
        audit.events == reached + failedEvents(stage, payload)
        audit.models.empty
        if (stage != 'parse') {
            assert !audit.root.entries.values().any { it.is(audit.allocations.last()) }
            assert audit.allocations.last().value == (stage == 'create' ? 'initial' : 'new')
        }

        where:
        [first, stage, payload] << ['body', 'compact'].collectMany { prior ->
            [
                [prior, 'parse', 'missing'],
                [prior, 'parse', 'too#many#parts'],
                [prior, 'parse', ' #entry'],
                [prior, 'parse', 'role# '],
                [prior, 'configure', 'new#value'],
                [prior, 'create', 'new#value'],
                [prior, 'apply', 'new#value']
            ]
        }
    }

    def 'caught #stage production failure leaves the retained child in the normal lifecycle'() {
        given:
        def audit = getClass('Audit')
        def previous
        def caught
        List<String> reached

        when:
        def model = clazz.Create.With {
            entry('before') { value 'other'; detail 'kept' }
            entry('target', 'one#first')
            previous = entries.target
            entry('after') { value 'other'; detail 'last' }
            audit.failureStage = stage
            try {
                entry('target', payload)
            } catch (Exception failure) {
                caught = failure
            }
            audit.failureStage = null
            assert entries.target.is(previous)
            reached = new ArrayList<>(audit.events)
        }

        then:
        deepest(caught).is(audit.problem)
        audit.allocations.size() == (stage == 'parse' ? 3 : 4)
        reached == creationEvents(1, 'before', 'other', 'kept', false) +
                creationEvents(2, 'target', 'one', 'first', true) +
                creationEvents(3, 'after', 'other', 'last', false) + failedEvents(stage, payload)
        audit.events == reached + finalEvents(2, 'one', 'first')
        model.entries.keySet().toList() == ['before', 'target', 'after']
        previous.completedModel.is(model.entries.target)
        model.entries.target.value == 'one'
        model.entries.target.detail == 'first'
        model.entries.values().every { it.catalog.is(model) && it.region == 'home' }
        audit.models.size() == 3
        audit.models.every { child -> model.entries[child.name].is(child) }

        where:
        stage       | payload
        'parse'     | 'missing'
        'configure' | 'new#value'
        'create'    | 'new#value'
        'apply'     | 'new#value'
    }

    def 'completed Model validation failure follows successful replacement and materialization'() {
        given:
        def audit = getClass('Audit')
        def previous
        def replacement
        List<String> reached

        when:
        clazz.Create.With {
            entry('before') { value 'other'; detail 'kept' }
            entry('target') { value 'old'; detail 'kept' }
            previous = entries.target
            entry('after') { value 'other'; detail 'last' }
            entry('target', 'invalid#second')
            replacement = entries.target
            assert !replacement.is(previous)
            reached = new ArrayList<>(audit.events)
        }

        then:
        def failure = thrown(KlumValidationException)
        def issues = failure.validationResults.collectMany { it.issues }
        issues.size() == 1
        deepest(issues.first().exception).is(audit.problem)
        audit.root.entries.target.is(replacement)
        audit.root.entries.keySet().toList() == ['before', 'target', 'after']
        audit.allocations.size() == 4
        reached.last() == 'return:target'
        audit.events == reached + finalEvents(4, 'invalid', 'second')
        audit.models.size() == 3
        replacement.completedModel.is(audit.models.find { it.name == 'target' })
        replacement.completedModel.catalog.is(audit.root.completedModel)
    }

    def 'body reconfiguration failure mutates the reused attached child after #first'() {
        given:
        def audit = getClass('Audit')
        def previous
        List<String> reached

        when:
        clazz.Create.With {
            entry('before') { value 'other'; detail 'kept' }
            if (first == 'compact') {
                entry('target', 'old#kept')
            } else {
                entry('target') { value 'old'; detail 'kept' }
            }
            previous = entries.target
            reached = new ArrayList<>(audit.events)
            entry('target') {
                value 'partial'
                audit.events << 'body:partial'
                throw audit.problem
            }
            entry('unreached', 'never#called')
        }

        then:
        def failure = thrown(Exception)
        deepest(failure).is(audit.problem)
        audit.root.entries.target.is(previous)
        previous.value == 'partial'
        previous.detail == 'kept'
        audit.root.entries.keySet().toList() == ['before', 'target']
        audit.allocations.size() == 2
        audit.events == reached + ['body:partial']
        audit.models.empty

        where:
        first << ['body', 'compact']
    }

    private static List<String> creationEvents(int id, String key, String value, String detail, boolean compact) {
        (compact ? ["produce:$key:$value#$detail".toString()] : []) +
                ["allocate:$id", "create:$id:$key:initial:null:false:null"]*.toString() +
                (compact ? ["configure:$key".toString()] : []) +
                ["apply:$id:$key:$value:$detail:false:null".toString()] +
                (compact ? ["return:$key".toString()] : [])
    }

    private static List<String> overlayEvents(String first, String second) {
        creationEvents(1, 'before', 'other', 'kept', false) +
                creationEvents(2, 'target', 'one', 'first', first == 'compact') +
                creationEvents(3, 'after', 'other', 'last', false) +
                (second == 'compact' ? creationEvents(4, 'target', 'two', 'second', true) :
                        ['apply:2:target:two:second:false:null'])
    }

    private static List<String> finalEvents(int targetId, String value = 'two', String detail = 'second') {
        def children = [[1, 'before', 'other', 'kept'], [targetId, 'target', value, detail], [3, 'after', 'other', 'last']]
        children.collect { "default:${it[0]}:true".toString() } +
                ['tree', 'validate'].collectMany { stage ->
                    children.collect { "$stage:${it[0]}:${it[1]}:${it[2]}:${it[3]}:true:home".toString() }
                }
    }

    private static List<String> failedEvents(String stage, String payload) {
        def events = ["produce:target:$payload".toString()]
        if (stage == 'parse') return events
        events += ['allocate:4', 'create:4:target:initial:null:false:null']
        if (stage == 'create') return events
        events += ['configure:target']
        if (stage == 'apply') events += ['apply:4:target:new:value:false:null']
        events
    }

    private static Throwable deepest(Throwable failure) {
        while (failure.cause != null && !failure.cause.is(failure)) failure = failure.cause
        failure
    }
}
