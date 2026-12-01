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
package com.blackbuild.klum.ast.validation.bean.internal;

import com.blackbuild.klum.ast.Validate;
import com.blackbuild.klum.ast.validation.bean.Level;
import com.blackbuild.klum.ast.runtime.validation.InstanceValidator;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationIssue;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationOrigin;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationResult;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.metadata.ConstraintDescriptor;
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;

import java.util.Comparator;
import java.util.Objects;
import java.util.Set;

public class JSR380Validator implements InstanceValidator {
    private KlumValidationResult validationResult;

    @Override
    public void validateInstance(Object instance, KlumValidationResult validationResult) {
        this.validationResult = validationResult;
        try (ValidatorFactory factory = Validation.byDefaultProvider()
                .configure()
                .messageInterpolator(new ParameterMessageInterpolator())
                .buildValidatorFactory()) {
            Validator validator = factory.getValidator();

            Set<ConstraintViolation<Object>> defaultValidationResults = validator.validate(instance);
            defaultValidationResults.stream()
                    .map(this::mapViolationToResult)
                    .forEach(validationResult::addIssue);
        }
    }

    private KlumValidationIssue mapViolationToResult(ConstraintViolation<Object> violation) {
        ConstraintDescriptor<?> descriptor = violation.getConstraintDescriptor();
        Validate.Level level = descriptor.getPayload()
                .stream()
                .map(Level::getLevelForPayload)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(Validate.Level.ERROR);
        return new KlumValidationIssue(
                validationResult.getBreadcrumbPath(),
                violation.getPropertyPath().toString(),
                violation.getMessage(),
                null,
                level,
                KlumValidationOrigin.beanConstraint(descriptor.getAnnotation().annotationType(),
                        violation.getMessageTemplate(), descriptor.getMessageTemplate()));
    }
}
