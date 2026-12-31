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
package fixture.consumer

import com.blackbuild.klum.ast.runtime.KlumConstruction
import com.blackbuild.klum.ast.runtime.KlumModelException
import com.blackbuild.klum.ast.runtime.StructuredInputFailure
import fixture.recipe.Application
import fixture.recipe.Environment
import fixture.recipe.Service
import groovy.transform.CompileStatic

@CompileStatic class StaticStructClient {
    static List<Application> create(Environment selected) {
        Map<String, String> body = [service: 'struct']
        Map<String, String> document = [name: 'orders', service: 'struct']
        [Application.Create.FromStruct(document) { assert service == 'struct'; environment selected; service 'orders' },
         Application.Create.FromStruct(document, 'static.yml') { assert service == 'struct'; environment selected; service 'orders' },
         Application.Create.FromStruct('orders', body) { assert service == 'struct'; environment selected; service 'orders' },
         Application.Create.FromStruct('orders', body, 'static.yml') { assert service == 'struct'; environment selected; service 'orders' }]
    }

    static List<Environment> unkeyed() {
        [Environment.Create.FromStruct([region: 'struct']) { assert region == 'struct'; region 'overlay' },
         Environment.Create.FromStruct([region: 'struct'], 'static.yml') { assert region == 'struct'; region 'overlay' }]
    }

    static Service initializeRoot() {
        KlumConstruction.withRootInitializer(Service.Create, { root ->
            root.region 'host-region'
        }) {
            Service.Create.FromStruct([region: 'authored-region'])
        }
    }

    static Environment withDeferredVerification() {
        KlumConstruction.withoutAutomaticVerification {
            Environment.Create.FromStruct([:])
        }
    }

    static StructuredInputFailure rejectedRegion() {
        try {
            Environment.Create.FromStruct([region: 42], 'static.yml')
        } catch (KlumModelException failure) {
            return failure.getStructuredInputFailure()
        }
        throw new AssertionError('Expected invalid region to fail')
    }
}
class DynamicStructClient {
    static List<Application> create(Environment selected) {
        Map body = [service: 'struct']
        Map document = [name: 'orders', service: 'struct']
        [Application.Create.FromStruct(document) { assert service == 'struct'; environment selected; service 'orders' },
         Application.Create.FromStruct(document, 'dynamic.yml') { assert service == 'struct'; environment selected; service 'orders' },
         Application.Create.FromStruct('orders', body) { assert service == 'struct'; environment selected; service 'orders' },
         Application.Create.FromStruct('orders', body, 'dynamic.yml') { assert service == 'struct'; environment selected; service 'orders' }]
    }

    static List<Environment> unkeyed() {
        [Environment.Create.FromStruct([region: 'struct']) { assert region == 'struct'; region 'overlay' },
         Environment.Create.FromStruct([region: 'struct'], 'dynamic.yml') { assert region == 'struct'; region 'overlay' }]
    }

    static Service initializeRoot() {
        KlumConstruction.withRootInitializer(Service.Create, { root ->
            root.region 'host-region'
        }) {
            Service.Create.FromStruct([region: 'authored-region'])
        }
    }

    static Environment withDeferredVerification() {
        KlumConstruction.withoutAutomaticVerification {
            Environment.Create.FromStruct([:])
        }
    }

    static StructuredInputFailure rejectedRegion() {
        try {
            Environment.Create.FromStruct([region: 42], 'dynamic.yml')
        } catch (KlumModelException failure) {
            return failure.structuredInputFailure
        }
        throw new AssertionError('Expected invalid region to fail')
    }
}
