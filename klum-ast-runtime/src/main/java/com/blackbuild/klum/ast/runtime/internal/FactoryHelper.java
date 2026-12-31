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
package com.blackbuild.klum.ast.runtime.internal;
import com.blackbuild.klum.ast.runtime.KlumModelException;
import com.blackbuild.klum.ast.runtime.KlumBuilder;

import com.blackbuild.annodocimal.annotations.InlineJavadocs;
import com.blackbuild.klum.ast.DSL;
import com.blackbuild.klum.ast.PostApply;
import com.blackbuild.klum.ast.PostCreate;
import com.blackbuild.klum.ast.runtime.internal.process.BreadcrumbCollector;
import com.blackbuild.klum.ast.runtime.internal.process.PhaseDriver;
import groovy.lang.*;
import groovy.transform.Undefined;
import groovy.util.DelegatingScript;
import org.codehaus.groovy.control.CompilerConfiguration;
import org.codehaus.groovy.runtime.InvokerHelper;
import org.codehaus.groovy.runtime.ResourceGroovyMethods;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.net.URL;
import java.nio.file.Paths;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Helper methods fro use in convenience factories. This will eventually take a lot of code from
 * the AST generated methods.
 */
@InlineJavadocs
public class FactoryHelper extends GroovyObjectSupport {

    public static final String MODEL_CLASS_KEY = "model-class";
    private static final String TYPE_HINT = "@type";
    private static final String SCRIPT_SOURCE_TYPE = "script";

    static {
        BreadCrumbVerbInterceptor.registerClass(FactoryHelper.class);
    }

    private FactoryHelper() {
        // static only
    }

    /** Internal scope for Template-definition import paths that need nested Builder composition. */
    public static <T> T withTemplateDefinition(Supplier<T> action) {
        return TemplateManager.withTemplateDefinition(action);
    }

    public static <T> InternalKlumBuilder<T> createBuilder(Class<T> type, String key) {
        return createBuilder(type, key, null);
    }

    public static <T> InternalKlumBuilder<T> createBuilder(Class<T> type, String key, String breadcrumbPathExtension) {
        return createBuilder(type, key, breadcrumbPathExtension, false);
    }

    private static <T> InternalKlumBuilder<T> createBuilder(Class<T> type, String key,
                                                            @Nullable String breadcrumbPathExtension, boolean template) {
        if (!template && !DslHelper.isInstantiable(type))
            throw new KlumModelException("Cannot instantiate abstract class " + type.getName());
        try {
            Class<? extends InternalKlumBuilder<?>> builderType = template
                    ? GeneratedBuilderSupport.templateBuilderTypeFor(type) : GeneratedBuilderSupport.builderTypeFor(type);
            Constructor<? extends InternalKlumBuilder<?>> constructor = builderType.getDeclaredConstructor(String.class);
            if (!constructor.trySetAccessible())
                throw new KlumModelException("Cannot access generated Builder constructor for " + type.getName());
            InternalKlumBuilder<T> builder = (InternalKlumBuilder<T>) constructor.newInstance(key);
            if (!template)
                PhaseDriver.attachToCurrentConstructionSession(builder);
            if (breadcrumbPathExtension != null)
                builder.setBreadcrumbPath(BreadcrumbCollector.getInstance().getFullPath() + "/" + breadcrumbPathExtension);
            else if (BreadcrumbCollector.hasInstance())
                builder.setBreadcrumbPath(BreadcrumbCollector.getInstance().getFullPath());
            builder.setCurrentTemplates(TemplateManager.getInstance().getCurrentTemplates());
            if (template)
                builder.markAsTemplate();
            return builder;
        } catch (ReflectiveOperationException e) {
            throw new KlumModelException("Could not instantiate generated Builder for " + type.getName(), e);
        }
    }

    private static <T> InternalKlumBuilder<T> createTemplateBuilder(Class<T> type) {
        InternalKlumBuilder<T> builder = createBuilder(type, null, null, true);
        builder.setModelPath("<root>");
        return builder;
    }

    /** Internal adapter hook for importing a value-only Template without a Groovy configuration source. */
    public static <T> KlumBuilder<T> createTemplateBuilderForImport(Class<T> type) {
        return createTemplateBuilder(type);
    }

    /** Internal adapter hook for a nested Template value imported without a Groovy configuration source. */
    public static <T> KlumBuilder<T> createTemplateBuilderForImport(Class<T> type, String key) {
        return createBuilder(type, key, null, true);
    }

    @SuppressWarnings("java:S1452") // the concrete generated Builder type is selected from the recipe at runtime
    static InternalKlumBuilder<?> createRecipeBuilder(Class<?> declaredType, Object recipe, Object keyHint, boolean template) {
        return createRecipeBuilder(declaredType, recipe, keyHint, template, null);
    }

    @SuppressWarnings("java:S1452") // the concrete generated Builder type is selected from the recipe at runtime
    static InternalKlumBuilder<?> createRecipeBuilder(Class<?> declaredType, Object recipe, Object keyHint, boolean template,
                                              String breadcrumbPathExtension) {
        Class<?> effectiveType = effectiveRecipeType(declaredType, recipe);
        String key = recipeKey(effectiveType, recipe);
        if (key == null && keyHint != null)
            key = keyHint.toString();
        return createBuilder(effectiveType, key, breadcrumbPathExtension, template);
    }

    private static Class<?> effectiveRecipeType(Class<?> declaredType, Object recipe) {
        if (recipe instanceof Map)
            return deduceClass(declaredType, (String) ((Map<?, ?>) recipe).get(TYPE_HINT));

        Class<?> recipeType = recipe instanceof InternalKlumBuilder
                ? ((InternalKlumBuilder<?>) recipe).getModelType()
                : recipe.getClass();
        if (declaredType.isAssignableFrom(recipeType)
                && DslHelper.isInstantiable(recipeType)
                && GeneratedBuilderSupport.hasBuilderFor(recipeType))
            return recipeType;
        return deduceClass(declaredType, null);
    }

    private static String recipeKey(Class<?> effectiveType, Object recipe) {
        return DslHelper.getKeyField(effectiveType)
                .map(Field::getName)
                .map(name -> recipeValue(recipe, name))
                .map(Object::toString)
                .orElse(null);
    }

    private static Object recipeValue(Object recipe, String name) {
        if (recipe instanceof Map)
            return ((Map<?, ?>) recipe).get(name);
        if (recipe instanceof InternalKlumBuilder)
            return ((InternalKlumBuilder<?>) recipe).getInstanceAttribute(name);
        return DslHelper.getAttributeValue(name, recipe);
    }

    /**
     * Creates and configures a composition child without entering another phase lifecycle.
     * The root Builder traversal will process and materialize it together with its owner.
     */
    public static <T> InternalKlumBuilder<T> createNestedBuilder(Class<T> type, Map<String, ?> values, String key) {
        return prepareNestedBuilder(type, key, false, builder -> builder.applyOnly(values, null));
    }

    static <T> InternalKlumBuilder<T> prepareNestedBuilder(Class<T> type, String key, boolean template,
                                                   Consumer<InternalKlumBuilder<T>> configuration) {
        return prepareBuilder(createBuilder(type, key, null, template), template, configuration);
    }

    static InternalKlumBuilder<?> prepareNestedBuilderFromTemplate(Class<?> declaredType, Object template, Closure<?> configuration) {
        InternalKlumBuilder<?> builder = createRecipeBuilder(declaredType, template, null, false);
        return prepareBuilder(builder, false, nestedBuilder -> {
            nestedBuilder.copyFrom(template);
            nestedBuilder.applyOnly(null, configuration);
        });
    }

    private static <T> InternalKlumBuilder<T> prepareBuilder(InternalKlumBuilder<T> builder, boolean template,
                                                      Consumer<InternalKlumBuilder<T>> configuration) {
        if (template)
            builder.markAsTemplate();
        builder.copyFromTemplate();
        return configureBuilder(builder, template, configuration);
    }

    private static <T> InternalKlumBuilder<T> configureBuilder(InternalKlumBuilder<T> builder, boolean template,
                                                              Consumer<InternalKlumBuilder<T>> configuration) {
        if (!template)
            LifecycleHelper.executeLifecycleMethods(builder, PostCreate.class);
        configuration.accept(builder);
        if (!template)
            LifecycleHelper.executeLifecycleMethods(builder, PostApply.class);
        return builder;
    }

    @SuppressWarnings("java:S1452") // completed models retain their runtime-generated Builder type
    static InternalKlumBuilder<?> wrapCompletedModel(Object model) {
        if (!DslHelper.isDslObject(model))
            throw new KlumModelException("Only completed DSL Objects can be wrapped");
        Class<Object> modelType = (Class<Object>) model.getClass();
        String key = DslHelper.getKeyField(modelType)
                .map(Field::getName)
                .map(name -> InvokerHelper.getProperty(model, name))
                .map(Object::toString)
                .orElse(null);
        InternalKlumBuilder<Object> builder = createBuilder(modelType, key);
        builder.sealTo(model);
        return builder;
    }

    /**
     * Creates an instance of the given class by reading the model script class from the classpath.
     * <p>
     * The model script is determined by reading the properties file META-INF/klum-model/&lt;type&gt;.properties,
     * which must contain the key 'model-class' with the fully qualified class name of the model script.
     * </p>
     *
     * @param type The type to create
     * @param <T>  The type to create
     * @return The created instance
     */
    public static <T> T createFromClasspath(Class<T> type) {
        return createFromClasspath(type, Thread.currentThread().getContextClassLoader());
    }

    /**
     * Creates an instance of the given class by reading the model script class from the classpath.
     * <p>
     * The model script is determined by reading the properties file META-INF/klum-model/&lt;type&gt;.properties,
     * which must contain the key 'model-class' with the fully qualified class name of the model script.
     * The properties and the script class is loaded using the given class loader.
     * </p>
     *
     * @param type   The type to create
     * @param loader The class loader to load the script name and class from
     * @param <T>    The type to create
     * @return The created instance
     */
    public static <T> T createFromClasspath(Class<T> type, ClassLoader loader) {
        return createFromClasspath(type, loader, scriptType -> createFrom(type, scriptType));
    }

    /** Loads a root recipe and overlay using the ordinary context class loader. */
    public static <T> T createFromClasspath(Class<T> type, Closure<?> overlay) {
        return createFromClasspath(type, Thread.currentThread().getContextClassLoader(), overlay);
    }

    /** Resolves the conventional marker and reuses the guarded root recipe/overlay lifecycle. */
    public static <T> T createFromClasspath(Class<T> type, ClassLoader loader, Closure<?> overlay) {
        return createFromClasspath(type, loader, scriptType -> createFrom(type, scriptType, overlay));
    }

    /** Loads the conventional classpath script as a Template recipe or a value-only Model snapshot. */
    public static <T> T createTemplateFromClasspath(Class<T> type, ClassLoader loader) {
        return createFromClasspath(type, loader, scriptType -> createTemplateFromScript(type, scriptType));
    }

    private static <T> T createFromClasspath(Class<T> type, ClassLoader loader,
                                            Function<Class<? extends Script>, T> createFromScript) {
        BreadcrumbCollector.getInstance().setType("classpath");
        String path = "META-INF/klum-model/" + type.getName() + ".properties";

        try (InputStream stream = loader.getResourceAsStream(path)) {
            assertResourceExists(path, stream);

            String configModelClassName = readModelClass(path, stream);

            return createModelFrom(loader, path, configModelClassName, createFromScript);

        } catch (IOException e) {
            throw new KlumModelException("Error while reading marker properties.", e);
        }
    }

    private static void assertResourceExists(String path, InputStream stream) {
        if (stream == null)
            throw new KlumModelException("File " + path + " not found in classpath.");
    }

    private static String readModelClass(String path, InputStream stream) throws IOException {
        Properties marker = new Properties();
        marker.load(stream);
        String configModelClassName = marker.getProperty(MODEL_CLASS_KEY);
        if (configModelClassName == null)
            throw new KlumModelException("No entry 'model-class' found in " + path);
        return configModelClassName;
    }

    @SuppressWarnings("unchecked")
    private static <T> T createModelFrom(ClassLoader loader, String path, String configModelClassName,
                                         Function<Class<? extends Script>, T> createFromScript) {
        try {
            Class<? extends Script> modelClass = (Class<? extends Script>) loader.loadClass(configModelClassName);
            return createFromScript.apply(modelClass);
        } catch (ClassNotFoundException e) {
            throw new KlumModelException("Class '" + configModelClassName + "' defined in " + path + " does not exist", e);
        } catch (Exception e) {
            throw new KlumModelException("Could not read model from " + configModelClassName, e);
        }
    }

    /**
     * Creates an instance of the given type by running the given script.
     * <p>
     * The script can either be a regular script or a delegating script. A regular script will be instantiated
     * and executed, the result will be returned. If the script returns the wrong type, an error will be thrown.
     * For a delegating script, a new instance of the given type will be created and the script run as a closure
     * on the RW instance.
     * </p>
     * <p>
     * Basically, a regular script must start with {@code Type.Create...}, while a delegating script should only
     * contain the body of the configuration closure.
     * </p>
     * <p>For a keyed type with a delegating script, the simple name of the script is used as the key, for a
     * regular script, the script itself is responsible to provide the key.</p>
     *
     * @param type       The type to create
     * @param scriptType The script to run
     * @param <T>        The type to create
     * @return The created instance
     */
    public static <T> T createFrom(Class<T> type, Class<? extends Script> scriptType) {
        BreadcrumbCollector.getInstance().setType(SCRIPT_SOURCE_TYPE).setQualifier(DslHelper.shortNameFor(scriptType));
        if (DelegatingScript.class.isAssignableFrom(scriptType))
            return createFromDelegatingScript(type, scriptType.getSimpleName(), (DelegatingScript) InvokerHelper.invokeConstructorOf(scriptType, null));
        Object result = InvokerHelper.runScript(scriptType, null);
        if (!type.isInstance(result))
            throw new KlumModelException("Script " + scriptType.getName() + " did not return an instance of " + type.getName());
        //noinspection unchecked
        return (T) result;
    }

    /** Runs a compiled root recipe and cloned overlay in the ordinary configuration-only interval. */
    public static <T> T createFrom(Class<T> type, Class<? extends Script> scriptType, Closure<?> overlay) {
        BreadcrumbCollector.getInstance().setType(SCRIPT_SOURCE_TYPE).setQualifier(DslHelper.shortNameFor(scriptType));
        if (!DelegatingScript.class.isAssignableFrom(scriptType)) {
            throw new KlumModelException("Recipe overlays require a DelegatingScript, but " + scriptType.getName()
                    + " is not one. Use Create.From(scriptClass) without an overlay, or provide a DelegatingScript recipe.");
        }
        String key = DslHelper.isKeyed(type) ? scriptType.getSimpleName() : null;
        return doCreate(key, () -> createBuilder(type, key), builder -> {
            BuilderDispatchSupport.run((DelegatingScript) InvokerHelper.invokeConstructorOf(scriptType, null), builder);
            builder.applyOnly(null, overlay == null ? null : (Closure<?>) overlay.clone());
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> T createTemplateFromScript(Class<T> type, Class<? extends Script> scriptType) {
        BreadcrumbCollector.getInstance().setType(SCRIPT_SOURCE_TYPE).setQualifier(DslHelper.shortNameFor(scriptType));
        if (DelegatingScript.class.isAssignableFrom(scriptType)) {
            return doCreateTemplate(type, builder -> BuilderDispatchSupport.run(
                    (DelegatingScript) InvokerHelper.invokeConstructorOf(scriptType, null), builder));
        }
        T result = createFrom(type, scriptType);
        if (TemplateManager.isTemplate(result))
            return result;
        // Ordinary scripts have already completed their lifecycle; only their values can be copied.
        return doCreateTemplate((Class<T>) result.getClass(), builder -> builder.copyFrom(result));
    }

    private static <T> T createFromDelegatingScript(Class<T> type, @Nullable String key, DelegatingScript script) {
        Consumer<InternalKlumBuilder<T>> apply = builder -> BuilderDispatchSupport.run(script, builder);

        if (DslHelper.isKeyed(type))
            return doCreate(key, () -> createBuilder(type, key), apply);
        else
            return doCreate(null, () -> createBuilder(type, null), apply);
    }

    private static <T> T doCreate(@Nullable String key, Supplier<? extends InternalKlumBuilder<T>> createBuilder,
                                  Consumer<InternalKlumBuilder<T>> apply) {
        return BreadcrumbCollector.withBreadcrumb(null, null, key,
                () -> PhaseDriver.withBuilderLifecycle(createBuilder, builder -> {
                    builder.copyFromTemplate();
                    RootInitializerScope.initialize(builder);
                    configureBuilder(builder, false, apply);
                })
        );
    }

    /** Configuration-only root adapter; retains the ordinary preparation and completion lifecycle. */
    static <T> T createWithConfiguration(Class<T> type, @Nullable String key,
                                         Consumer<InternalKlumBuilder<T>> configuration) {
        return doCreate(key, () -> createBuilder(type, key), configuration);
    }

    /**
     * Creates a new instance of the given type using the provided values, key and config closure.
     * <p>
     * First the class is instantiated using the key as constructor argument if keyed. Then the values are applied
     * by using the keys as method names of the RW instance and the values as the single argument of that method.
     * Finally the config closure is applied to the RW instance.
     * </p>
     *
     * @param type   The type to create
     * @param values The value map to apply
     * @param key    The key to use for instantiation, ignored if the type is not keyed
     * @param body   The config closure to apply
     * @param <T>    The type to create
     * @return The created instance
     */
    public static <T> T create(Class<T> type, @Nullable Map<String, ?> values, @Nullable String key,
                                @Nullable Closure<?> body) {
        return doCreate(key, () -> createBuilder(type, key), builder -> builder.applyOnly(values, body));
    }

    public static <T> InternalKlumBuilder<T> createAsBuilder(Class<T> type, @Nullable Map<String, ?> values,
                                                             @Nullable String key, @Nullable Closure<?> body,
                                                             String operation) {
        boolean template = TemplateManager.isDefiningTemplate();
        if (!template)
            PhaseDriver.requireActiveConstructionSession();
        return BreadcrumbCollector.withBreadcrumb(DslHelper.shortNameFor(type) + ".AsBuilder()." + operation, null, key,
                () -> prepareNestedBuilder(type, key, template, builder -> builder.applyOnly(values, body)));
    }

    /**
     * Creates an instance of the given type by reading the given URL, compiling it into a delegating script
     * and applying it to a newly created instance.
     *
     * @param type The type to create
     * @param src  The URL to read
     * @param <T>  The type to create
     * @return The created instance
     */
    public static <T> T createFrom(Class<T> type, URL src, @Nullable Function<URL, String> keyProvider,
                                   @Nullable ClassLoader loader) {
        BreadcrumbCollector.getInstance().setType("url").setQualifier(src.toString());
        if (keyProvider == null)
            keyProvider = FactoryHelper::extractKeyFromUrl;
        String key = keyProvider.apply(src);
        try {
            return doCreateFromText(type, key, ResourceGroovyMethods.getText(src), loader);
        } catch (IOException e) {
            throw new KlumModelException(e);
        }
    }

    /**
     * Creates an instance of the given type by compiling the given text into a delegating script
     * and applying it to a newly created instance.
     *
     * @param type The type to create
     * @param name The name of the script, only relevant for keyed types
     * @param <T>  The type to create
     * @return The created instance
     */
    public static <T> T createFrom(Class<T> type, @Nullable String name, String text, @Nullable ClassLoader loader) {

        return BreadcrumbCollector.withBreadcrumb(null, "text", name, () -> doCreateFromText(type, name, text, loader));
    }

    private static <T> T doCreateFromText(Class<T> type, @Nullable String name, String text, @Nullable ClassLoader loader) {
        GroovyShell shell = createGroovyShell(loader);
        Script parse = name != null ? shell.parse(text, name) : shell.parse(text);
        return createFromDelegatingScript(type, name, (DelegatingScript) parse);
    }

    @NotNull
    private static GroovyShell createGroovyShell(@Nullable ClassLoader loader) {
        GroovyClassLoader gLoader = new GroovyClassLoader(loader != null ? loader : Thread.currentThread().getContextClassLoader());
        CompilerConfiguration compilerConfiguration = new CompilerConfiguration();
        compilerConfiguration.setScriptBaseClass(DelegatingScript.class.getName());
        compilerConfiguration.setParameters(true);
        compilerConfiguration.getOptimizationOptions().put("groovydoc", Boolean.TRUE);
        return new GroovyShell(gLoader, compilerConfiguration);
    }

    /**
     * Creates an instance of the given type by reading the given file, compiling it into a delegating script
     * and applying it to a newly created instance.
     *
     * @param type The type to create
     * @param file The file to read
     * @param keyProvider The function to provide the key from the file, usually some kind of name extraction
     * @param loader The classloader to use for creating the script
     * @param <T>  The type to create
     * @return The created instance
     */
    public static <T> T createFrom(Class<T> type, File file, @Nullable Function<File, String> keyProvider,
                                   @Nullable ClassLoader loader) {
        BreadcrumbCollector.getInstance().setType("file").setQualifier(file.getPath());
        if (keyProvider == null)
            keyProvider = FactoryHelper::extractKeyFromFile;
        try {
            return doCreateFromText(type, keyProvider.apply(file), ResourceGroovyMethods.getText(file), loader);
        } catch (IOException e) {
            throw new KlumModelException(e);
        }
    }

    /**
     * Creates a template of the given type by reading the given resource, compiling it into a delegating script
     * and applying it to a newly created instance.
     * <p>
     * Template instance don't run lifecycle phases/methods.
     * </p>
     *
     * @param type       The type to create
     * @param scriptFile The resource to read
     * @param <T>        The type to create
     * @return The created instance
     */
    public static <T> T createAsTemplate(Class<T> type, File scriptFile, @Nullable ClassLoader loader) {
        try {
            return createAsTemplate(type, ResourceGroovyMethods.getText(scriptFile), loader);
        } catch (IOException e) {
            throw new KlumModelException(e);
        }
    }

    /**
     * Creates a template of the given type by reading the given resource, compiling it into a delegating script
     * and applying it to a newly created instance.
     * <p>
     * Template instance don't run lifecycle phases/methods.
     * </p>
     *
     * @param type The type to create
     * @param text The script text
     * @param <T>  The type to create
     * @return The created instance
     */
    public static <T> T createAsTemplate(Class<T> type, String text, @Nullable ClassLoader loader) {
        return doCreateTemplate(type, builder -> {
            DelegatingScript script = (DelegatingScript) createGroovyShell(loader).parse(text);
            BuilderDispatchSupport.run(script, builder);
        });
    }

    /**
     * Creates a template of the given type by reading the given resource, compiling it into a delegating script
     * and applying it to a newly created instance.
     * <p>
     * Template instance don't run lifecycle phases/methods.
     * </p>
     *
     * @param type   The type to create
     * @param script The resource to read
     * @param <T>    The type to create
     * @return The created instance
     */
    public static <T> T createAsTemplate(Class<T> type, URL script, @Nullable ClassLoader loader) {
        try {
            return createAsTemplate(type, ResourceGroovyMethods.getText(script), loader);
        } catch (IOException e) {
            throw new KlumModelException(e);
        }
    }

    /**
     * Creates a new template instance of the given type using the provided values and config closure.
     * <p>
     * The values are applied by using the keys as method names of the RW instance and the values as the single argument
     * of that method. Finally the config closure is applied to the RW instance.
     * Template instance don't run lifecycle phases/methods.
     * </p>
     *
     * @param type    The type to create
     * @param values  The value map to apply
     * @param closure The optional config closure to apply
     * @param <T>     The type to create
     * @return The created instance
     */
    public static <T> T createAsTemplate(Class<T> type, @Nullable Map<String, ?> values, @Nullable Closure<?> closure) {
        return doCreateTemplate(type, builder -> builder.applyOnly(values, closure));
    }

    static <T> T doCreateTemplate(Class<T> type, Consumer<InternalKlumBuilder<T>> configuration) {
        return BreadcrumbCollector.withBreadcrumb(() ->
            withTemplateDefinition(() -> {
                InternalKlumBuilder<T> builder = createTemplateBuilder(type);
                builder.copyFromTemplate();
                configuration.accept(builder);
                return (T) InternalKlumBuilder.materializeGraph(builder);
            })
        );
    }

    private static String extractKeyFromUrl(URL url) {
        return extractKeyFromFilename(Paths.get(url.getPath()).getFileName().toString());
    }

    private static String extractKeyFromFile(File f) {
        String filename = f.getName();
        return extractKeyFromFilename(filename);
    }

    private static @NotNull String extractKeyFromFilename(String filename) {
        int endIndex = filename.lastIndexOf('.');
        return endIndex == -1 ? filename : filename.substring(0, endIndex);
    }

    public static <T> T createFromMap(Class<T> type, Map<String, Object> configMap) {
        Class<T> effectiveType = deduceClass(type, (String) configMap.get(TYPE_HINT));
        String key = keyFromMap(effectiveType, configMap);
        return doCreate(key, () -> createBuilder(effectiveType, key), builder -> builder.copyFrom(configMap));
    }

    public static <T> InternalKlumBuilder<T> createFromMapAsBuilder(Class<T> type, Map<String, Object> configMap) {
        boolean template = TemplateManager.isDefiningTemplate();
        if (!template)
            PhaseDriver.requireActiveConstructionSession();
        Class<T> effectiveType = deduceClass(type, (String) configMap.get(TYPE_HINT));
        String key = keyFromMap(effectiveType, configMap);
        return BreadcrumbCollector.withBreadcrumb(DslHelper.shortNameFor(type) + ".AsBuilder().FromMap", null, key,
                () -> prepareNestedBuilder(effectiveType, key, template, builder -> builder.copyFrom(configMap)));
    }

    public static <T> InternalKlumBuilder<T> createFromAsBuilder(Class<T> type, Class<? extends Script> scriptType) {
        boolean template = TemplateManager.isDefiningTemplate();
        if (!template)
            PhaseDriver.requireActiveConstructionSession();
        if (!DelegatingScript.class.isAssignableFrom(scriptType))
            throw new KlumModelException("Create.AsBuilder().From only accepts DelegatingScript configuration recipes. "
                    + "A regular Script may materialize a completed DSL Object and cannot join owned composition; "
                    + "use a DelegatingScript, Create.AsBuilder().With/FromMap, or run the Script as a root with Create.From.");

        String key = DslHelper.isKeyed(type) ? scriptType.getSimpleName() : null;
        String scriptName = DslHelper.shortNameFor(scriptType);
        return BreadcrumbCollector.withBreadcrumb(
                DslHelper.shortNameFor(type) + ".AsBuilder().From", SCRIPT_SOURCE_TYPE, scriptName,
                () -> prepareNestedBuilder(type, key, template, builder -> {
                    DelegatingScript script = (DelegatingScript) InvokerHelper.invokeConstructorOf(scriptType, null);
                    BuilderDispatchSupport.run(script, builder);
                }));
    }

    /**
     * Restores serialized field state into a Builder and then runs the complete lifecycle.
     *
     * <p>This ordering is the explicitly provisional Jackson policy from issue #428:
     * mutating callbacks run again after restoration and may therefore be non-idempotent.</p>
     */
    public static <T> T createFromSerializedState(Class<T> type, Map<String, Object> serializedState) {
        Class<T> effectiveType = deduceClass(type, (String) serializedState.get(TYPE_HINT));
        String key = keyFromMap(effectiveType, serializedState);
        return BreadcrumbCollector.withBreadcrumb(null, null, key, () ->
                PhaseDriver.withBuilderLifecycle(
                        () -> createBuilder(effectiveType, key),
                        builder -> {
                            builder.copyFromTemplate();
                            builder.copyFrom(serializedState);
                            LifecycleHelper.executeLifecycleMethods(builder, PostCreate.class);
                            LifecycleHelper.executeLifecycleMethods(builder, PostApply.class);
                        }
                )
        );
    }

    private static String keyFromMap(Class<?> type, Map<String, Object> values) {
        return DslHelper.getKeyField(type)
                .map(Field::getName)
                .map(values::get)
                .map(Object::toString)
                .orElse(null);
    }

    private static <T> Class<T> deduceClass(Class<T> baseType, String typeHint) {
        if (typeHint == null) {
            Class<T> result = getTypeOrDefaultType(baseType);
            if (DslHelper.isInstantiable(result)) return result;
            throw new KlumModelException("Cannot deduce type from base type " + baseType.getName() + " without a type hint");
        }

        ClassLoader loader = baseType.getClassLoader();

        List<String> typeNameVariants = new ArrayList<>();
        typeNameVariants.add(typeHint);
        typeNameVariants.add(baseType.getPackage().getName() + "." + typeHint);

        DSL dsl = baseType.getAnnotation(DSL.class);
        if (dsl != null && !dsl.stripSuffix().isEmpty()) {
            typeNameVariants.add(dsl.stripSuffix() + typeHint);
            typeNameVariants.add(dsl.stripSuffix() + baseType.getPackage().getName() + "." + typeHint);
        }

        return typeNameVariants.stream()
                .map(name -> safeLoadClass(name, loader, baseType))
                .filter(Objects::nonNull)
                .findFirst()
                .orElseThrow(() -> new KlumModelException("Could not find class for type hint " + typeHint + ", variants tried: " + typeNameVariants));
    }

    private static <T> Class<T> safeLoadClass(String className, ClassLoader loader, Class<T> baseType) {
        try {
            Class<T> loadedClass = (Class<T>) loader.loadClass(className);
            if (!baseType.isAssignableFrom(loadedClass))
                throw new KlumModelException("Class " + loadedClass.getName() + " is not a subclass of " + baseType.getName());
            return loadedClass;
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

    public static <T> Class<T> getTypeOrDefaultType(Class<T> type) {
        DSL annotation = type.getAnnotation(DSL.class);
        Class<?> defaultImpl = annotation.defaultImpl();
        //noinspection unchecked - already verified via CheckDslDefaultImpl
        return defaultImpl.equals(Undefined.class) ? type : (Class<T>) defaultImpl;
    }
}
