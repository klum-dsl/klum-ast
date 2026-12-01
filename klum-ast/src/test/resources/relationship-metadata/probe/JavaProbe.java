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
package fixture.probe;
import fixture.annotation.Binding;
import com.blackbuild.klum.ast.Validate;
import com.blackbuild.klum.ast.runtime.KlumSchemaSupport;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationResult;
import java.lang.annotation.Annotation;
import java.util.Optional;
import java.util.Set;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationIssue;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationOrigin;
import com.blackbuild.klum.ast.runtime.KlumBuilder;
import com.blackbuild.klum.ast.runtime.KlumBuilderSupport;
import com.blackbuild.klum.ast.runtime.KlumObjectSupport;
import com.blackbuild.klum.ast.runtime.KlumSchemaRelationship;
import com.blackbuild.klum.ast.runtime.KlumModelException;

public final class JavaProbe {
    private static KlumBuilderSupport.Structure<?> retained;
    private static KlumSchemaRelationship declaration;
    public static int reads;

    public static <T> Class<T> modelType(KlumBuilder<T> builder) {
        Class<T> type = KlumBuilderSupport.of(builder).getModelType();
        KlumBuilder<?> erased = builder;
        require(KlumBuilderSupport.of(erased).getModelType() == type, "Erased Model type");
        return type;
    }

    public static <T> void live(KlumBuilder<T> builder) {
        require(modelType(builder).getName().equals("fixture.leaf.Child"), "Java concrete subtype");
        KlumBuilderSupport<T> support = KlumBuilderSupport.of(builder);
        KlumBuilderSupport.Structure<T> structure = support.getStructure();
        Optional<KlumSchemaRelationship> relationship = structure.getOwningRelationship();
        Optional<Binding> binding = structure.getOwningRelationshipAnnotation(Binding.class);
        require(binding.orElseThrow().value().equals("inherited"), "Java live annotation");
        require(relationship.orElseThrow().getAnnotation(Binding.class).equals(binding), "Java descriptor annotation");
        require(structure.getOwningRelationshipAnnotation(Deprecated.class).isEmpty(), "Java missing annotation");
        retained = structure;
        declaration = relationship.orElseThrow();
        KlumSchemaSupport.getKlumValidation().issue("early artifact consumer finding", Validate.Level.WARNING);
        reads++;
    }

    public static <T> KlumSchemaRelationship completed(T model, Class<?> declaringClass) {
        KlumObjectSupport<T> support = KlumObjectSupport.of(model);
        KlumObjectSupport.Structure<T> structure = support.getStructure();
        Optional<Binding> binding = structure.getOwningRelationshipAnnotation(Binding.class);
        KlumSchemaRelationship relationship = structure.getOwningRelationship().orElseThrow();
        require(binding.orElseThrow().value().equals("inherited"), "Java completed annotation");
        require(relationship.getDeclaringClass() == declaringClass, "Original declaring Schema");
        require(relationship.getName().equals("child"), "Inherited field name");
        require(relationship.equals(declaration) && relationship.hashCode() == declaration.hashCode(), "Declaration equality");
        require(structure.getOwningRelationshipAnnotation(Deprecated.class).isEmpty(), "Completed missing annotation");
        require(relationship.getAnnotation(Deprecated.class).isEmpty(), "Descriptor missing annotation");
        require(structure.getDirectOwners().isEmpty(), "Metadata independent of Owner values");
        KlumValidationResult result = support.getValidation().getResult();
        Optional<Class<?>> modelType = result.getModelType();
        Optional<KlumSchemaRelationship> incoming = result.getOwningRelationship();
        require(modelType.orElseThrow() == model.getClass(), "Concrete completed result Class identity");
        require(incoming.orElseThrow().equals(relationship), "Stored incoming declaration identity");
        require(result.getIssues().size() == 2, "Early finding plus inherited field finding");
        KlumValidationIssue field = result.getIssues().stream().filter(issue -> issue.getMember().equals("cron")).findFirst().orElseThrow();
        Set<KlumValidationOrigin> origins = field.getOrigins();
        KlumValidationOrigin origin = origins.iterator().next();
        require(origins.size() == 1 && origin.getKind() == KlumValidationOrigin.Kind.FIELD, "Java field origin");
        require(origin.getDeclaringClass().orElseThrow() == model.getClass().getSuperclass(), "Java exact declaring Class identity");
        require(origin.getMemberName().orElseThrow().equals("cron"), "Java declaring member");
        require(origin.getReportTarget().isEmpty() && origin.getRelationshipConstraintType().isEmpty(), "Java absent unrelated facts");
        KlumValidationIssue early = result.getIssues().stream().filter(issue -> issue != field).findFirst().orElseThrow();
        require(early.getOrigins().equals(Set.of(KlumValidationOrigin.explicitReport(KlumValidationOrigin.ReportTarget.CURRENT))), "Java early reporter origin");
        require(result == support.getValidation().getResult(), "Stored result identity");
        require(support.getValidation().verify().get(0) == result, "Stored verification identity");
        KlumValidationResult legacy = new KlumValidationResult("external");
        require(legacy.getModelType().isEmpty() && legacy.getOwningRelationship().isEmpty(), "Legacy context absence");
        require(origin.getBeanConstraintType().isEmpty(), "Java non-Bean absence");
        return relationship;
    }

    public static KlumValidationIssue importedCron(KlumValidationResult result, Class<?> modelClass,
                                                  Class<?> owningSchema, Class<?> fieldSchema,
                                                  Class<? extends Annotation> constraintType) {
        require(result.getModelType().orElseThrow() == modelClass, "Captured Model Class identity");
        KlumSchemaRelationship incoming = result.getOwningRelationship().orElseThrow();
        require(incoming.getDeclaringClass() == owningSchema && incoming.getName().equals("child"),
                "Captured immediate owning declaration");

        KlumValidationIssue finding = result.getIssues().stream()
                .filter(issue -> issue.getOrigins().stream()
                        .anyMatch(origin -> origin.getKind() == KlumValidationOrigin.Kind.BEAN_CONSTRAINT))
                .findFirst().orElseThrow();
        Set<KlumValidationOrigin> origins = finding.getOrigins();
        KlumValidationOrigin field = origins.stream().filter(origin -> origin.getKind() == KlumValidationOrigin.Kind.FIELD)
                .findFirst().orElseThrow();
        KlumValidationOrigin bean = origins.stream().filter(origin -> origin.getKind() == KlumValidationOrigin.Kind.BEAN_CONSTRAINT)
                .findFirst().orElseThrow();
        require(field.getDeclaringClass().orElseThrow() == fieldSchema && field.getMemberName().orElseThrow().equals("cron"),
                "Inherited field declaration");
        require(bean.getBeanConstraintType().orElseThrow() == constraintType, "Provider constraint Class identity");
        require(bean.getViolationMessageTemplate().orElseThrow().equals("Field '{requiredField}' must be set"), "Actual template");
        require(bean.getDescriptorMessageTemplate().orElseThrow().equals("Schedule required"), "Descriptor template");
        require(bean.getDeclaringClass().isEmpty() && bean.getMemberName().isEmpty(), "Provider declaration unavailable");
        require(origins.size() == 3 && origins.contains(KlumValidationOrigin.unavailable()), "Comparator-equivalent contributors");

        String diagnostic = incoming.getDeclaringClass().getSimpleName() + "#" + incoming.getName()
                + " → " + field.getDeclaringClass().orElseThrow().getSimpleName() + "#" + field.getMemberName().orElseThrow()
                + " (@" + bean.getBeanConstraintType().orElseThrow().getSimpleName() + ")";
        require(diagnostic.equals("RootBase#child → ChildBase#cron (@CronRequired)"), "Bounded declaration diagnostic");
        return finding;
    }

    public static void expired() {
        require(declaration.getAnnotation(Binding.class).orElseThrow().value().equals("inherited"), "Detached descriptor");
        try {
            retained.getOwningRelationship();
            throw new AssertionError("Expired live view accepted");
        } catch (KlumModelException expected) {
            require(expected.getMessage().contains("active Construction session"), "Expired-view diagnostic");
        }
        try {
            retained.getOwningRelationshipAnnotation(Binding.class);
            throw new AssertionError("Expired annotation query accepted");
        } catch (KlumModelException expected) {
            require(expected.getMessage().contains("active Construction session"), "Expired-annotation diagnostic");
        }
    }

    public static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
