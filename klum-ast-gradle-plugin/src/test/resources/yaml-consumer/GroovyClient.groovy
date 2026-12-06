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
package fixture.yaml.client

import com.blackbuild.klum.ast.yaml.KlumYaml
import fixture.yaml.schema.Service
import groovy.transform.CompileStatic

class GroovyClient {
    @CompileStatic
    static Service statically(KlumYaml yaml) {
        Map<String, ?> body = (Map<String, ?>) yaml.parse('host: yes', 'service.yaml')
        Service.Create.FromStruct('catalog', body, 'service.yaml')
    }

    static Service dynamically(KlumYaml yaml) {
        def tree = yaml.parse('host: yes', 'service.yaml')
        if (!(tree instanceof Map)) throw new IllegalArgumentException('Expected a service mapping')
        Service.Create.With('catalog') {
            applyStruct((Map) tree, 'service.yaml')
        }
    }
}
