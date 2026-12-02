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
package fixture.consumer;
import fixture.annotation.Binding;
import fixture.base.ChildBase;
import fixture.base.RootBase;
import fixture.leaf.CronRequired;
import fixture.leaf.CronRequiredValidator;
import fixture.leaf.ImportValidator;
import fixture.leaf.Child;
import fixture.leaf.Child_DSL;
import fixture.leaf.Root;
import fixture.leaf.Root_DSL;
import fixture.probe.JavaProbe;
import fixture.probe.StaticReader;
import fixture.probe.DynamicReader;
import com.blackbuild.klum.ast.Validate;
import com.blackbuild.klum.ast.runtime.KlumBuilder;
import com.blackbuild.klum.ast.runtime.KlumBuilderSupport;
import com.blackbuild.klum.ast.runtime.KlumObjectSupport;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationException;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationIssue;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationOrigin;
import com.blackbuild.klum.ast.runtime.validation.KlumValidationResult;
import groovy.lang.Closure;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.metadata.ConstraintDescriptor;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

public class Main {
    public static void main(String[] args) throws Exception {
        Root_DSL.Factory factory = Root.Create;
        Root javaRoot = factory.With(new Closure<Void>(null) {
            public Void doCall() {
                Root_DSL.Builder<Root> builder = (Root_DSL.Builder<Root>) getDelegate();
                Child_DSL.Builder<Child> child = builder.child(Child.Create, new Closure<Void>(this) {
                    public Void doCall() {
                        ((Child_DSL.Builder<Child>) getDelegate()).name("java");
                        return null;
                    }
                });
                typedBuilder(child);
                return null;
            }
        });
        Root staticRoot = StaticWriter.create();
        Root dynamicRoot = DynamicWriter.create();
        for (Root root : new Root[] {javaRoot, staticRoot, dynamicRoot}) {
            JavaProbe.completed(root.getChild(), RootBase.class);
            StaticWriter.read(root);
            DynamicWriter.read(root);
            JavaProbe.require(KlumObjectSupport.of(root).getStructure().getOwningRelationship().isEmpty(), "Root absence");
            JavaProbe.require(KlumObjectSupport.of(root).getValidation().getResult().getModelType().orElseThrow() == Root.class, "Root result concrete Class");
            JavaProbe.require(KlumObjectSupport.of(root).getValidation().getResult().getOwningRelationship().isEmpty(), "Root result declaration absent");
            JavaProbe.require(KlumObjectSupport.of(root).getStructure().getOwningRelationshipAnnotation(Binding.class).isEmpty(), "Root annotation absence");
        }
        JavaProbe.require(JavaProbe.reads == 3 && StaticReader.getReads() == 3 && DynamicReader.getReads() == 3, "All live readers ran");
        JavaProbe.require(javaRoot.getChild().getName().equals("java"), "Java Builder setter linkage");
        JavaProbe.require(staticRoot.getChild().getName().equals("static"), "Static Builder setter linkage");
        JavaProbe.require(dynamicRoot.getChild().getName().equals("dynamic"), "Dynamic Builder setter linkage");
        JavaProbe.require(KlumBuilder.class.getDeclaredMethods().length == 2, "Structured application capability");
        for (Class<?> builder : new Class<?>[] {Root_DSL.Builder.class, Child_DSL.Builder.class}) {
            JavaProbe.require(Arrays.stream(builder.getMethods()).noneMatch(method -> Set.of("getModelType", "getStructure", "getOwningRelationship", "getOwningRelationshipAnnotation").contains(method.getName())), "Facade operations leaked onto generated Builder");
        }
        JavaProbe.require(Modifier.isPrivate(RootBase.class.getDeclaredField("child").getModifiers()), "Private owning Schema field");
        JavaProbe.require(RootBase.class.getDeclaredField("child").getAnnotation(Binding.class).value().equals("inherited"), "Exact annotation Class identity");
        JavaProbe.require(Arrays.stream(Child.class.getMethods()).noneMatch(method -> Set.of("getModelType", "getStructure", "getOwningRelationship", "getOwningRelationshipAnnotation").contains(method.getName())), "Metadata properties leaked onto Model");
        for (Class<?> surface : new Class<?>[] {Root_DSL.Factory.class, Root_DSL.Builder.class, Child_DSL.Builder.class,
                KlumBuilderSupport.class, KlumBuilderSupport.Structure.class, KlumObjectSupport.Structure.class}) {
            for (Method method : surface.getMethods()) {
                JavaProbe.require(!method.getGenericReturnType().getTypeName().contains(".internal."), "Internal public return type");
                JavaProbe.require(Arrays.stream(method.getGenericParameterTypes()).noneMatch(type -> type.getTypeName().contains(".internal.")), "Internal public parameter type");
            }
        }
        qualifyCapturedValidation();
        JavaProbe.expired();
        System.out.println("metadata-consumers=true");
    }
    private static void qualifyCapturedValidation() throws Exception {
        Child child = StaticWriter.importedChild();
        var validation = KlumObjectSupport.of(child).getValidation();
        KlumValidationResult stored = validation.getResult();
        KlumValidationResult result = capture(stored);
        JavaProbe.require(result == stored, "Exception retains the stored result");
        KlumValidationIssue cron = readCaptured(result);
        StaticReader.captured(result, Child.class, RootBase.class, CronRequired.class);
        DynamicReader.captured(result, Child.class, RootBase.class, CronRequired.class);
        KlumValidationIssue unavailable = checkControls(result);
        Exception cause = unavailable.getException();
        JavaProbe.require(capture(validation.getResult()) == result && readCaptured(result) == cron
                && checkControls(result) == unavailable && unavailable.getException() == cause, "Repeated reads preserve identity");

        for (int attempt = 0; attempt < 2; attempt++) {
            List<KlumValidationResult> verified = validation.verify();
            JavaProbe.require(verified.size() == 1 && verified.get(0) == result, "Verify returns the stored result");
            JavaProbe.require(readCaptured(verified.get(0)) == cron && checkControls(result) == unavailable,
                    "Verify preserves issue identity, severity and suppression");
        }
        JavaProbe.require(CronRequiredValidator.getRejected() == 1 && ImportValidator.getRuns() == 1,
                "Repeated verify does not rerun Bean or SPI validation");

        Object[] restored = roundTrip(new Object[] {child, result, cron, unavailable});
        KlumValidationResult restoredResult = (KlumValidationResult) restored[1];
        JavaProbe.require(KlumObjectSupport.of((Child) restored[0]).getValidation().getResult() == restoredResult,
                "Restored Model still owns the stored result");
        JavaProbe.require(readCaptured(restoredResult) == restored[2] && checkControls(restoredResult) == restored[3],
                "Restored result retains its issues and contributes the same facts");
        JavaProbe.require(CronRequiredValidator.getRejected() == 1 && ImportValidator.getRuns() == 1,
                "Reading, verifying and restoring never rerun validation");
    }

    private static KlumValidationResult capture(KlumValidationResult result) {
        try {
            result.throwOn(Validate.Level.WARNING);
            throw new AssertionError("Expected a completed validation failure");
        } catch (KlumValidationException failure) {
            JavaProbe.require(failure.getValidationResults().size() == 1, "Expected one captured result");
            return failure.getValidationResults().get(0);
        }
    }

    private static KlumValidationIssue readCaptured(KlumValidationResult result) {
        return JavaProbe.importedCron(result, Child.class, RootBase.class, ChildBase.class, CronRequired.class);
    }

    private static KlumValidationIssue checkControls(KlumValidationResult result) {
        List<KlumValidationIssue> issues = List.copyOf(result.getIssues());
        // The core, Bean and legacy contributors produce one warning; the lower-level SPI issue is suppressed.
        JavaProbe.require(issues.size() == 4 && result.getMaxLevel() == Validate.Level.WARNING
                && issues.stream().allMatch(issue -> issue.getLevel() == Validate.Level.WARNING), "Legacy count and severity");
        List<KlumValidationIssue> cronIssues = issues.stream().filter(issue -> issue.getMember().equals("cron")).toList();
        JavaProbe.require(cronIssues.stream().map(KlumValidationIssue::getMessage).toList().equals(
                List.of("Field 'cron' must be set", "Importer check failed", "Review the import settings")), "Legacy comparator order");
        KlumValidationIssue unavailable = cronIssues.get(1);
        JavaProbe.require(unavailable.getOrigins().equals(Set.of(KlumValidationOrigin.unavailable())), "Legacy provenance unavailable");
        JavaProbe.require(unavailable.getException() instanceof IllegalStateException
                && unavailable.getException().getMessage().equals("Missing import settings"), "Stored producer exception");
        KlumValidationIssue explicit = cronIssues.get(2);
        JavaProbe.require(explicit.getOrigins().equals(Set.of(KlumValidationOrigin.explicitReport(KlumValidationOrigin.ReportTarget.CURRENT))),
                "Explicit report at a declared field stays explicit");
        return unavailable;
    }

    private static Object[] roundTrip(Object[] values) throws IOException, ClassNotFoundException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream stream = new ObjectOutputStream(bytes) {
            { enableReplaceObject(true); }

            @Override
            protected Object replaceObject(Object value) throws IOException {
                if (value instanceof KlumBuilder<?> || value instanceof Annotation
                        || value instanceof ConstraintValidator<?, ?> || value instanceof ConstraintViolation<?>
                        || value instanceof ConstraintDescriptor<?>
                        || (value != null && value.getClass().getName().startsWith("org.hibernate.validator."))) {
                    throw new InvalidObjectException("Builder, annotation instance or live provider entered the object stream");
                }
                return value;
            }
        }) {
            stream.writeObject(values);
        }
        try (ObjectInputStream stream = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            return (Object[]) stream.readObject();
        }
    }

    private static void typedBuilder(Child_DSL.Builder<Child> builder) {
        KlumBuilder<Child> marker = builder;
        KlumBuilderSupport<Child> support = KlumBuilderSupport.of(marker);
        Class<Child> type = support.getModelType();
        JavaProbe.require(type == Child.class, "Exact typed Java Model class before OWNER");
        JavaProbe.require(StaticReader.modelType(marker) == Child.class, "Exact static Groovy Model class before OWNER");
        JavaProbe.require(support.getStructure() != null, "Public generated Builder generic linkage");
    }
}
