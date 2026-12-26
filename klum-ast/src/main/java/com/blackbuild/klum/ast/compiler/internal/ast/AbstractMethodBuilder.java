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
import com.blackbuild.klum.ast.ParameterAnnotation;
import com.blackbuild.klum.ast.compiler.internal.doc.DocUtil;
import com.blackbuild.klum.ast.compiler.internal.common.MethodBuilderException;
import groovy.lang.DelegatesTo;
import groovyjarjarasm.asm.Opcodes;
import org.codehaus.groovy.ast.*;
import org.codehaus.groovy.ast.stmt.Statement;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import static com.blackbuild.klum.ast.compiler.internal.ast.DslAstHelper.*;
import static org.codehaus.groovy.ast.ClassHelper.make;

@SuppressWarnings("unchecked")
public abstract class AbstractMethodBuilder<T extends AbstractMethodBuilder<?>> {

    static final String SOURCE_FIELD_METADATA_KEY = AbstractMethodBuilder.class.getName() + ".sourceField";

    protected static final ClassNode CLASSLOADER_TYPE = make(ClassLoader.class);
    protected static final ClassNode THREAD_TYPE = make(Thread.class);
    protected static final ClassNode PARAMETER_ANNOTATION_TYPE = make(ParameterAnnotation.class);
    protected static final ClassNode DEPRECATED_NODE = make(Deprecated.class);
    protected static final ClassNode[] EMPTY_EXCEPTIONS = new ClassNode[0];
    protected static final Parameter[] EMPTY_PARAMETERS = new Parameter[0];
    protected static final ClassNode DELEGATES_TO_ANNOTATION = make(DelegatesTo.class);
    protected static final ClassNode DELEGATES_TO_TARGET_ANNOTATION = make(DelegatesTo.Target.class);

    protected final String name;
    protected final List<ClassNode> exceptions = new ArrayList<>();
    protected final Set<String> tags = new HashSet<>();
    private Class<?> generator = DSLASTTransformation.class;
    protected int modifiers;
    protected ClassNode returnType = ClassHelper.VOID_TYPE;
    protected DeprecationType deprecationType;
    protected boolean optional;
    protected ASTNode sourceLinkTo;
    protected KlumDocumentation documentation = new KlumDocumentation();
    protected GenericsType[] genericsTypes;

    protected AbstractMethodBuilder(String name) {
        this.name = name;
    }

    public T returning(ClassNode returnType) {
        return returning(returnType, null);
    }

    public T returning(ClassNode returnType, String documentation) {
        this.returnType = returnType;
        if (documentation != null)
            this.documentation.returnType(documentation);
        return (T) this;
    }

    public T linkToField(AnnotatedNode annotatedNode) {
        return (T) inheritDeprecationFrom(annotatedNode)
                .sourceLinkTo(annotatedNode)
                .withDocumentation(doc -> doc.templates(DocUtil.getTemplatesFor(annotatedNode)));
    }

    public T linkToMethod(MethodNode annotatedNode) {
        return (T) inheritDeprecationFrom(annotatedNode)
                .sourceLinkTo(annotatedNode);
    }

    public T inheritDeprecationFrom(AnnotatedNode annotatedNode) {
        if (!annotatedNode.getAnnotations(DEPRECATED_NODE).isEmpty()) {
            return deprecated();
        }
        return (T) this;
    }

    public T sourceLinkTo(ASTNode sourceLinkTo) {
        this.sourceLinkTo = sourceLinkTo;
        return (T) this;
    }

    public T documentationTitle(String text) {
        documentation.title(text);
        return (T) this;
    }

    public T documentationParagraph(String text) {
        documentation.p(text);
        return (T) this;
    }

    public T withDocumentation(Consumer<KlumDocumentation> action) {
        action.accept(documentation);
        return (T) this;
    }

    T generatedBy(Class<?> generator) {
        this.generator = generator;
        return (T) this;
    }

    public T tag(String tag) {
        tags.add(tag);
        return (T) this;
    }

    /**
     * Marks this method as optional. If set, {@link #addTo(ClassNode)} does not throw an error if the method already exists.
     */
    public T optional() {
        this.optional = true;
        return (T) this;
    }

    /**
     * Sets the modifiers as defined by {@link Opcodes}.
     */
    public T mod(int modifier) {
        modifiers |= modifier;
        return (T) this;
    }

    protected T deprecated(DeprecationType type,  String reason) {
        deprecationType = type;
        documentation.deprecated(reason);
        return (T) this;
    }

    public T deprecated() {
        return deprecated(DeprecationType.DEPRECATED, null);
    }

    public T deprecated(String reason) {
        return deprecated(DeprecationType.DEPRECATED, reason);
    }

    public T forRemoval() {
        return deprecated(DeprecationType.FOR_REMOVAL, null);
    }

    public T forRemoval(String reason) {
        return deprecated(DeprecationType.FOR_REMOVAL, reason);
    }

    public T setGenericsTypes(GenericsType[] genericsTypes) {
        this.genericsTypes = genericsTypes;
        return (T) this;
    }

    public MethodNode addTo(ClassNode target) {
        return doAddTo(target);
    }

    protected MethodNode doAddTo(ClassNode target) {
        Parameter[] parameterArray = getMethodParameters();
        MethodNode existing = target.getDeclaredMethod(name, parameterArray);

        if (existing != null) {
            if (optional)
                return null;
            else
                throw new MethodBuilderException("Method " + existing + " is already defined.", existing);
        }

        MethodNode method = target.addMethod(
                name,
                modifiers,
                returnType,
                parameterArray,
                exceptions.toArray(EMPTY_EXCEPTIONS),
                getMethodBody()
        );

        if (genericsTypes != null)
            method.setGenericsTypes(genericsTypes);

        if (sourceLinkTo != null)
            method.setSourcePosition(sourceLinkTo);
        if (sourceLinkTo instanceof FieldNode field)
            method.setNodeMetaData(SOURCE_FIELD_METADATA_KEY, field);

        if (deprecationType != null)
            method.addAnnotation(deprecationType.toNode());

        if (!hasAnnotation(target, KLUM_GENERATED_CLASSNODE)) {
            // Default Builder exclusions replaced the type marker. Explicit generator tags already project to the public API.
            if (generator == DSLASTTransformation.class && GeneratedDslSupport.isSchemaBuilder(target))
                GeneratedDslSupport.markBuilderScaffolding(method, generator, tags);
            else
                method.addAnnotation(createGeneratedAnnotation(generator, tags));
        }
        postProcessMethod(method);
        return method;
    }

    protected void postProcessMethod(MethodNode method) {
        AstDocumentation.attach(method, documentation.rendered());
    }

    protected abstract Parameter[] getMethodParameters();

    protected abstract Statement getMethodBody();

    /**
     * Copies the documentation from the given source element.
     */
    public T copyDocFrom(AnnotatedNode source) {
        AstDocumentation.extractExact(source).ifPresent(documentation::replace);
        return (T) this;
    }

    public T copyDocTemplatesFrom(AnnotatedNode source) {
        AstDocumentation.extractExact(source).ifPresent(sourceDocumentation -> documentation.templates(sourceDocumentation.getTemplateValues()));
        return (T) this;
    }
}
