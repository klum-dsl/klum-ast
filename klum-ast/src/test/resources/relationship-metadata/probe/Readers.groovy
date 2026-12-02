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
package fixture.probe
import fixture.annotation.Binding
import groovy.transform.CompileStatic
import com.blackbuild.klum.ast.runtime.KlumBuilder
import com.blackbuild.klum.ast.runtime.KlumBuilderSupport
import com.blackbuild.klum.ast.runtime.KlumObjectSupport
import com.blackbuild.klum.ast.runtime.KlumSchemaRelationship
import com.blackbuild.klum.ast.runtime.validation.KlumValidationResult
import com.blackbuild.klum.ast.runtime.validation.KlumValidationIssue
import com.blackbuild.klum.ast.runtime.validation.KlumValidationOrigin
import java.util.Optional

@CompileStatic
class StaticReader {
    static int reads
    static <T> Class<T> modelType(KlumBuilder<T> builder) {
        Class<T> type = KlumBuilderSupport.of(builder).modelType
        KlumBuilder<?> erased = builder
        assert KlumBuilderSupport.of(erased).modelType == type
        type
    }
    static <T> void live(KlumBuilder<T> builder) {
        assert modelType(builder).name == "fixture.leaf.Child"
        KlumBuilderSupport<T> support = KlumBuilderSupport.of(builder)
        KlumBuilderSupport.Structure<T> structure = support.structure
        Optional<KlumSchemaRelationship> relationship = structure.owningRelationship
        Optional<Binding> binding = structure.getOwningRelationshipAnnotation(Binding)
        assert binding.orElseThrow().value() == 'inherited'
        assert relationship.orElseThrow().getAnnotation(Binding) == binding
        assert !structure.getOwningRelationshipAnnotation(Deprecated).present
        reads++
    }
    static <T> void completed(T model) {
        KlumObjectSupport<T> support = KlumObjectSupport.of(model)
        KlumObjectSupport.Structure<T> structure = support.structure
        Optional<KlumSchemaRelationship> relationship = structure.owningRelationship
        Optional<Binding> binding = structure.getOwningRelationshipAnnotation(Binding)
        assert relationship.orElseThrow().getAnnotation(Binding) == binding
        assert binding.orElseThrow().value() == 'inherited'
        assert !structure.getOwningRelationshipAnnotation(Deprecated).present
        KlumValidationResult result = support.validation.result
        Optional<Class<?>> modelType = result.modelType
        Optional<KlumSchemaRelationship> incoming = result.owningRelationship
        assert modelType.orElseThrow() == model.getClass()
        assert incoming.orElseThrow() == relationship.orElseThrow()
        assert support.validation.result.is(result)
        KlumValidationIssue field = result.issues.find { it.member == 'cron' }
        Set<KlumValidationOrigin> origins = field.origins
        KlumValidationOrigin origin = origins.iterator().next()
        assert origins.size() == 1 && origin.kind == KlumValidationOrigin.Kind.FIELD
        Optional<Class<?>> declaringClass = origin.declaringClass
        assert declaringClass.orElseThrow().is(model.getClass().superclass)
        assert origin.memberName.orElseThrow() == 'cron'
        assert origin.reportTarget.empty && origin.relationshipConstraintType.empty
        assert origin.beanConstraintType.empty
    }

    static void captured(KlumValidationResult result, Class<?> modelClass, Class<?> owningSchema, Class<?> constraintType) {
        assert result.modelType.orElseThrow().is(modelClass)
        KlumSchemaRelationship incoming = result.owningRelationship.orElseThrow()
        assert incoming.declaringClass.is(owningSchema)
        assert incoming.name == 'child'
        KlumValidationOrigin bean = result.issues.collectMany { it.origins }.find {
            it.kind == KlumValidationOrigin.Kind.BEAN_CONSTRAINT
        }
        assert bean.beanConstraintType.orElseThrow().is(constraintType)
        assert bean.violationMessageTemplate.orElseThrow() == "Field '{requiredField}' must be set"
        assert bean.descriptorMessageTemplate.orElseThrow() == 'Schedule required'
        assert bean.declaringClass.empty && bean.memberName.empty
    }
}

class DynamicReader {
    static int reads
    static void live(builder) {
        def structure = KlumBuilderSupport.of(builder).structure
        def binding = structure.getOwningRelationshipAnnotation(Binding)
        assert structure.owningRelationship.orElseThrow().getAnnotation(Binding) == binding
        assert binding.orElseThrow().value() == 'inherited'
        assert !structure.getOwningRelationshipAnnotation(Deprecated).present
        reads++
    }
    static void completed(model) {
        def structure = KlumObjectSupport.of(model).structure
        assert structure.getOwningRelationshipAnnotation(Binding).orElseThrow().value() == 'inherited'
        assert structure.owningRelationship.orElseThrow().name == 'child'
        def saved = KlumObjectSupport.of(model).validation.result
        assert saved.modelType.orElseThrow().is(model.class)
        def field = saved.issues.find { it.member == 'cron' }
        def origin = field.origins.first()
        assert origin.kind == KlumValidationOrigin.Kind.FIELD
        assert origin.declaringClass.orElseThrow().is(model.class.superclass)
        assert origin.memberName.orElseThrow() == 'cron'
        assert origin.reportTarget.empty && origin.relationshipConstraintType.empty
        assert origin.beanConstraintType.empty
        assert saved.owningRelationship.orElseThrow() == structure.owningRelationship.orElseThrow()
        assert !structure.getOwningRelationshipAnnotation(Deprecated).present
    }

    static void captured(result, modelClass, owningSchema, constraintType) {
        assert result.modelType.orElseThrow().is(modelClass)
        def incoming = result.owningRelationship.orElseThrow()
        assert incoming.declaringClass.is(owningSchema)
        assert incoming.name == 'child'
        def bean = result.issues.collectMany { it.origins }.find {
            it.kind == KlumValidationOrigin.Kind.BEAN_CONSTRAINT
        }
        assert bean.beanConstraintType.orElseThrow().is(constraintType)
        assert bean.violationMessageTemplate.orElseThrow() == "Field '{requiredField}' must be set"
        assert bean.descriptorMessageTemplate.orElseThrow() == 'Schedule required'
        assert bean.declaringClass.empty && bean.memberName.empty
    }
}
