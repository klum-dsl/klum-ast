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
package com.blackbuild.klum.ast.yaml

import spock.lang.Issue
import spock.lang.Specification

import java.nio.charset.StandardCharsets
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

import static com.blackbuild.klum.ast.yaml.KlumYamlException.Operation.EMIT
import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.ENCODING
import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.LIMIT
import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.POLICY
import static com.blackbuild.klum.ast.yaml.KlumYamlException.Reason.VALUE

@Issue('1114')
class KlumYamlEmitTest extends Specification {
    private final KlumYaml yaml = KlumYaml.builder().build()

    def "emission keeps recursive iteration order and deterministic bytes"() {
        given:
        def inner = [z: 'yes', a: [second: false, first: null]]
        def input = [second: [inner, []], first: inner, empty: [:]]

        when:
        String output = yaml.emit(input, 'output')
        Object decoded = yaml.parse(output, 'round trip')

        then:
        decoded == input
        mappingOrders(decoded) == mappingOrders(input)
        output == yaml.emit(input, 'another label')
        output == yaml.emit(decoded, 're-emission')
        output.startsWith('second:\n  - z: "yes"\n')
        !output.contains('...')
    }

    def "protects YAML and legacy-decoder sensitive keys and quotes ordinary strings"() {
        given:
        def expected = ['apiVersion', 'app.kubernetes.io/name', 'yes', 'On', 'y', 'N', 'off', 'no',
                        'true', 'False', 'null', '~', '012', '0x10', '0o10', '8', '1:20', '2026-12-06',
                        '<<', '', ' x ', "x\ny", "a\uFEFFb", '😀']
        def tree = expected.collectEntries { [(it): '0o10'] }

        when:
        String output = yaml.emit(tree, 'protected keys')

        then:
        output.startsWith('apiVersion: "0o10"\napp.kubernetes.io/name: "0o10"\n')
        expected.findAll { it.length() > 0 && !it.contains('\n') && !it.contains('\uFEFF') && it != '😀' }
                .drop(2).every { output.readLines().any { line -> line == "\"${it}\": \"0o10\"" } }
        mappingOrders(yaml.parse(output, 'protected keys')) == [expected]
        yaml.parse(output, 'protected keys') == tree
    }

    def "preserves multiline strings and terminal line feeds at any position"() {
        given:
        def root = wrap.call(value)

        when:
        String output = yaml.emit(root, 'text')

        then:
        yaml.parse(output.strip(), 'trimmed stream member') == root
        yaml.emit(yaml.parse(output, 'text'), 'text') == output
        output.contains(indicator)
        output.endsWith('...\n') == end

        where:
        value                        | wrap                    | indicator | end
        'first\nsecond'              | { it }                  | '|-'      | false
        'first\nsecond\n'            | { it }                  | '|'       | true
        'first\nsecond\n\n'          | { [script: it] }        | '|+'      | true
        'first\nsecond\n\n'          | { ['previous', it] }                | '|+'      | true
        'first\nsecond\n\n'          | { [[script: it]] }      | '|+'      | true
        'first\nsecond\n\n'          | { [script: it, z: []] } | '|+'      | false
        '\n'                         | { [script: it] }        | '|2+'     | true
        '   indented\n  less\n'      | { [script: it] }        | '|2'      | true
        'first \nsecond\n'           | { [script: it] }        | '"first'  | false
        'first\r\nsecond\n'          | { it }                  | '"first'  | false
        'first\nzero\u0000😀\n'     | { it }                  | '"first'  | false
        'first\nBOM\uFEFF\n'        | { it }                  | '"first'  | false
        'NEL\u0085LS\u2028PS\u2029' | { it }                  | '"NEL'    | false
    }

    def "uses portable escapes for decoder-sensitive Unicode in keys and values"() {
        given:
        String controls = 'a\u007fb\u2028c\u2029d\uFEFF'
        def tree = [(controls): controls]

        when:
        String output = yaml.emit(tree, 'portable')

        then:
        output == '"a\\x7fb\\u2028c\\u2029d\\uFEFF": "a\\x7fb\\u2028c\\u2029d\\uFEFF"\n'
        yaml.parse(output, 'round trip') == tree
    }

    def "round trips literal escape spellings beside the corresponding Unicode in nested keys and values"() {
        given:
        String controls = '\u007f\u2028\u2029\uFEFF'
        String spellings = '\\x7f\\u2028\\u2029\\uFEFF'
        String mixed = 'start' + controls + spellings + controls + 'end'
        def tree = [items: [[(mixed): [controls, spellings, mixed],
                             (spellings): [(controls): mixed], (controls): spellings]]]

        when:
        String output = yaml.emit(tree, 'portable nested')
        Object decoded = yaml.parse(output, 'round trip')

        then:
        decoded == tree
        mappingOrders(decoded) == mappingOrders(tree)
        yaml.emit(decoded, 're-emission') == output
    }

    def "maps numeric wrappers to their exact integer or decimal value"() {
        when:
        def value = yaml.parse(yaml.emit(input, 'numeric output'), 'numeric input')

        then:
        value.getClass() == expected.getClass()
        value == expected

        where:
        input                                     | expected
        Byte.MIN_VALUE                            | BigInteger.valueOf(Byte.MIN_VALUE)
        Short.MAX_VALUE                           | BigInteger.valueOf(Short.MAX_VALUE)
        Integer.MIN_VALUE                         | BigInteger.valueOf(Integer.MIN_VALUE)
        Long.MAX_VALUE                            | BigInteger.valueOf(Long.MAX_VALUE)
        new BigInteger('92233720368547758081234') | new BigInteger('92233720368547758081234')
        new BigDecimal('9007199254740993.25')     | new BigDecimal('9007199254740993.25')
        new BigDecimal('10')                      | new BigDecimal('10')
        new BigDecimal('1E+1000')                 | new BigDecimal('1E+1000')
        Float.intBitsToFloat(0x3dcccccd)           | new BigDecimal('0.100000001490116119384765625')
        Double.longBitsToDouble(0x3fb999999999999aL) | new BigDecimal('0.1000000000000000055511151231257827021181583404541015625')
        Float.MIN_VALUE                           | new BigDecimal(Float.valueOf(Float.MIN_VALUE).doubleValue())
        Float.MAX_VALUE                           | new BigDecimal(Float.valueOf(Float.MAX_VALUE).doubleValue())
        Double.MIN_VALUE                          | new BigDecimal(Double.MIN_VALUE)
        Double.MAX_VALUE                          | new BigDecimal(Double.MAX_VALUE)
        -0.0d                                     | BigDecimal.ZERO
    }

    def "emits every root form without leading document markers"() {
        when:
        def output = yaml.emit(input, 'root')

        then:
        !output.startsWith('---')
        yaml.parse(output, 'root') == input

        where:
        input << [[:], [], '', '---', 'null', false, null]
    }

    def "rejects invalid values with structured bounded-operation diagnostics"() {
        when:
        yaml.emit(input, "label\nline")

        then:
        def failure = thrown(KlumYamlException)
        failure.operation == EMIT
        failure.reason == reason
        failure.pointer.orElseThrow() == pointer
        failure.line.isEmpty() && failure.column.isEmpty()
        failure.cause == null
        !failure.message.contains('\n')
        !failure.message.contains('untrusted')

        where:
        input                                        | reason   | pointer
        ['untrusted~/key': new Object()]              | VALUE    | '/untrusted~0~1key'
        [x: [[(17): 'untrusted']]]                    | POLICY   | '/x/0'
        [x: [[(null): 'untrusted']]]                  | POLICY   | '/x/0'
        [x: new StringBuilder('untrusted')]           | VALUE    | '/x'
        [x: new BigInteger('12') {}]                  | VALUE    | '/x'
        [x: new BigDecimal('12') {}]                  | VALUE    | '/x'
        [x: Double.NaN]                               | VALUE    | '/x'
        [x: Float.POSITIVE_INFINITY]                 | VALUE    | '/x'
        [x: Double.NEGATIVE_INFINITY]                 | VALUE    | '/x'
        ["\uD800": 'untrusted']                      | ENCODING | ''
        [x: '\uDC00']                                | ENCODING | '/x'
    }

    def "rejects equal String keys even when the caller uses identity equality"() {
        given:
        def input = new IdentityHashMap<String, Object>()
        input.put(new String('same'), 1)
        input.put(new String('same'), 2)

        when:
        yaml.emit(input, 'duplicate')

        then:
        def failure = thrown(KlumYamlException)
        failure.reason == POLICY
        failure.pointer.orElseThrow() == '/same'
    }

    def "cycles fail but repeated placements expand with fresh counts"() {
        given:
        def list = []
        def map = [link: list]
        list.add(map)

        when:
        yaml.emit(list, 'cycle')

        then:
        def failure = thrown(KlumYamlException)
        failure.reason == POLICY
        failure.pointer.orElseThrow() == '/0/link'

        when:
        def shared = [k: ['v']]
        def codec = configured(KlumYamlLimits.builder().withNodes(8))
        codec.emit([shared, shared], 'repeated')

        then:
        def limitFailure1 = thrown(KlumYamlException)
        limitFailure1.reason == LIMIT

        when:
        def expanded = configured(KlumYamlLimits.builder().withNodes(9)).emit([shared, shared], 'repeated')

        then:
        !expanded.contains('&')
        !expanded.contains('*')
        yaml.parse(expanded, 'repeated') == [shared, shared]
        codec.emit(shared, 'retry') == yaml.emit(shared, 'ordinary')
    }

    def "builds a complete pointer for admitted keys when a leaf fails with output pending"() {
        given:
        int depth = 60
        int repetitions = 2000
        String key = '~/'.repeat(repetitions)
        String pointer = ('/' + '~0~1'.repeat(repetitions)).repeat(depth)
        def output = yaml.emit(nested(key, depth, 'x'), 'reference')
        def codec = configured(KlumYamlLimits.builder().withOutputBytes(output.length() - 1))

        when:
        codec.emit(nested(key, depth, leaf), 'bounded pointer')

        then:
        def failure = thrown(KlumYamlException)
        failure.operation == EMIT
        failure.reason == reason
        failure.pointer.orElseThrow() == pointer
        !failure.message.contains('~/~/')

        where:
        leaf                 | reason
        new Object()         | VALUE
        'x'.repeat(8000)     | LIMIT
    }

    def "reports buffered writer exhaustion without allocating a speculative pointer"() {
        given:
        def tree = nested('~/'.repeat(2000), 60, 'x')
        String output = yaml.emit(tree, 'reference')
        def codec = configured(KlumYamlLimits.builder().withOutputBytes(output.length() - 1))

        when:
        codec.emit(tree, 'bounded writer')

        then:
        def failure = thrown(KlumYamlException)
        failure.operation == EMIT
        failure.reason == LIMIT
        failure.pointer.isEmpty()
    }

    def "enforces output byte limit including UTF-8 characters and end marker"() {
        given:
        def output = yaml.emit(value, 'reference')
        int size = output.getBytes(StandardCharsets.UTF_8).length

        expect:
        configured(KlumYamlLimits.builder().withOutputBytes(size)).emit(value, 'at limit') == output

        when:
        configured(KlumYamlLimits.builder().withOutputBytes(size - 1)).emit(value, 'over limit')

        then:
        def limitFailure2 = thrown(KlumYamlException)
        limitFailure2.reason == LIMIT

        where:
        value << ['世界😀', 'a\u007f', [script: 'one\ntwo\n\n'], 'a\u0000b', [:], [1, 2]]
    }

    def "independently enforces depth and scalar allowances at N and N plus one"() {
        given:
        def depth = configured(KlumYamlLimits.builder().withDepth(2))
        def scalar = configured(KlumYamlLimits.builder().withScalarCodePoints(3))

        when:
        def depthBoundary = depth.emit([key: []], 'depth')
        def scalarBoundary = scalar.emit(['世界😀': '世界😀'], 'scalar')

        then:
        depthBoundary == 'key: []\n'
        yaml.parse(scalarBoundary, 'scalar') == ['世界😀': '世界😀']

        when:
        depth.emit([key: ['nested']], 'depth')

        then:
        def limitFailure3 = thrown(KlumYamlException)
        limitFailure3.reason == LIMIT

        when:
        scalar.emit(value, 'scalar')

        then:
        def limitFailure4 = thrown(KlumYamlException)
        limitFailure4.reason == LIMIT

        where:
        value << ['世界😀x', ['世界😀x': 'ok'], 1000, -100]
    }

    def "enforces decimal scale and adjusted magnitude before expansion"() {
        given:
        def codec = configured(KlumYamlLimits.builder().withScalarCodePoints(12))
        def admitted = new BigDecimal('1E+12')

        expect:
        codec.parse(codec.emit(admitted, 'boundary'), 'boundary') == admitted

        when:
        codec.emit(value, 'out of bounds')

        then:
        def limitFailure5 = thrown(KlumYamlException)
        limitFailure5.reason == LIMIT

        where:
        value << [new BigDecimal('1E+13'), new BigDecimal('1E-13'), new BigDecimal('12E+12'),
                  new BigDecimal(BigInteger.ONE, Integer.MIN_VALUE),
                  new BigDecimal(BigInteger.ZERO, Integer.MAX_VALUE)]
    }

    def "checks binary scale at the exact subnormal boundary"() {
        given:
        def allowed = configured(KlumYamlLimits.builder().withScalarCodePoints(1074))
        def limited = configured(KlumYamlLimits.builder().withScalarCodePoints(1073))

        expect:
        allowed.parse(allowed.emit(Double.MIN_VALUE, 'subnormal'), 'read') == new BigDecimal(Double.MIN_VALUE)

        when:
        limited.emit(Double.MIN_VALUE, 'subnormal')

        then:
        def failure = thrown(KlumYamlException)
        failure.reason == LIMIT
        failure.message.startsWith('Decimal scale')
    }

    def "accepts the minimum and maximum configured output allowance"() {
        expect:
        KlumYamlLimits.builder().withOutputBytes(limit).build().outputBytes == limit

        where:
        limit << [1, 8 * 1024 * 1024]
    }

    def "rejects output allowance overrides outside the supported range"() {
        when:
        KlumYamlLimits.builder().withOutputBytes(limit)

        then:
        def failure = thrown(IllegalArgumentException)
        failure.message.startsWith('outputBytes')

        where:
        limit << [0, 8 * 1024 * 1024 + 1]
    }

    def "bounds both integer and decimal tokens at the scalar limit"() {
        given:
        def codec = configured(KlumYamlLimits.builder().withScalarCodePoints(3))

        expect:
        codec.parse(codec.emit(admitted, 'numeric boundary'), 'read') == admitted

        when:
        codec.emit(rejected, 'numeric overflow')

        then:
        def failure = thrown(KlumYamlException)
        failure.operation == EMIT
        failure.reason == LIMIT
        failure.message.startsWith('Numeric token')

        where:
        admitted              | rejected
        new BigInteger('999') | new BigInteger('1000')
        new BigInteger('999') | new BigInteger('9999')
        new BigDecimal('9.9') | new BigDecimal('9.99')
    }

    def "builder captures output limits and a codec has independent concurrent budgets"() {
        given:
        def builder = KlumYamlLimits.builder().withOutputBytes(12).withNodes(3)
        def codec = configured(builder)
        def tiny = configured(builder.withOutputBytes(1))
        int workers = 4
        def executor = Executors.newFixedThreadPool(workers)
        def start = new CyclicBarrier(workers)

        when:
        def futures = (1..workers).collect { worker ->
            executor.submit({
                start.await(10, TimeUnit.SECONDS)
                16.times { index ->
                    def tree = [id: worker * 16 + index]
                    assert codec.parse(codec.emit(tree, 'parallel'), 'parallel') == tree
                }
                true
            } as Callable<Boolean>)
        }

        then:
        futures.every { it.get(10, TimeUnit.SECONDS) }
        codec.emit([id: 1], 'captured') == 'id: 1\n'

        when:
        tiny.emit([id: 1], 'over limit')

        then:
        def limitFailure6 = thrown(KlumYamlException)
        limitFailure6.reason == LIMIT

        cleanup:
        executor.shutdownNow()
    }

    private static Object nested(String key, int depth, Object leaf) {
        depth.times { leaf = [(key): leaf] }
        leaf
    }

    private static KlumYaml configured(KlumYamlLimits.Builder builder) {
        KlumYaml.builder().withLimits(builder.build()).build()
    }

    private static List mappingOrders(Object value) {
        if (value instanceof Map) {
            return [value.keySet().toList()] + value.values().collectMany { mappingOrders(it) }
        }
        if (value instanceof List) {
            return value.collectMany { mappingOrders(it) }
        }
        []
    }
}
