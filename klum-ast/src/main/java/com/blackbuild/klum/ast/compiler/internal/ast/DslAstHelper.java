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
package com.blackbuild.klum.ast.compiler.internal.ast;

import com.blackbuild.klum.ast.Field;
import com.blackbuild.klum.ast.FieldType;
import com.blackbuild.klum.ast.KlumGenerated;
import com.blackbuild.klum.ast.runtime.generated.GeneratedBreadcrumbs;
import com.blackbuild.klum.ast.runtime.generated.GeneratedKlumBuilder;
import com.blackbuild.klum.ast.runtime.generated.SchemaBuilderMetadata;
import com.blackbuild.klum.ast.runtime.internal.LanguageHelper;
import com.blackbuild.klum.ast.layer3.LinkTo;
import com.blackbuild.klum.ast.compiler.internal.common.CommonAstHelper;
import groovyjarjarasm.asm.Opcodes;
import org.codehaus.groovy.ast.*;
import org.codehaus.groovy.ast.expr.*;
import org.codehaus.groovy.ast.tools.GenericsUtils;
import org.codehaus.groovy.classgen.Verifier;
import org.codehaus.groovy.control.SourceUnit;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.blackbuild.klum.ast.compiler.internal.common.CommonAstHelper.*;
import static org.codehaus.groovy.ast.tools.GeneralUtils.*;

/**
 * Created by stephan on 05.12.2016.
 */
public class DslAstHelper {

    private static final String KEY_FIELD_METADATA_KEY = DSLASTTransformation.class.getName() + ".keyfield";
    private static final String OWNER_FIELD_METADATA_KEY = DSLASTTransformation.class.getName() + ".ownerfield";
    private static final String ELEMENT_NAME_METADATA_KEY = DSLASTTransformation.class.getName() + ".elementName";
    private static final String MODEL_CLASS_METADATA_KEY = DSLASTTransformation.class.getName() + ".modelclass";
    public static final ClassNode KLUM_GENERATED_CLASSNODE = ClassHelper.make(KlumGenerated.class);
    static final ClassNode SCHEMA_BUILDER_METADATA = ClassHelper.make(SchemaBuilderMetadata.class);

    private static final String DELAYED_ACTIONS_METADATA_KEY = DSLASTTransformation.class.getName() + ".delayedActions";
    private static final ClassNode GENERATED_BREADCRUMBS = ClassHelper.make(GeneratedBreadcrumbs.class);

    private DslAstHelper() {}

    /**
     * Checks only the exact binary name a generator is about to emit. Other nested
     * names, including underscore-prefixed helpers, remain available to schemas.
     * Compiler-added metadata has no source position. Keep the existing compiler checks
     * for conflicts between generated types, and report a rename for source declarations.
     */
    public static String checkedGeneratedInnerClassName(ClassNode owner, String binaryName, String purpose) {
        owner.getInnerClasses().forEachRemaining(inner -> {
            if (!inner.getName().equals(binaryName)) return;
            boolean generated = inner.getAnnotations().stream()
                    .filter(annotation -> annotation.getLineNumber() < 0)
                    .map(AnnotationNode::getClassNode)
                    .anyMatch(type -> type.equals(KLUM_GENERATED_CLASSNODE) || type.equals(SCHEMA_BUILDER_METADATA));
            if (generated) return;
            addCompileError("Nested type '" + binaryName + "' is reserved for generated KlumAST "
                    + purpose + ". Rename this nested type.", inner);
        });
        return binaryName;
    }

    public static boolean isDSLObject(ClassNode classNode) {
        if (classNode == null) return false;
        return CommonAstHelper.getAnnotation(classNode, DSLASTTransformation.DSL_CONFIG_ANNOTATION) != null;
    }

    public static ClassNode getHighestAncestorDSLObject(ClassNode target) {
        return getHierarchyOfDSLObjectAncestors(target).getFirst();
    }

    public static Deque<ClassNode> getHierarchyOfDSLObjectAncestors(ClassNode target) {
        return getHierarchyOfDSLObjectAncestors(new ArrayDeque<>(), target);
    }

    private static Deque<ClassNode> getHierarchyOfDSLObjectAncestors(Deque<ClassNode> hierarchy, ClassNode target) {
        if (!isDSLObject(target)) return hierarchy;

        hierarchy.addFirst(target);
        return getHierarchyOfDSLObjectAncestors(hierarchy, target.getSuperClass());
    }

    public static Stream<FieldNode> getFieldsOfDslHierarchy(ClassNode target) {
        return getHierarchyOfDSLObjectAncestors(target).stream().flatMap(classNode -> classNode.getFields().stream());
    }

    public static ClassNode getBuilderClassOf(ClassNode classNode) {
        if (!isDSLObject(classNode))
            return null;

        // DSL interfaces have no generated concrete Builder of their own. Relationship
        // fields still hold the common Builder abstraction until a concrete subtype is chosen.
        if (classNode.isInterface())
            return GenericsUtils.makeClassSafeWithGenerics(
                    ClassHelper.make(GeneratedKlumBuilder.class),
                    new GenericsType(classNode.getPlainNodeReference())
            );

        ClassNode result = classNode.redirect().getNodeMetaData(DSLASTTransformation.BUILDER_CLASS_METADATA_KEY);

        if (result != null) {
            return result;
        }

        if (classNode.isResolved()) {
            // Completed models no longer expose a generated $rw field. Resolve the
            // provisional Builder layout through the single AST naming constant so
            // issue #394 can replace it without changing Builder semantics.
            try {
                Class<?> modelType = classNode.getTypeClass();
                Class<?> builderType = modelType.getClassLoader().loadClass(
                        modelType.getName() + DSLASTTransformation.BUILDER_CLASS_SUFFIX
                );
                result = ClassHelper.make(builderType).getPlainNodeReference();
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException("No generated Builder found for " + classNode.getName(), e);
            }
        } else {
            // parent has not yet been compiled. We create an unresolved parent class
            result = ClassHelper.makeWithoutCaching(classNode.getName() + DSLASTTransformation.BUILDER_CLASS_SUFFIX);
            classNode.getCompileUnit().addClassNodeToCompile(result, classNode.getModule().getContext());
        }
        classNode.redirect().setNodeMetaData(DSLASTTransformation.BUILDER_CLASS_METADATA_KEY, result);
        return result;
    }

    /**
     * Returns a Builder type for a field whose owner contributes to a public contract projection.
     * Unresolved placeholders have no {@linkplain ClassNode#getOuterClass() outer class}, so retain their model
     * identity explicitly for {@link GeneratedDslSupport#publicType(ClassNode)}.
     */
    public static ClassNode getBuilderClassOf(ClassNode classNode, ClassNode projectionConsumer) {
        ClassNode result = getBuilderClassOf(classNode);
        if (projectionConsumer != null && result != null && !classNode.isResolved()
                && result.redirect().getNodeMetaData(MODEL_CLASS_METADATA_KEY) == null)
            result.redirect().setNodeMetaData(MODEL_CLASS_METADATA_KEY, classNode.redirect());
        return result;
    }

    public static ClassNode getModelClassFor(ClassNode classNode) {
        if (!classNode.getName().endsWith(DSLASTTransformation.BUILDER_CLASS_SUFFIX))
            return null;

        ClassNode modelClass = classNode.redirect().getNodeMetaData(MODEL_CLASS_METADATA_KEY);
        if (modelClass != null)
            return modelClass;

        ClassNode outerClass = classNode.getOuterClass();

        if (outerClass == null)
            return null;

        if (Objects.equals(getBuilderClassOf(outerClass), classNode))
            return outerClass;

        return null;
    }

    static <T> T storeAndReturn(ASTNode node, Object key, T value) {
        node.setNodeMetaData(key, value);
        return value;
    }


    /**
     * Returns the name of a single element for a collection or map field. This is either taken from the {@link Field#members()}
     * annotation member or derived from the field name (i.e. removing a trailing 's').
     * @param fieldNode the field to get the element name for
     * @return the element name
     */
    public static String getElementNameForCollectionField(FieldNode fieldNode) {
        String result = fieldNode.getNodeMetaData(ELEMENT_NAME_METADATA_KEY);
        if (result != null)
            return result;

        AnnotationNode fieldAnnotation = CommonAstHelper.getAnnotation(fieldNode, DSLASTTransformation.DSL_FIELD_ANNOTATION);
        result = CommonAstHelper.getNullSafeMemberStringValue(fieldAnnotation, "members", "");

        if (!result.isEmpty())
            return storeAndReturn(fieldNode, ELEMENT_NAME_METADATA_KEY, result);

        return storeAndReturn(fieldNode, ELEMENT_NAME_METADATA_KEY, LanguageHelper.getSingularForPlural(fieldNode.getName()));
    }

    static boolean isKeyed(ClassNode type) {
        if (!isDSLObject(type))
            return false;
        return getKeyField(type) != null;
    }

    static FieldNode getKeyField(ClassNode target) {
        FieldNode result = target.getNodeMetaData(KEY_FIELD_METADATA_KEY);

        if (result == NO_SUCH_FIELD)
            return null;

        if (result != null)
            return result;

        List<FieldNode> hierarchyKeyFields = getAnnotatedFieldsOfHierarchy(target, DSLASTTransformation.KEY_ANNOTATION);

        if (hierarchyKeyFields.isEmpty()) {
            target.setNodeMetaData(KEY_FIELD_METADATA_KEY, NO_SUCH_FIELD);
            return null;
        }

        if (hierarchyKeyFields.size() > 1) {
            addCompileError(
                    String.format(
                            "Found more than one key fields, only one is allowed in hierarchy (%s, %s)",
                            getQualifiedName(hierarchyKeyFields.get(0)),
                            getQualifiedName(hierarchyKeyFields.get(1))),
                    hierarchyKeyFields.get(0)
            );
            return null;
        }

        result = hierarchyKeyFields.get(0);

        if (!result.getType().equals(ClassHelper.STRING_TYPE)) {
            addCompileError(
                    String.format("Key field '%s' must be of type String, but is '%s' instead", result.getName(), result.getType().getName()),
                    result
            );
            return null;
        }

        Deque<ClassNode> hierarchy = DslAstHelper.getHierarchyOfDSLObjectAncestors(target);

        ClassNode ancestorOwner = result.getOwner();

        // search for first
        for (ClassNode ancestor : hierarchy) {
            if (ancestor.equals(ancestorOwner)) {
                break;
            }

            if ((ancestor.getModifiers() & Opcodes.ACC_ABSTRACT) == 0) {
                addCompileError(
                        String.format("Inconsistent hierarchy: Non abstract toplevel class %s has no key, but child class %s defines '%s'.", ancestor.getName(), ancestorOwner.getName(), result.getName()),
                        result
                );
                return null;
            }
        }

        return storeAndReturn(target, KEY_FIELD_METADATA_KEY, result);
    }

    static ClassNode getKeyType(ClassNode target) {
        FieldNode key = getKeyField(target);
        return key != null ? key.getType() : null;
    }

    static List<FieldNode> getAnnotatedFieldsOfHierarchy(ClassNode target, ClassNode annotation) {
        List<FieldNode> result = new ArrayList<>();

        for (ClassNode level : DslAstHelper.getHierarchyOfDSLObjectAncestors(target)) {
            result.addAll(getAnnotatedFieldsOfClass(level, annotation));
        }

        return result;
    }

    private static List<FieldNode> getAnnotatedFieldsOfClass(ClassNode target, ClassNode annotation) {
        List<FieldNode> result = new ArrayList<>();

        for (FieldNode fieldNode : target.getFields())
            if (!fieldNode.getAnnotations(annotation).isEmpty())
                result.add(fieldNode);

        return result;
    }

    public static MethodCallExpression callMethodViaInvoke(String methodName, ArgumentListExpression arguments) {
        return callThisX("invokeMethod", args(constX(methodName), new ArrayExpression(ClassHelper.OBJECT_TYPE, arguments.getExpressions())));
    }

    static List<FieldNode> getOwnerFields(ClassNode target) {
        List<FieldNode> result = target.getNodeMetaData(OWNER_FIELD_METADATA_KEY);

        if (result != null)
            return result;

        result = getAnnotatedFieldsOfClass(target, DSLASTTransformation.OWNER_ANNOTATION);

        target.setNodeMetaData(OWNER_FIELD_METADATA_KEY, result);

        return result;
    }

    static List<String> getOwnerFieldNames(ClassNode target) {
        List<FieldNode> ownerFieldsOfElement = getOwnerFields(target);
        ArrayList<String> result = new ArrayList<>(ownerFieldsOfElement.size());

        for (FieldNode fieldNode : ownerFieldsOfElement) {
            result.add(fieldNode.getName());
        }

        return result;
    }

    public static boolean isInstantiable(ClassNode classNode) {
        return !classNode.isInterface() && !isAbstract(classNode);
    }

    @Nullable
    static ClosureExpression getCodeClosureFor(AnnotatedNode target, AnnotationNode annotation, String member) {
        Expression codeExpression = annotation.getMember(member);
        if (codeExpression == null)
            return null;
        if (codeExpression instanceof ClosureExpression)
            return (ClosureExpression) codeExpression;

        addCompileError("Illegal value for code, only a closure is allowed.", target, annotation);
        return null;
    }

    @Nullable
    static ClosureExpression getCodeClosureFor(AnnotatedNode target, ClassNode annotationType, String member) {
        AnnotationNode annotation = getAnnotation(target, annotationType);

        if (annotation == null)
            return null;

        return getCodeClosureFor(target, annotation, member);
    }

    static List<ClosureExpression> getClosureMemberList(AnnotationNode anno, String name, SourceUnit sourceUnit) {
        if (anno == null)
            return Collections.emptyList();

        List<ClosureExpression> list;
        Expression expr = anno.getMember(name);

        if (expr == null)
            return Collections.emptyList();

        if (expr instanceof ClosureExpression)
            return Collections.singletonList((ClosureExpression) expr);

        if (expr instanceof ListExpression) {
            list = new ArrayList<>();
            ListExpression listExpression = (ListExpression) expr;
            for (Expression itemExpr : listExpression.getExpressions())
                if (itemExpr instanceof ClosureExpression)
                    list.add((ClosureExpression) itemExpr);
                else
                    addCompileError(sourceUnit, "Only closure are allowed for " + name, itemExpr);
            return list;
        }

        addCompileError(sourceUnit, "Unknown value", expr);
        return Collections.emptyList();
    }


    public static boolean hasAnnotation(AnnotatedNode node, ClassNode annotation) {
        return !node.getAnnotations(annotation).isEmpty();
    }

    static int findFirstUpperCaseCharacter(String methodName) {
        int index = 0;
        while (index < methodName.length()) {
            if (Character.isUpperCase(methodName.charAt(index)))
                return index;
            index++;
        }
        return -1;
    }

    static boolean isDslMap(FieldNode fieldNode) {
        return isMap(fieldNode.getType()) && isDSLObject(getElementTypeForMap(fieldNode.getType()));
    }

    static boolean isDslCollection(FieldNode fieldNode) {
        return isCollection(fieldNode.getType()) && isDSLObject(getElementTypeForCollection(fieldNode.getType()));
    }

    public static FieldType getFieldType(AnnotatedNode annotatedNode) {
        FieldType declaredType = CommonAstHelper.getNullSafeEnumMemberValue(
                getAnnotation(annotatedNode, DSLASTTransformation.DSL_FIELD_ANNOTATION), "value", FieldType.DEFAULT);
        if (declaredType != FieldType.DEFAULT)
            return declaredType;
        if (getAnnotation(annotatedNode, ClassHelper.make(LinkTo.class)) != null)
            return FieldType.OPTIONAL_LINK;
        if (annotatedNode instanceof FieldNode fieldNode
                && getAnnotation(fieldNode.getDeclaringClass(), ClassHelper.make(LinkTo.class)) != null)
            return FieldType.OPTIONAL_LINK;
        return FieldType.DEFAULT;
    }

    static boolean isProtected(AnnotatedNode annotatedNode) {
        return getFieldType(annotatedNode) == FieldType.PROTECTED;
    }

    static String getGetterName(String fieldName) {
        return "get" + Verifier.capitalize(fieldName);
    }

    static String getBooleanGetterName(String fieldName) {
        return "is" + Verifier.capitalize(fieldName);
    }

    static String getSetterName(String fieldName) {
        return "set" + Verifier.capitalize(fieldName);
    }

    public static AnnotationNode createGeneratedAnnotation(Class<?> generatorType) {
        return createGeneratedAnnotation(generatorType, null);
    }

    static AnnotationNode createGeneratedAnnotation(Class<?> generatorType, Collection<String> tags) {
        AnnotationNode result = new AnnotationNode(KLUM_GENERATED_CLASSNODE);
        result.addMember("generator", constX(generatorType.getName()));
        if (tags != null && !tags.isEmpty())
            result.addMember(
                    "tags",
                    new ListExpression(tags.stream().map(ConstantExpression::new).collect(Collectors.toList()))
            );

        return result;
    }

    static void addDelayedAction(ClassNode classNode, Runnable action) {
        List<Runnable> actions = classNode.redirect().getNodeMetaData(DELAYED_ACTIONS_METADATA_KEY);
        if (actions == null) {
            actions = new ArrayList<>();
            classNode.redirect().setNodeMetaData(DELAYED_ACTIONS_METADATA_KEY, actions);
        }
        actions.add(action);
    }

    static void runDelayedActions(ClassNode classNode) {
        List<Runnable> actions = classNode.redirect().getNodeMetaData(DELAYED_ACTIONS_METADATA_KEY);
        if (actions != null) actions.forEach(Runnable::run);
        classNode.redirect().removeNodeMetaData(DELAYED_ACTIONS_METADATA_KEY);
    }

    public static void copyAnnotationsFromSourceToTarget(AnnotatedNode source, AnnotatedNode target, Collection<ClassNode> filteredTypes) {
        source.getAnnotations().stream()
                .filter(Predicate.not(AnnotationNode::isBuiltIn))
                .filter(annotation -> filteredTypes.stream().noneMatch(type -> type.equals(annotation.getClassNode())))
                .filter(annotation -> target.getAnnotations(annotation.getClassNode()).isEmpty())
                .forEach(target::addAnnotation);
    }

    public static void registerAsVerbProvider(ClassNode clazz) {
        clazz.addStaticInitializerStatements(Collections.singletonList(stmt(callX(GENERATED_BREADCRUMBS, "$klum$registerVerbProvider", args(classX(clazz))))), false);
    }

}
