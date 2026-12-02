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
package fixture.leaf
import com.blackbuild.klum.ast.DSL
import com.blackbuild.klum.ast.PostTree
import com.blackbuild.klum.ast.Validate
import com.blackbuild.klum.ast.runtime.KlumSchemaSupport
import com.blackbuild.klum.ast.runtime.validation.InstanceValidator
import com.blackbuild.klum.ast.runtime.validation.KlumValidationIssue
import com.blackbuild.klum.ast.runtime.validation.KlumValidationResult
import com.blackbuild.klum.ast.validation.bean.Level
import fixture.base.ChildBase
import fixture.base.RootBase
import groovy.transform.CompileStatic
import jakarta.validation.Constraint
import jakarta.validation.ConstraintValidator
import jakarta.validation.ConstraintValidatorContext
import jakarta.validation.Payload

import java.lang.annotation.ElementType
import java.lang.annotation.Retention
import java.lang.annotation.RetentionPolicy
import java.lang.annotation.Target

@DSL
@CronRequired(payload = Level.WARNING)
class Child extends ChildBase {
    @PostTree
    void reportImportFinding() {
        if (name != 'imported') return
        def reporter = KlumSchemaSupport.getKlumValidation()
        reporter.issueAt('cron', 'Review the import settings', Validate.Level.WARNING)
        reporter.suppressOn('cron', Validate.Level.INFO)
    }
}

@DSL class Root extends RootBase {}

@Constraint(validatedBy = CronRequiredValidator)
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@interface CronRequired {
    String message() default 'Schedule required'
    String requiredField() default 'cron'
    Class<?>[] groups() default []
    Class<? extends Payload>[] payload() default []
}

@CompileStatic
class CronRequiredValidator implements ConstraintValidator<CronRequired, Child> {
    static int rejected

    @Override
    boolean isValid(Child child, ConstraintValidatorContext context) {
        if (child.name != 'imported' || child.cron) return true
        rejected++
        context.disableDefaultConstraintViolation()
        context.buildConstraintViolationWithTemplate("Field '{requiredField}' must be set")
                .addPropertyNode('cron').addConstraintViolation()
        false
    }
}

@CompileStatic
class ImportValidator implements InstanceValidator {
    static int runs

    @Override
    void validateInstance(Object model, KlumValidationResult result) {
        if (!(model instanceof Child)) return
        if (((Child) model).name != 'imported') return
        runs++
        String source = result.breadcrumbPath
        result.addIssue(new KlumValidationIssue(source, 'cron', "Field 'cron' must be set", null, Validate.Level.WARNING))
        result.addIssue(new KlumValidationIssue(source, 'cron', 'Importer check failed',
                new IllegalStateException('Missing import settings'), Validate.Level.WARNING))
        result.addIssue(new KlumValidationIssue(source, 'cron', 'Suppressed importer detail', null, Validate.Level.INFO))
    }
}
