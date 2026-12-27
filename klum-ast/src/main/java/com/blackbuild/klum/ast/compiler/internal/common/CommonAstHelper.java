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
package com.blackbuild.klum.ast.compiler.internal.common;

import org.codehaus.groovy.GroovyBugError;
import org.codehaus.groovy.ast.*;
import org.codehaus.groovy.ast.expr.*;
import org.codehaus.groovy.ast.stmt.BlockStatement;
import org.codehaus.groovy.ast.stmt.ExpressionStatement;
import org.codehaus.groovy.ast.stmt.Statement;
import org.codehaus.groovy.classgen.Verifier;
import org.codehaus.groovy.control.SourceUnit;
import org.codehaus.groovy.control.messages.SyntaxErrorMessage;
import org.codehaus.groovy.control.messages.WarningMessage;
import org.codehaus.groovy.syntax.SyntaxException;
import org.codehaus.groovy.syntax.Token;
import org.codehaus.groovy.syntax.Types;
import org.codehaus.groovy.transform.AbstractASTTransformation;

import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static com.blackbuild.klum.ast.compiler.internal.ast.DslAstHelper.KLUM_GENERATED_CLASSNODE;
import static com.blackbuild.klum.ast.compiler.internal.ast.DslAstHelper.createGeneratedAnnotation;
import static groovyjarjarasm.asm.Opcodes.ACC_ABSTRACT;
import static groovyjarjarasm.asm.Opcodes.ACC_FINAL;
import static org.codehaus.groovy.ast.ClassHelper.*;
import static org.codehaus.groovy.ast.expr.CastExpression.asExpression;
import static org.codehaus.groovy.ast.tools.GeneralUtils.*;
import static org.codehaus.groovy.ast.tools.GenericsUtils.makeClassSafe;

/**
 * Created by stephan on 05.12.2016.
 */
public class CommonAstHelper {

    private CommonAstHelper() { /* helper class */ }
    public static final ClassNode[] NO_EXCEPTIONS = ClassNode.EMPTY_ARRAY;
    public static final FieldNode NO_SUCH_FIELD = new FieldNode(null, 0, null, null, null);
    public static final ClassNode COLLECTION_TYPE = makeWithoutCaching(Collection.class);
    public static final ClassNode SORTED_SET_TYPE = makeWithoutCaching(SortedSet.class);
    public static final ClassNode NAVIGABLE_SET_TYPE = makeWithoutCaching(NavigableSet.class);
    public static final ClassNode SORTED_MAP_TYPE = makeWithoutCaching(SortedMap.class);
    public static final ClassNode NAVIGABLE_MAP_TYPE = makeWithoutCaching(NavigableMap.class);
    public static final ClassNode ENUM_SET_TYPE = makeWithoutCaching(EnumSet.class);

    public static AnnotationNode getAnnotation(AnnotatedNode target, ClassNode type) {
        return getOptionalAnnotation(target, type).orElse(null);
    }

    public static AnnotationNode getPackageAnnotation(ClassNode target, ClassNode annotationType) {
        if (target.getModule() == null)
            return null;
        return getAnnotation(target.getModule().getPackage(), annotationType);
    }

    public static Optional<AnnotationNode> getOptionalAnnotation(AnnotatedNode target, ClassNode type) {
        if (target == null) return Optional.empty();
        List<AnnotationNode> annotation = target.getAnnotations(type);
        return annotation.stream().findFirst();
    }

    public static boolean isCollectionOrMap(ClassNode type) {
        return isCollection(type) || isMap(type);
    }

    public static boolean isCollection(ClassNode type) {
        return isAssignableTo(type, COLLECTION_TYPE);
    }

    public static boolean isAssignableTo(ClassNode subType, ClassNode baseType) {
        if (subType == null || baseType == null)
            return false;
        return subType.isDerivedFrom(baseType) || subType.implementsInterface(baseType);
    }

    public static boolean isMap(ClassNode type) {
        return isAssignableTo(type,MAP_TYPE);
    }

    public static boolean isAbstract(ClassNode classNode) {
        return (classNode.getModifiers() & ACC_ABSTRACT) != 0;
    }

    public static ListExpression listExpression(Expression... expressions) {
        return new ListExpression(Arrays.asList(expressions));
    }

    static ArgumentListExpression argsWithOptionalKey(String keyFieldName, String... otherArgs) {
        if (keyFieldName == null)
            return args(otherArgs);

        ArgumentListExpression result = new ArgumentListExpression(varX(keyFieldName));

        for (String next : otherArgs)
            result.addExpression(varX(next));

        return result;
    }

    public static ArgumentListExpression argsWithEmptyMapAndOptionalKey(String keyFieldName, String... otherArgs) {
        ArgumentListExpression result = new ArgumentListExpression(new MapExpression());

        if (keyFieldName != null)
            result.addExpression(varX(keyFieldName));

        for (String next : otherArgs)
            result.addExpression(varX(next));

        return result;
    }

    public static ArgumentListExpression argsWithEmptyMapClassAndOptionalKey(String keyFieldName, String... otherArgs) {
        ArgumentListExpression result = new ArgumentListExpression(new MapExpression());

        result.addExpression(varX("typeToCreate"));

        if (keyFieldName != null)
            result.addExpression(varX(keyFieldName));

        for (String next : otherArgs)
            result.addExpression(varX(next));

        return result;
    }

    public static void addCompileError(SourceUnit sourceUnit, String msg, ASTNode node) {
        SyntaxException se = new SyntaxException(msg, node.getLineNumber(), node.getColumnNumber());
        sourceUnit.getErrorCollector().addFatalError(new SyntaxErrorMessage(se, sourceUnit));
    }

    public static void addCompileError(String msg, AnnotatedNode node) {
        addCompileError(msg, node, node);
    }

    public static void addCompileError(String msg, AnnotatedNode node, ASTNode sourcePosition) {
        if (node instanceof FieldNode)
            addCompileError(msg, (FieldNode) node, sourcePosition);
        else if (node instanceof ClassNode)
            addCompileError(msg, (ClassNode) node, sourcePosition);
        else
            throw new IllegalStateException(node.toString() + " must be either a ClassNode or a FieldNode");
    }

    public static void addCompileError(String msg, FieldNode node) {
        addCompileError(msg, node, node);
    }


    public static void addCompileError(String msg, FieldNode node, ASTNode sourcePosition) {
        addCompileError(node.getOwner().getModule().getContext(), msg, sourcePosition);
    }

    public static void addCompileError(String msg, ClassNode node) {
        addCompileError(msg, node, node);
    }

    public static void addCompileError(String msg, ClassNode node, ASTNode sourcePosition) {
        addCompileError(node.getModule().getContext(), msg, sourcePosition);
    }

    public static void addCompileWarning(SourceUnit sourceUnit, String msg, ASTNode node) {
        Token token = new Token(Types.UNKNOWN, node.getText(), node.getLineNumber(), node.getColumnNumber());
        sourceUnit.getErrorCollector().addWarning(WarningMessage.LIKELY_ERRORS, msg, token, sourceUnit);
    }

    public static void assertMethodIsParameterless(MethodNode method, SourceUnit sourceUnit) {
        if (method.getParameters().length > 0)
            addCompileError(sourceUnit, "Lifecycle/Validate methods must be parameterless!", method);
    }

    /** Finds the declared signature or a matching nonempty signature generated for default arguments. */
    public static List<Parameter> findDefaultArgumentSignature(MethodNode method, Predicate<List<Parameter>> matches) {
        List<Parameter> parameters = new ArrayList<>(List.of(method.getParameters()));
        if (matches.test(parameters)) return parameters;

        // Groovy generates shortened signatures by omitting defaulted parameters from right to left.
        for (int i = parameters.size() - 1; i >= 0 && parameters.size() > 1; i--) {
            if (parameters.get(i).hasInitialExpression()) {
                parameters.remove(i);
                if (matches.test(parameters)) return parameters;
            }
        }
        return List.of();
    }

    public static void replaceMethod(ClassNode target, MethodNode method) {
        MethodNode oldMethod = target.getDeclaredMethod(method.getName(), method.getParameters());
        if (oldMethod != null)
            target.removeMethod(oldMethod);
        target.addMethod(method);
    }

    public static ClosureExpression toStronglyTypedClosure(ClosureExpression validationClosure, ClassNode parameterType) {
        String closureParameterName = validationClosure.isParameterSpecified() ? validationClosure.getParameters()[0].getName() : "it";
        ClosureExpression typeValidationClosure = closureX(params(param(parameterType.getPlainNodeReference(), closureParameterName)), validationClosure.getCode());
        typeValidationClosure.copyNodeMetaData(validationClosure);
        typeValidationClosure.setSourcePosition(validationClosure);

        typeValidationClosure.visit(new StronglyTypingClosureParameterVisitor(closureParameterName, parameterType.getPlainNodeReference()));
        return typeValidationClosure;
    }

    static void addPropertyAsFieldWithAccessors(ClassNode cNode, PropertyNode pNode) {
        final FieldNode fn = pNode.getField();
        cNode.removeField(fn.getName());
        cNode.addField(fn);

        Statement getterBlock = pNode.getGetterBlock();
        Statement setterBlock = pNode.getSetterBlock();

        int modifiers = pNode.getModifiers();
        String capitalizedName = Verifier.capitalize(pNode.getName());

        if (getterBlock != null) {
            MethodNode getter =
                    new MethodNode("get" + capitalizedName, modifiers, pNode.getType(), Parameter.EMPTY_ARRAY, ClassNode.EMPTY_ARRAY, getterBlock);
            getter.setSynthetic(true);
            addPropertyMethod(cNode, getter);

            if (ClassHelper.boolean_TYPE.equals(pNode.getType()) || ClassHelper.Boolean_TYPE.equals(pNode.getType())) {
                String secondGetterName = "is" + capitalizedName;
                MethodNode secondGetter =
                        new MethodNode(secondGetterName, modifiers, pNode.getType(), Parameter.EMPTY_ARRAY, ClassNode.EMPTY_ARRAY, getterBlock);
                secondGetter.setSynthetic(true);
                addPropertyMethod(cNode, secondGetter);
            }
        }
        if (setterBlock != null) {
            Parameter[] setterParameterTypes = {new Parameter(pNode.getType(), "value")};
            MethodNode setter =
                    new MethodNode("set" + capitalizedName, modifiers, ClassHelper.VOID_TYPE, setterParameterTypes, ClassNode.EMPTY_ARRAY, setterBlock);
            setter.setSynthetic(true);
            addPropertyMethod(cNode, setter);
        }
    }

    // from Verifier
    static void addPropertyMethod(ClassNode classNode, MethodNode method) {
        method.addAnnotation(createGeneratedAnnotation(CommonAstHelper.class));
        classNode.addMethod(method);
        // GROOVY-4415 / GROOVY-4645: check that there's no abstract method which corresponds to this one
        List<MethodNode> abstractMethods = classNode.getAbstractMethods();
        if (abstractMethods == null) return;
        String methodName = method.getName();
        Parameter[] parameters = method.getParameters();
        ClassNode methodReturnType = method.getReturnType();

        abstractMethods.stream()
                .filter(node -> node.getDeclaringClass().equals(classNode))
                .filter(node -> node.getName().equals(methodName))
                .filter(node -> node.getParameters().length == parameters.length)
                .filter(node -> isMatchingSetter(parameters, node) || isAssignableTo(methodReturnType, node.getReturnType()))
                .findFirst()
                .ifPresent(node -> {
                    node.setModifiers(node.getModifiers() ^ ACC_ABSTRACT);
                    node.setCode(method.getCode());
                    if (getAnnotation(node, KLUM_GENERATED_CLASSNODE) == null)
                        node.addAnnotation(createGeneratedAnnotation(CommonAstHelper.class));
                });
    }

    private static boolean isMatchingSetter(Parameter[] parameters, MethodNode node) {
        if (parameters.length != 1) return false;
        ClassNode abstractMethodParameterType = node.getParameters()[0].getType();
        ClassNode methodParameterType = parameters[0].getType();
        if (!isAssignableTo(methodParameterType, abstractMethodParameterType))
            return false;
        return true;
    }

    public static void replaceProperties(ClassNode annotatedClass, List<PropertyNode> newNodes) {
        for (PropertyNode pNode : newNodes) {
            annotatedClass.getProperties().remove(pNode);
            addPropertyAsFieldWithAccessors(annotatedClass, pNode);
        }
    }

    public static List<ClassNode> findAllKnownSubclassesOf(ClassNode type) {
        return findAllKnownSubclassesOf(type, type.getCompileUnit());
    }

    @SuppressWarnings("MixedMutabilityReturnType")
    public static List<ClassNode> findAllKnownSubclassesOf(ClassNode type, CompileUnit compileUnit) {
        if ((type.getModifiers() & ACC_FINAL) != 0)
            return Collections.emptyList();

        //noinspection unchecked
        return ((List<ClassNode>) compileUnit.getClasses())
                .stream()
                .filter(classInCU -> classInCU.isDerivedFrom(type))
                .collect(Collectors.toList());
    }

    public static GenericsType[] getGenericsTypes(FieldNode fieldNode) {
        GenericsType[] types = fieldNode.getType().getGenericsTypes();

        if (types == null)
            addCompileError(fieldNode.getOwner().getModule().getContext(), "Lists and Maps need to be assigned an explicit Generic Type", fieldNode);
        return types;
    }

    public static ClassNode getElementTypeForMap(ClassNode type) {
        GenericsType[] genericsTypes = type.getGenericsTypes();

        if (genericsTypes == null || genericsTypes.length < 2)
            return null;

        return genericsTypes[1].getType();
    }

    public static ClassNode getKeyTypeForMap(ClassNode type) {
        GenericsType[] genericsTypes = type.getGenericsTypes();

        // error handling
        return genericsTypes[0].getType();
    }

    public static ClassNode getElementTypeForCollection(ClassNode type) {
        GenericsType[] genericsTypes = type.getGenericsTypes();

        if (genericsTypes == null || genericsTypes.length == 0)
            return null;

        return genericsTypes[0].getType();
    }

    public static ClassNode getElementType(FieldNode fieldNode) {
        return getElementType(fieldNode.getType());
    }

    private static ClassNode getElementType(ClassNode type) {
        if (isMap(type))
            return getElementTypeForMap(type);
        else if (isCollection(type))
            return getElementTypeForCollection(type);
        else
            return type;
    }

    private static ClassNode getTypeFromArrayNullSafe(GenericsType[] array, int index) {
        if (array == null)
            return ClassHelper.DYNAMIC_TYPE;
        if (array.length <= index)
            return ClassHelper.DYNAMIC_TYPE;
        return array[index].getType();
    }

    public static String getNullSafeMemberStringValue(AnnotationNode fieldAnnotation, String name, String defaultValue) {
        return fieldAnnotation == null ? defaultValue : AbstractASTTransformation.getMemberStringValue(fieldAnnotation, name, defaultValue);
    }

    public static <T extends Enum<T>> T getNullSafeEnumMemberValue(AnnotationNode node, String name, T defaultValue) {
        if (node == null)
            return defaultValue;

        Expression member = node.getMember(name);
        if (!(member instanceof PropertyExpression))
            return defaultValue;

        String value = ((PropertyExpression) member).getPropertyAsString();

        return Enum.valueOf(defaultValue.getDeclaringClass(), value);
    }

    public static ClassNode getNullSafeClassMember(AnnotationNode node,  String name, ClassNode defaultValue) {
        if (node == null)
            return defaultValue;

        Expression member = node.getMember(name);
        if (!(member instanceof ClassExpression))
            return defaultValue;

        return member.getType();
    }

    public static void initializeCollectionOrMap(FieldNode fieldNode) {
        if (fieldNode.hasInitialExpression())
            return;

        ClassNode fieldType = fieldNode.getType();
        if (fieldType.equals(ENUM_SET_TYPE))
            initializeField(fieldNode, callX(ENUM_SET_TYPE, "noneOf", classX(getElementTypeForCollection(fieldType))));
        else if (fieldType.equals(SORTED_SET_TYPE) || fieldType.equals(NAVIGABLE_SET_TYPE))
            initializeField(fieldNode, ctorX(makeClassSafe(TreeSet.class)));
        else if (isCollection(fieldType))
            initializeField(fieldNode, asExpression(fieldType, new ListExpression()));
        else if (fieldType.equals(SORTED_MAP_TYPE) || fieldType.equals(NAVIGABLE_MAP_TYPE))
            initializeField(fieldNode, ctorX(makeClassSafe(TreeMap.class)));
        else if (isMap(fieldType))
            initializeField(fieldNode, asExpression(fieldType, new MapExpression()));
        else
            throw new IllegalStateException("FieldNode " + fieldNode + " is no collection or Map");
    }

    private static void initializeField(FieldNode fieldNode, Expression init) {
        fieldNode.setInitialValueExpression(init);
    }

    public static String getQualifiedName(FieldNode node) {
        return node.getOwner().getName() + "." + node.getName();
    }

    public static MapExpression getLiteralMapExpressionFromClosure(ClosureExpression closure) {
        BlockStatement code = (BlockStatement) closure.getCode();
        if (code.getStatements().size() != 1) return null;
        Statement statement = code.getStatements().get(0);
        if (!(statement instanceof ExpressionStatement)) return null;
        Expression expression = ((ExpressionStatement) statement).getExpression();
        if (!(expression instanceof MapExpression)) return null;
        return (MapExpression) expression;
    }

    public static Map<String, ClassNode> getStringClassMapFromClosure(ClosureExpression closureExpression, AnnotatedNode source) {
        MapExpression map = getLiteralMapExpressionFromClosure(closureExpression);
        if (map == null)
            return Collections.emptyMap();

        Map<String, ClassNode> result = new LinkedHashMap<>();

        for (MapEntryExpression entry : map.getMapEntryExpressions()) {
            String key = getKeyStringFromLiteralMapEntry(entry, source);
            ClassNode value = getClassNodeValueFromLiteralMapEntry(entry, source);

            result.put(key, value);
        }

        return result;
    }

    public static String getKeyStringFromLiteralMapEntry(MapEntryExpression entryExpression, AnnotatedNode source) {
        Expression result = entryExpression.getKeyExpression();
        if (result instanceof ConstantExpression && result.getType().equals(STRING_TYPE))
            return result.getText();

        addCompileError("Map keys may only be Strings.", source, entryExpression);
        return null;
    }

    public static ClassNode getClassNodeValueFromLiteralMapEntry(MapEntryExpression entryExpression, AnnotatedNode source) {
        Expression result = entryExpression.getValueExpression();
        if (result instanceof ClassExpression)
            return result.getType();

        addCompileError("Map values may only be classes.", source, entryExpression);
        return ClassHelper.DYNAMIC_TYPE;
    }

    public static ClassNode getInnerClass(ClassNode outerClass, String innerClassName) {
        Iterator<InnerClassNode> it = outerClass.redirect().getInnerClasses();
        String fullName = outerClass.getName() + "$" + innerClassName;
        while (it.hasNext()) {
            ClassNode innerClass = it.next();
            if (innerClass.getName().equals(fullName)) {
                return  innerClass;
            }
        }
        return null;
    }

    public static Class<?> getClassFromClassLoader(ClassNode classNode, ClassLoader loader) {
        try {
            return loader.loadClass(classNode.getName());
        } catch (ClassNotFoundException e) {
            throw new GroovyBugError("Could not load class " + classNode.getName(), e);
        }
    }

    public static Class<?> getClassFromClassLoader(ClassNode classNode, Class<?> loaderClass) {
        return getClassFromClassLoader(classNode, loaderClass.getClassLoader());
    }

    public static String getFullClosureText(ClosureExpression closure) {
        String paramText = AstToTextHelper.getParametersText(closure.getParameters());
        String closureBodyText = closure.getCode().getText();
        if (closureBodyText.startsWith("{"))
            closureBodyText = closureBodyText.substring(1, closureBodyText.length() - 1);
        if (closureBodyText.endsWith("}"))
            closureBodyText = closureBodyText.substring(0, closureBodyText.length() - 1);
        closureBodyText = closureBodyText.trim();

        return paramText.isEmpty() ? "{ -> " + closureBodyText + " }" : "{ " + paramText + " -> " + closureBodyText + " }";
    }


}
