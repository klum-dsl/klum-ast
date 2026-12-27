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

import com.blackbuild.klum.ast.runtime.SchemaCompilerProvenance
import com.blackbuild.klum.ast.runtime.generated.GeneratedSchema
import com.blackbuild.klum.ast.runtime.generated.SchemaProvenance
import org.codehaus.groovy.control.MultipleCompilationErrorsException
import spock.lang.Issue
import spock.lang.See
import spock.lang.Tag

@Issue('1227')
class GeneratedSchemaProvenanceTest extends AbstractDSLSpec {

    @Tag('documentary')
    @See('https://github.com/klum-dsl/klum-ast/blob/master/docs/user/Schema-Provenance.md#generated-compiler-provenance')
    def 'each transformed Schema declares its own compiler provenance'() {
        when:
        createClass('''
            package provenance
            @DSL abstract class Service { String name }
            @DSL class WebService extends Service { int port }
            @DSL class Catalog { List<Service> services }
            @DSL interface ServiceContract { }
            class PlainDomainApi { }
        ''')

        then:
        ['Service', 'WebService', 'Catalog'].every { name ->
            Class<?> type = getClass('provenance.' + name)
            def provenance = SchemaCompilerProvenance.findDeclared(type).orElseThrow()
            type.getDeclaredAnnotationsByType(SchemaProvenance).size() == 1 &&
                    type.getDeclaredAnnotation(GeneratedSchema) == null && provenance.format() == 1 &&
                    provenance.compilerVersion() == System.getProperty('klumVersion')
        }
        loader.loadedClasses.findAll { !(it.name in ['provenance.Service', 'provenance.WebService', 'provenance.Catalog']) }.every { type ->
            SchemaCompilerProvenance.findDeclared(type).isEmpty()
        }
        getClass('provenance.WebService').Create.With { name 'web'; port 8080 }.port == 8080
    }

    def 'handwritten #marker cannot replace compiler-owned provenance'() {
        when:
        createClass("""
            import com.blackbuild.klum.ast.runtime.generated.$marker
            @DSL @$marker(format = 1, compilerVersion = 'consumer-project')
            class Service { }
        """)

        then:
        MultipleCompilationErrorsException error = thrown()
        error.message.contains("$marker is compiler-owned metadata; remove the handwritten marker")

        where:
        marker << ['GeneratedSchema', 'SchemaProvenance']
    }

    def 'annotation propagation cannot fabricate #marker'() {
        when:
        createClass("""
            import com.blackbuild.klum.ast.runtime.generated.$marker
            import java.lang.annotation.*
            @Target(ElementType.TYPE)
            @PropagateAnnotation($marker)
            @interface Domain { }
            @DSL @Domain class Service { }
        """)

        then:
        MultipleCompilationErrorsException error = thrown()
        error.message.contains('has no default')

        where:
        marker << ['GeneratedSchema', 'SchemaProvenance']
    }
}
