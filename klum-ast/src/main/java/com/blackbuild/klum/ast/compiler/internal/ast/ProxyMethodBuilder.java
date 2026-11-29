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

import com.blackbuild.annodocimal.ast.AstDocumentation;
import com.blackbuild.annodocimal.ast.Documentation;
import com.blackbuild.klum.ast.runtime.internal.FactoryHelper;
import com.blackbuild.klum.ast.runtime.internal.TemplateManager;
import com.blackbuild.klum.ast.runtime.generated.GeneratedKlumBuilder;
import com.blackbuild.klum.ast.compiler.internal.reflect.AstReflectionBridge;
import groovy.lang.Closure;
import groovy.lang.DelegatesTo;
import org.codehaus.groovy.ast.*;
import org.codehaus.groovy.ast.expr.*;
import org.codehaus.groovy.ast.stmt.Statement;
import org.codehaus.groovy.ast.tools.GeneralUtils;

import java.util.*;
import java.util.stream.Stream;

import static com.blackbuild.klum.ast.compiler.internal.ast.DslAstHelper.hasAnnotation;
import static groovyjarjarasm.asm.Opcodes.ACC_PUBLIC;
import static groovyjarjarasm.asm.Opcodes.ACC_STATIC;
import static java.util.Collections.singletonList;
import static java.util.stream.Collectors.toList;
import static org.codehaus.groovy.ast.ClassHelper.CLASS_Type;
import static org.codehaus.groovy.ast.ClassHelper.make;
import static org.codehaus.groovy.ast.tools.GeneralUtils.*;
import static org.codehaus.groovy.ast.tools.GenericsUtils.*;

public final class ProxyMethodBuilder extends AbstractMethodBuilder<ProxyMethodBuilder> {

    private static final ClassNode FACTORY_HELPER_TYPE = make(FactoryHelper.class);
    private static final ClassNode TEMPLATE_MANAGER_TYPE = make(TemplateManager.class);
    private static final ClassNode KLUM_BUILDER_TYPE = make(GeneratedKlumBuilder.class);

    private final String proxyMethodName;
    private final Expression proxyTarget;
    private ClassNode targetType;
    private boolean docAlreadyCopied;

    private final List<ProxyMethodArgument> params = new ArrayList<>();

    private int namedParameterIndex = -1;

    public ProxyMethodBuilder(Expression proxyTarget, String name, String proxyMethodName) {
        super(name);
        this.proxyTarget = proxyTarget;
        this.proxyMethodName = proxyMethodName;
    }

    public static ProxyMethodBuilder createProxyMethod(String name, String proxyMethodName) {
        return new ProxyMethodBuilder(varX("this"), name, generatedBuilderHook(proxyMethodName))
                .targetType(KLUM_BUILDER_TYPE);
    }

    public static ProxyMethodBuilder createProxyMethod(String name) {
        return new ProxyMethodBuilder(varX("this"), name, generatedBuilderHook(name))
                .targetType(KLUM_BUILDER_TYPE);
    }

    private static String generatedBuilderHook(String methodName) {
        return switch (methodName) {
            case "copyFromRecipe" -> "$copyFromRecipe";
            case "setSingleFieldViaConverter" -> "$setSingleFieldViaConverter";
            case "addElementToCollectionViaConverter" -> "$addElementToCollectionViaConverter";
            case "addElementToMapViaConverter" -> "$addElementToMapViaConverter";
            case "setInstanceAttribute" -> "$setInstanceAttribute";
            case "setSingleField" -> "$setSingleField";
            case "setSingleFieldViaStringConverter" -> "$setSingleFieldViaStringConverter";
            case "addElementToCollectionViaStringConverter" -> "$addElementToCollectionViaStringConverter";
            case "addElementToMapViaStringConverter" -> "$addElementToMapViaStringConverter";
            case "addElementToCollectionViaCharSequenceConverter" -> "$addElementToCollectionViaCharSequenceConverter";
            case "addElementToMapViaCharSequenceConverter" -> "$addElementToMapViaCharSequenceConverter";
            case "setSingleFieldViaCharSequenceConverter" -> "$setSingleFieldViaCharSequenceConverter";
            case "createSingleChild" -> "$createSingleChild";
            case "addNewDslElementToCollection" -> "$addNewDslElementToCollection";
            case "addNewDslElementToMap" -> "$addNewDslElementToMap";
            case "scheduleApplyLater" -> "$scheduleApplyLater";
            default -> methodName;
        };
    }

    public static ProxyMethodBuilder createFactoryMethod(String name, ClassNode factoryType) {
        return new ProxyMethodBuilder(classX(FACTORY_HELPER_TYPE), name, name)
                .targetType(FACTORY_HELPER_TYPE)
                .mod(ACC_STATIC | ACC_PUBLIC)
                .returning(newClass(factoryType), "The new instance")
                .constantClassParam(factoryType);
    }

    public static ProxyMethodBuilder createTemplateMethod(String name) {
        return new ProxyMethodBuilder(classX(TEMPLATE_MANAGER_TYPE), name, name)
                .targetType(TEMPLATE_MANAGER_TYPE)
                .mod(ACC_STATIC | ACC_PUBLIC)
                .returning(ClassHelper.DYNAMIC_TYPE);
    }

    private Statement delegateToProxy(String methodName, List<Expression> args) {
        MethodCallExpression callExpression = callX(
                proxyTarget,
                methodName,
                args(args)
        );
        if (isGeneratedBuilderHook()) {
            // Keep the exported generated-code owner even when an internal superclass declares the same hook.
            callExpression.setMethodTarget(MethodAstHelper.bestMatch(targetType.getDeclaredMethods(methodName), getProxyArgumentTypes()));
        }
        if (!returnType.equals(ClassHelper.VOID_TYPE))
            return returnS(callExpression);
        else
            return stmt(callExpression);
    }

    private boolean isGeneratedBuilderHook() {
        return targetType.equals(KLUM_BUILDER_TYPE) && switch (proxyMethodName) {
            case "$setSingleFieldViaConverter", "$addElementToCollectionViaConverter", "$addElementToMapViaConverter",
                    "$copyFromRecipe", "$setInstanceAttribute", "$setSingleField", "$setSingleFieldViaStringConverter", "$setSingleFieldViaCharSequenceConverter", "$createSingleChild",
                    "$addElementToCollectionViaStringConverter", "$addElementToMapViaStringConverter",
                    "$addElementToCollectionViaCharSequenceConverter", "$addElementToMapViaCharSequenceConverter",
                    "$addNewDslElementToCollection", "$addNewDslElementToMap", "$scheduleApplyLater" -> true;
            default -> false;
        };
    }

    public ProxyMethodBuilder targetType(ClassNode targetType) {
        this.targetType = targetType;
        return this;
    }

    public ProxyMethodBuilder decoratedParam(FieldNode field, String name, String doc) {
        List<AnnotationNode> annotations = field.getAnnotations()
                .stream()
                .filter(annotation -> hasAnnotation(annotation.getClassNode(), PARAMETER_ANNOTATION_TYPE))
                .flatMap(this::getAnnotationsFromMembers)
                .collect(toList());

        params.add(new ProxiedArgument(name, field.getType(), annotations, doc));
        return this;
    }

    private Stream<AnnotationNode> getAnnotationsFromMembers(AnnotationNode source) {
        return source.getMembers().values().stream()
                .filter(AnnotationConstantExpression.class::isInstance)
                .map(annotationMember -> (AnnotationNode) ((AnnotationConstantExpression) annotationMember).getValue())
                .filter(annotationNode -> annotationNode.isTargetAllowed(AnnotationNode.PARAMETER_TARGET));
    }

    public ProxyMethodBuilder optionalClassLoaderParam() {
        return optionalClassLoaderParam("The classloader to use. Defaults to the current thread's context classloader.");
    }

    public ProxyMethodBuilder optionalClassLoaderParam(String doc) {
        params.add(new ProxiedArgument(
                "loader",
                CLASSLOADER_TYPE,
                null,
                callX(callX(THREAD_TYPE, "currentThread"), "getContextClassLoader"),
                doc
        ));
        return this;
    }

    protected Parameter[] getMethodParameters() {
        return params.stream()
                .map(ProxyMethodArgument::asProxyMethodParameter)
                .filter(Optional::isPresent)
                .map(Optional::get)
                .toArray(Parameter[]::new);
    }

    private List<Expression> getProxyArguments() {
        return params.stream()
                .map(ProxyMethodArgument::asInstanceProxyArgument)
                .filter(Optional::isPresent)
                .map(Optional::get)
                .collect(toList());
    }

    private List<ClassNode> getProxyArgumentTypes() {
        return params.stream()
                .map(ProxyMethodArgument::asInstanceProxyArgumentType)
                .filter(Optional::isPresent)
                .map(Optional::get)
                .collect(toList());
    }

    @Override
    public ProxyMethodBuilder copyDocFrom(AnnotatedNode source) {
        if (docAlreadyCopied) return this;
        super.copyDocFrom(source);
        docAlreadyCopied = true;
        return this;
    }

    public ProxyMethodBuilder copyDocWithReMappingFrom(AnnotatedNode source) {
        if (docAlreadyCopied) return this;
        Documentation sourceDocumentation = AstDocumentation.extractExact(source).orElse(Documentation.empty());
        if (sourceDocumentation.isEmpty()) return this;

        if (source instanceof MethodNode) {
            Map<String, String> mappings = getParameternameMappings((MethodNode) source);
            Map<String, String> remappedParameters = new LinkedHashMap<>();
            for (Map.Entry<String, String> targetParam : sourceDocumentation.getParameters().entrySet()) {
                String targetParamName = targetParam.getKey();
                String targetParamDoc = targetParam.getValue();
                if (mappings.containsKey(targetParamName)) {
                    String newParamName = mappings.get(targetParamName);
                    if (newParamName != null) {
                        remappedParameters.put(newParamName, targetParamDoc);
                    }
                } else {
                    remappedParameters.put(targetParamName, targetParamDoc);
                }
            }
            sourceDocumentation = sourceDocumentation.toBuilder().replaceParameters(remappedParameters).build();
        }

        documentation.replace(sourceDocumentation);
        docAlreadyCopied = true;
        return this;
    }

    private Map<String, String> getParameternameMappings(MethodNode method) {
        List<String> targetParameterNames = AstReflectionBridge.parameterNames(method);

        if (params.size() != targetParameterNames.size())
            throw new IllegalStateException("Number of parameters of " + method + " does not match params of proxy method " + name + ".");

        Map<String, String> mappings = new LinkedHashMap<>();
        for (int i = 0; i < params.size(); i++) {
            String targetParam = targetParameterNames.get(i);
            ProxyMethodArgument methodArgument = params.get(i);
            if (methodArgument.asProxyMethodParameter().isEmpty())
                mappings.put(targetParam, null); // constant argument
            else if (!methodArgument.name.equals(targetParam))
                mappings.put(targetParam, methodArgument.name);
        }

        return mappings;
    }

    @Override
    protected void postProcessMethod(MethodNode method) {
        List<ClassNode> args = getProxyArgumentTypes();
        MethodNode targetMethod = MethodAstHelper.findMatchingMethod(targetType, proxyMethodName, args);

        if (targetMethod != null) {
            method.setSourcePosition(targetMethod);

            if (deprecationType == null) {
                List<AnnotationNode> deprecatedAnnotations = targetMethod.getAnnotations(DEPRECATED_NODE);
                if (!deprecatedAnnotations.isEmpty())
                    method.addAnnotation(deprecatedAnnotations.get(0));
            }
            if (documentation.isEmpty())
                copyDocWithReMappingFrom(targetMethod);
            addParameterJavaDocs(documentation);
            AstDocumentation.attach(method, documentation.rendered());
        } else {
            AstDocumentation.attach(method, addParameterJavaDocs(documentation.copy()).rendered());
        }
    }

    private KlumDocumentation addParameterJavaDocs(KlumDocumentation doc) {
        for (ProxyMethodArgument p : params)
            p.asParameterJavaDoc().ifPresent(paramDoc -> doc.param(p.name, paramDoc));
        return doc;
    }

    /**
     * Creates the actual method and adds it to the target class. If the target already contains a method with that
     * signature, either an exception is thrown or the method is silently dropped, depending on the presence of
     * the optional parameter.
     * @param target The class node to add to
     * already exists
     * @return The created method node
     */
    @Override
    public MethodNode addTo(ClassNode target) {
        MethodNode result = super.addTo(target);
        if (tags.contains(GeneratedDslSupport.RELATIONSHIP_CREATOR_TAG))
            GeneratedDslSupport.markRelationshipCreator(result);

        if (namedParameterIndex != -1) {
            params.set(namedParameterIndex, new FixedExpressionArgument(new MapExpression()));
            MethodNode namedParameterOverload = doAddTo(target);
            if (tags.contains(GeneratedDslSupport.RELATIONSHIP_CREATOR_TAG))
                GeneratedDslSupport.markRelationshipCreator(namedParameterOverload);
        }
        return result;
    }

    @Override
    protected Statement getMethodBody() {
        return delegateToProxy(proxyMethodName, getProxyArguments());
    }

    /**
     * Adds a map entry to the method signature.
     */
    public ProxyMethodBuilder namedParams(String name, String doc) {
        if (namedParameterIndex == -1)
            namedParameterIndex = params.size();
        return nonOptionalNamedParams(name, doc);
    }

    public ProxyMethodBuilder namedParams(String name) {
        return namedParams(name, null);
    }

    /** Adds a named-map parameter whose entries call the fixed target Model's public Builder operations. */
    public ProxyMethodBuilder namedParams(String name, String doc, ClassNode targetModel) {
        if (namedParameterIndex == -1)
            namedParameterIndex = params.size();
        params.add(new NamedParamsArgument(name, doc, targetModel));
        return this;
    }

    public ProxyMethodBuilder nonOptionalNamedParams(String name, String doc) {
        params.add(new NamedParamsArgument(name, doc));
        return this;
    }

    /**
     * Adds a parameter of type closure.
     */
    public ProxyMethodBuilder closureParam(String name, String doc) {
        return closureParam(name, ConstantExpression.NULL, doc);
    }

    /**
     * Adds a parameter of type closure.
     */
    public ProxyMethodBuilder mandatoryClosureParam(String name, String doc) {
        return closureParam(name, null, doc);
    }

    /**
     * Adds a parameter of type closure.
     */
    public ProxyMethodBuilder closureParam(String name, ConstantExpression defaultValue, String doc) {
        params.add(new ProxiedArgument(name, nonGeneric(ClassHelper.CLOSURE_TYPE), null, defaultValue, doc));
        return this;
    }

    /**
     * Adds a class parameter which is also used as the target for the {@link DelegatesTo} annotation of a delegating closure parameter
     *
     * @param name       Name of the parameter
     * @param upperBound The base class for the class parameter
     */
    public ProxyMethodBuilder delegationTargetClassParam(String name, ClassNode upperBound) {
        return delegationTargetClassParam(name, upperBound, null);
    }

    /**
     * Adds a class parameter which is also used as the target for the {@link DelegatesTo} annotation of a delegating closure parameter
     * @param name Name of the parameter
     * @param upperBound The base class for the class parameter
     */
    public ProxyMethodBuilder delegationTargetClassParam(String name, ClassNode upperBound, String doc) {
        params.add(new ProxiedArgument(
                name,
                makeClassSafeWithGenerics(CLASS_Type, buildWildcardType(upperBound)),
                singletonList(new AnnotationNode(DELEGATES_TO_TARGET_ANNOTATION)),
                doc
        ));
        return this;
    }

    /**
     * Adds a class parameter without delegation.
     * @param name The name of the parameter
     * @param upperBound The base class for the class parameter
     */
    public ProxyMethodBuilder simpleClassParam(String name, ClassNode upperBound, String doc) {
        return param(makeClassSafeWithGenerics(CLASS_Type, buildWildcardType(upperBound)), name, doc);
    }

    /**
     * Adds a string paramter with the given name.
     * @param name The name of the string parameter.
     */
    public ProxyMethodBuilder stringParam(String name, String doc) {
        return param(ClassHelper.STRING_TYPE, name, doc);
    }

    /**
     * Convenience method to optionally add a string parameter. The parameter is only added, if 'addIfNotNull' is not null.
     *
     * @param name  The name of the parameter.
     * @param doAdd If this parameter is null, the method does nothing
     */
    public ProxyMethodBuilder optionalStringParam(String name, boolean doAdd) {
        return optionalStringParam(name, doAdd, "the key for the new element");
    }

    /**
     * Adds either a caller-provided String parameter or a generated fixed String argument.
     * A fixed argument remains part of the proxied runtime call without widening the public Builder method signature.
     */
    public ProxyMethodBuilder optionalStringParam(String name, boolean doAdd, Expression fixedValue) {
        if (fixedValue != null)
            params.add(new FixedExpressionArgument(fixedValue));
        else
            optionalStringParam(name, doAdd);
        return this;
    }

    /**
     * Convenience method to optionally add a string parameter. The parameter is only added, if 'addIfNotNull' is not null.
     * @param name The name of the parameter.
     * @param doAdd If this parameter is null, the method does nothing
     */
    public ProxyMethodBuilder optionalStringParam(String name, boolean doAdd, String doc) {
        params.add(new OptionalArgument(name, ClassHelper.STRING_TYPE, doAdd, doc));
        return this;
    }

    public ProxyMethodBuilder optionalParam(ClassNode type, String name, boolean doAdd) {
        return optionalParam(type, name, doAdd, null);
    }

    public ProxyMethodBuilder optionalParam(ClassNode type, String name, boolean doAdd, String doc) {
        params.add(new OptionalArgument(name, type, doAdd, doc));
        return this;
    }

    public ProxyMethodBuilder conditionalParam(ClassNode type, String name, boolean doAdd) {
        return conditionalParam(type, name, doAdd, null);
    }

    public ProxyMethodBuilder conditionalParam(ClassNode type, String name, boolean doAdd, String doc) {
        if (doAdd)
            return param(type, name, doc);
        return this;
    }

    /**
     * Add a generic object parameter.
     * @param name The name of the parameter
     */
    public ProxyMethodBuilder objectParam(String name, String doc) {
        return param(ClassHelper.OBJECT_TYPE, name, doc);
    }

    /**
     * Add a parameter to the method signature.
     *
     * @param type The type of the parameter
     * @param name The name of the parameter
     */
    public ProxyMethodBuilder param(ClassNode type, String name) {
        return param(type, name, null);
    }

    /**
     * Add a parameter to the method signature.
     * @param type The type of the parameter
     * @param name The name of the parameter
     */
    public ProxyMethodBuilder param(ClassNode type, String name, String doc) {
        params.add(new ProxiedArgument(name, type, doc));
        return this;
    }

    /**
     * Adds a parameter used as the named target of a generic {@link DelegatesTo} annotation.
     */
    public ProxyMethodBuilder delegationTargetParam(ClassNode type, String name, String doc) {
        AnnotationNode target = new AnnotationNode(DELEGATES_TO_TARGET_ANNOTATION);
        target.setMember("value", constX(name));
        params.add(new ProxiedArgument(name, type, singletonList(target), doc));
        return this;
    }

    /**
     * Add a parameter to the method signature with an optional default value.
     * @param type The type of the parameter
     * @param name The name of the parameter
     * @param defaultValue An expression to use for the default value for the parameter. Can be null.
     */
    public ProxyMethodBuilder param(ClassNode type, String name, Expression defaultValue, String doc) {
        params.add(new ProxiedArgument(name, type, null, defaultValue, doc));
        return this;
    }

    public ProxyMethodBuilder param(Parameter parameter) {
        params.add(new ProxiedArgument(parameter.getName(), parameter.getOriginType(), parameter.getAnnotations(), parameter.getInitialExpression(), null));
        return this;
    }

    public ProxyMethodBuilder params(Parameter[] parameter) {
        for (Parameter param : parameter) param(param);
        return this;
    }

    /**
     * Adds an array parameter with the given type.
     *
     * @param type The type of the array elements
     * @param name The name of the parameter
     */
    public ProxyMethodBuilder arrayParam(ClassNode type, String name) {
        return arrayParam(type, name, null);
    }

    /**
     * Adds an array parameter with the given type.
     * @param type The type of the array elements
     * @param name The name of the parameter
     */
    public ProxyMethodBuilder arrayParam(ClassNode type, String name, String doc) {
        params.add(new ProxiedArgument(name, type.makeArray(), doc));
        return this;
    }

    public ProxyMethodBuilder delegatingClosureParam(ClassNode delegationTarget) {
        return delegatingClosureParam(delegationTarget, null);
    }

    public ProxyMethodBuilder delegatingClosureParam(ClassNode delegationTarget, String doc) {
        return delegatingClosureParam(delegationTarget, ConstantExpression.NULL, doc);
    }

    public ProxyMethodBuilder delegatingClosureParam(ClassNode delegationTarget, Expression defaultValue, String doc) {
        params.add(new ProxiedArgument(
                "closure",
                nonGeneric(ClassHelper.CLOSURE_TYPE),
                singletonList(createDelegatesToAnnotation(delegationTarget)),
                defaultValue,
                doc));
        return this;
    }

    /**
     * Creates a delegating closure parameter that delegates to the type parameter of an existing class parameter.
     */
    public ProxyMethodBuilder delegatingClosureParam() {
        return delegatingClosureParam(null, null);
    }

    /** Creates a delegating closure parameter for a specific generic type of a {@link DelegatesTo.Target} parameter. */
    public ProxyMethodBuilder delegatingClosureParam(String targetName, int genericTypeIndex, String doc) {
        AnnotationNode annotation = createDelegatesToAnnotation(null);
        annotation.setMember("target", constX(targetName));
        annotation.setMember("genericTypeIndex", constX(genericTypeIndex));
        params.add(new ProxiedArgument(
                "closure",
                nonGeneric(ClassHelper.CLOSURE_TYPE),
                singletonList(annotation),
                ConstantExpression.NULL,
                doc));
        return this;
    }

    private AnnotationNode createDelegatesToAnnotation(ClassNode target) {
        AnnotationNode result = new AnnotationNode(DELEGATES_TO_ANNOTATION);
        if (target != null)
            result.setMember("value", classX(target));
        else
            result.setMember("genericTypeIndex", constX(0));
        result.setMember("strategy", constX(Closure.DELEGATE_ONLY));
        return result;
    }

    public ProxyMethodBuilder constantParam(Object constantValue) {
        params.add(new ConstantArgument(constantValue, false));
        return this;
    }

    public ProxyMethodBuilder constantPrimitveParam(Object constantValue) {
        params.add(new ConstantArgument(constantValue, true));
        return this;
    }

    public ProxyMethodBuilder constantClassParam(ClassNode targetFieldType) {
        params.add(new FixedExpressionArgument(targetFieldType));
        return this;
    }

    public ProxyMethodBuilder thisParam() {
        params.add(new FixedExpressionArgument(varX("this")));
        return this;
    }

    public ProxyMethodBuilder paramsFrom(MethodNode targetMethod) {
        return params(targetMethod.getParameters());
    }

    public ProxyMethodBuilder paramsFromWithoutDefaults(MethodNode targetMethod, int defaultCount) {
        Parameter[] targetMethodParameters = targetMethod.getParameters();
        for (int i = 0; i < targetMethodParameters.length - defaultCount; i++) {
            Parameter param = targetMethodParameters[i];
            // drop default value
            params.add(new ProxiedArgument(param.getName(), param.getOriginType(), param.getAnnotations(), null));
        }
        return this;
    }

    private abstract static class ProxyMethodArgument {
        protected final String name;
        protected final String javaDoc;

        public ProxyMethodArgument(String name, String javaDoc) {
            this.name = name;
            this.javaDoc = javaDoc;
        }

        abstract Optional<Parameter> asProxyMethodParameter();

        Optional<Expression> asInstanceProxyArgument() {
            return Optional.of(varX(name));
        }

        Optional<String> asParameterJavaDoc() {
            return Optional.ofNullable(javaDoc);
        }

        abstract Optional<ClassNode> asInstanceProxyArgumentType();
    }

    private static class ProxiedArgument extends ProxyMethodArgument {
        private final ClassNode type;
        private final List<AnnotationNode> annotations;
        private final Expression defaultValue;

        public ProxiedArgument(String name, ClassNode type, String documentation) {
            this(name, type, null, null, documentation);
        }

        public ProxiedArgument(String name, ClassNode type, List<AnnotationNode> annotations, String documentation) {
            this(name, type, annotations, null, documentation);
        }

        public ProxiedArgument(String name, ClassNode type, List<AnnotationNode> annotations, Expression defaultValue, String documentation) {
            super(name, documentation);
            this.type = type;
            this.annotations = annotations;
            this.defaultValue = defaultValue;
        }

        @Override
        Optional<Parameter> asProxyMethodParameter() {
            Parameter param = GeneralUtils.param(type, name, defaultValue);
            if (annotations != null)
                annotations.forEach(param::addAnnotation);
            return Optional.of(param);
        }

        @Override
        Optional<ClassNode> asInstanceProxyArgumentType() {
            return Optional.of(type);
        }
    }

    private static class ConstantArgument extends ProxyMethodArgument {
        Object constant;
        boolean keepPrimitive;

        public ConstantArgument(Object constant, boolean keepPrimitive) {
            super(null, null);
            this.constant = constant;
            this.keepPrimitive = keepPrimitive;
        }

        @Override
        Optional<Parameter> asProxyMethodParameter() {
            return Optional.empty();
        }

        @Override
        Optional<Expression> asInstanceProxyArgument() {
            return Optional.of(constX(constant));
        }

        @Override
        Optional<ClassNode> asInstanceProxyArgumentType() {
            if (constant == null) return Optional.of(ClassHelper.VOID_TYPE);
            return Optional.of(make(constant.getClass()));
        }
    }

    private static class FixedExpressionArgument extends ProxyMethodArgument {
        final Expression expression;

        public FixedExpressionArgument(ClassNode type) {
            this(classX(type));
        }

        public FixedExpressionArgument(Expression expression) {
            super("none", null);
            this.expression = expression;
        }

        @Override
        Optional<Parameter> asProxyMethodParameter() {
            return Optional.empty();
        }

        @Override
        Optional<Expression> asInstanceProxyArgument() {
            return Optional.of(expression);
        }

        @Override
        Optional<ClassNode> asInstanceProxyArgumentType() {
            if (expression instanceof ClassExpression)
                return Optional.of(CLASS_Type);
            return Optional.of(expression.getType());
        }
    }

    private static class OptionalArgument extends ProxyMethodArgument {
        private final ClassNode type;
        private final boolean doAdd;

        public OptionalArgument(String name, ClassNode type, boolean doAdd, String documentation) {
            super(name, documentation);
            this.type = type;
            this.doAdd = doAdd;
        }

        @Override
        Optional<Parameter> asProxyMethodParameter() {
            if (doAdd)
                return Optional.of(GeneralUtils.param(type, name));
            else
                return Optional.empty();
        }

        @Override
        Optional<String> asParameterJavaDoc() {
            if (doAdd)
                return super.asParameterJavaDoc();
            else
                return Optional.empty();
        }

        @Override
        Optional<Expression> asInstanceProxyArgument() {
            return Optional.of(doAdd ? varX(name) : ConstantExpression.NULL);
        }

        @Override
        Optional<ClassNode> asInstanceProxyArgumentType() {
            return Optional.of(type);
        }

    }

    private static class NamedParamsArgument extends ProxyMethodArgument {

        private final ClassNode targetModel;

        public NamedParamsArgument(String name, String documentation) {
            this(name, documentation, null);
        }

        public NamedParamsArgument(String name, String documentation, ClassNode targetModel) {
            super(name, documentation);
            this.targetModel = targetModel;
        }

        @Override
        Optional<Parameter> asProxyMethodParameter() {
            GenericsType wildcard = new GenericsType(ClassHelper.OBJECT_TYPE);
            wildcard.setWildcard(true);
            Parameter result = new Parameter(makeClassSafeWithGenerics(ClassHelper.MAP_TYPE, new GenericsType(ClassHelper.STRING_TYPE), wildcard), name);
            if (targetModel != null)
                NamedMapMetadata.target(result, targetModel);
            return Optional.of(result);
        }

        @Override
        Optional<ClassNode> asInstanceProxyArgumentType() {
            return Optional.of(makeClassSafeWithGenerics(ClassHelper.MAP_TYPE, new GenericsType(ClassHelper.STRING_TYPE), new GenericsType(ClassHelper.OBJECT_TYPE)));
        }
    }
}
