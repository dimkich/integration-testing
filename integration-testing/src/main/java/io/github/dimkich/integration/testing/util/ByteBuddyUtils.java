package io.github.dimkich.integration.testing.util;

import lombok.Cleanup;
import lombok.Getter;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.ClassFileVersion;
import net.bytebuddy.agent.ByteBuddyAgent;
import net.bytebuddy.asm.AsmVisitorWrapper;
import net.bytebuddy.description.field.FieldDescription;
import net.bytebuddy.description.field.FieldList;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.method.MethodList;
import net.bytebuddy.description.method.ParameterDescription;
import net.bytebuddy.description.method.ParameterList;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.dynamic.ClassFileLocator;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.dynamic.loading.ClassInjector;
import net.bytebuddy.implementation.Implementation;
import net.bytebuddy.jar.asm.ClassVisitor;
import net.bytebuddy.jar.asm.MethodVisitor;
import net.bytebuddy.matcher.ElementMatcher;
import net.bytebuddy.pool.TypePool;
import net.bytebuddy.utility.OpenedClassReader;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;

import static net.bytebuddy.matcher.ElementMatchers.nameStartsWith;
import static net.bytebuddy.matcher.ElementMatchers.none;

/**
 * Utility methods for working with ByteBuddy in integration tests.
 * <p>
 * Provides helpers for opening Java modules, making members accessible for reflection,
 * moving classes to the bootstrap class loader and applying additional ASM visitors
 * to workaround JDK/ByteBuddy related issues.
 * </p>
 */
public class ByteBuddyUtils {
    /**
     * ASM visitor wrapper that fixes a bug in the JDK which forgets reconstruction of parameter names in some builds.
     * <p>
     * The wrapper reuses the method list that Byte Buddy has already resolved for the transformed type
     * instead of reflecting on the loaded class again. Parameter metadata is written only when all
     * parameters of a method have explicit names.
     * </p>
     * <p>
     * For more details, see:
     * <a href="https://github.com/raphw/byte-buddy/issues/1562">ByteBuddy issue #1562</a>
     * </p>
     */
    @Getter
    public static final Function<TypeDescription, AsmVisitorWrapper> parameterWritingVisitorWrapper;

    static {
        AsmVisitorWrapper wrapper = new ParameterWritingVisitor();
        parameterWritingVisitorWrapper = name -> wrapper;
    }

    /**
     * Creates a type matcher that applies the predicate to the class file bytes of the type.
     * <p>
     * The bytes are read from the class loader without loading the class. When the resource is
     * unavailable or cannot be inspected, the type matches to preserve the previous transformation
     * behaviour. The decision is cached per type name because the matcher is evaluated repeatedly
     * during retroactive retransformation.
     * </p>
     *
     * @param classLoader class loader used to locate class files
     * @param predicate   predicate over class file bytes
     * @return type matcher that passes types accepted by the predicate
     */
    public static ElementMatcher.Junction<TypeDescription> typeMatchesBytecode(ClassLoader classLoader,
                                                                               Predicate<byte[]> predicate) {
        Map<String, Boolean> decisions = new ConcurrentHashMap<>();
        return new ElementMatcher.Junction.AbstractBase<>() {
            @Override
            public boolean matches(TypeDescription target) {
                return decisions.computeIfAbsent(target.getName(), name -> {
                    byte[] bytes = readClassBytes(classLoader, name);
                    if (bytes == null) {
                        return true;
                    }
                    try {
                        return predicate.test(bytes);
                    } catch (RuntimeException e) {
                        return true;
                    }
                });
            }
        };
    }

    /**
     * Matches types whose name starts with one of the prefixes and whose class file bytes satisfy
     * the predicate.
     *
     * @param classLoader class loader used to locate class files
     * @param prefixes    class or package name prefixes
     * @param predicate   predicate over class file bytes
     * @return type matcher for the prefixes
     */
    public static ElementMatcher.Junction<TypeDescription> prefixesMatchBytecode(ClassLoader classLoader,
                                                                                 String[] prefixes,
                                                                                 Predicate<byte[]> predicate) {
        ElementMatcher.Junction<TypeDescription> bytecodeMatcher = typeMatchesBytecode(classLoader, predicate);
        ElementMatcher.Junction<TypeDescription> matcher = none();
        for (String prefix : prefixes) {
            ElementMatcher.Junction<TypeDescription> prefixMatcher = nameStartsWith(prefix);
            matcher = matcher.or(prefixMatcher.and(bytecodeMatcher));
        }
        return matcher;
    }

    private static byte[] readClassBytes(ClassLoader classLoader, String className) {
        String resource = className.replace('.', '/') + ".class";
        ClassLoader contextLoader = Thread.currentThread().getContextClassLoader();
        ClassLoader systemLoader = ClassLoader.getSystemClassLoader();
        byte[] bytes = readResource(classLoader, resource);
        if (bytes == null && contextLoader != classLoader) {
            bytes = readResource(contextLoader, resource);
        }
        if (bytes == null && systemLoader != classLoader && systemLoader != contextLoader) {
            bytes = readResource(systemLoader, resource);
        }
        return bytes;
    }

    private static byte[] readResource(ClassLoader classLoader, String resource) {
        if (classLoader == null) {
            return null;
        }
        try (InputStream stream = classLoader.getResourceAsStream(resource)) {
            return stream == null ? null : stream.readAllBytes();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static final class ParameterWritingVisitor extends AsmVisitorWrapper.AbstractBase {

        @Override
        @SuppressWarnings("NullableProblems")
        public ClassVisitor wrap(TypeDescription instrumentedType,
                                 ClassVisitor classVisitor,
                                 Implementation.Context implementationContext,
                                 TypePool typePool,
                                 FieldList<FieldDescription.InDefinedShape> fields,
                                 MethodList<?> methods,
                                 int writerFlags,
                                 int readerFlags) {
            if (!implementationContext.getClassFileVersion().isAtLeast(ClassFileVersion.JAVA_V8)) {
                return classVisitor;
            }
            Map<String, ParameterData> parameters = new HashMap<>();
            for (MethodDescription method : methods) {
                ParameterData parameterData = parameterData(method);
                if (parameterData != null) {
                    parameters.put(method.getInternalName() + method.getDescriptor(), parameterData);
                }
            }
            if (parameters.isEmpty()) {
                return classVisitor;
            }
            return new ParameterAddingClassVisitor(classVisitor, parameters);
        }

        private static ParameterData parameterData(MethodDescription method) {
            if (method instanceof MethodDescription.ForLoadedMethod loadedMethod) {
                Parameter[] declaredParameters = loadedMethod.getLoadedMethod().getParameters();
                if (declaredParameters.length == 0) {
                    return null;
                }
                for (Parameter parameter : declaredParameters) {
                    if (!parameter.isNamePresent()) {
                        return null;
                    }
                }
                String[] names = new String[declaredParameters.length];
                int[] modifiers = new int[declaredParameters.length];
                for (int i = 0; i < declaredParameters.length; i++) {
                    names[i] = declaredParameters[i].getName();
                    modifiers[i] = declaredParameters[i].getModifiers();
                }
                return new ParameterData(names, modifiers);
            }
            ParameterList<?> methodParameters = method.getParameters();
            if (methodParameters.isEmpty() || !methodParameters.hasExplicitMetaData()) {
                return null;
            }
            String[] names = new String[methodParameters.size()];
            int[] modifiers = new int[methodParameters.size()];
            for (int i = 0; i < methodParameters.size(); i++) {
                ParameterDescription parameter = methodParameters.get(i);
                names[i] = parameter.getName();
                modifiers[i] = parameter.getModifiers();
            }
            return new ParameterData(names, modifiers);
        }
    }

    private record ParameterData(String[] names, int[] modifiers) {
    }

    private static final class ParameterAddingClassVisitor extends ClassVisitor {
        private final Map<String, ParameterData> parameters;

        private ParameterAddingClassVisitor(ClassVisitor classVisitor, Map<String, ParameterData> parameters) {
            super(OpenedClassReader.ASM_API, classVisitor);
            this.parameters = parameters;
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                                         String[] exceptions) {
            MethodVisitor methodVisitor = super.visitMethod(access, name, descriptor, signature, exceptions);
            ParameterData parameterData = parameters.get(name + descriptor);
            if (parameterData == null) {
                return methodVisitor;
            }
            for (int i = 0; i < parameterData.names().length; i++) {
                methodVisitor.visitParameter(parameterData.names()[i], parameterData.modifiers()[i]);
            }
            return new MethodParameterStrippingMethodVisitor(methodVisitor);
        }
    }

    private static final class MethodParameterStrippingMethodVisitor extends MethodVisitor {
        private MethodParameterStrippingMethodVisitor(MethodVisitor methodVisitor) {
            super(OpenedClassReader.ASM_API, methodVisitor);
        }

        @Override
        public void visitParameter(String name, int access) {
            // suppress to avoid writing the parameter twice
        }
    }

    /**
     * Opens the module of the given class to the module of {@link ByteBuddyUtils},
     * if it is not already open.
     *
     * @param cls class whose module should be opened to this library
     */
    public static void openModuleOfClass(Class<?> cls) {
        if (!cls.getModule().isOpen(cls.getPackageName(), ByteBuddyUtils.class.getModule())) {
            ByteBuddyAgent.install().redefineModule(cls.getModule(), Set.of(), Map.of(),
                    Map.of(cls.getPackageName(), Set.of(ByteBuddyUtils.class.getModule())), Set.of(), Map.of());
        }
    }

    /**
     * Makes the supplied {@link Method} accessible and opens its declaring module if needed.
     *
     * @param method method to make accessible
     * @return the same method instance for fluent usage
     */
    public static Method makeAccessible(Method method) {
        openModuleOfClass(method.getDeclaringClass());
        method.setAccessible(true);
        return method;
    }

    /**
     * Makes the supplied {@link Constructor} accessible and opens its declaring module if needed.
     *
     * @param constructor constructor to make accessible
     * @param <T>         type being constructed
     */
    public static <T> void makeAccessible(Constructor<T> constructor) {
        openModuleOfClass(constructor.getDeclaringClass());
        constructor.setAccessible(true);
    }

    /**
     * Makes the supplied {@link Field} accessible and opens its declaring module if needed.
     *
     * @param field field to make accessible
     */
    public static void makeAccessible(Field field) {
        openModuleOfClass(field.getDeclaringClass());
        field.setAccessible(true);
    }

    /**
     * Redefines the given classes and injects them into the bootstrap class loader.
     * <p>
     * Each class name is resolved using the system class loader and then transferred
     * to the bootstrap class loader via {@link ClassInjector.UsingUnsafe}.
     * </p>
     *
     * @param classNames fully qualified names of the classes to move
     */
    public static void moveClassToBootClassLoader(String... classNames) {
        // Use the class loader that loaded this utility instead of the system one.
        // Under Surefire with forkCount > 1, suites are enumerated inside the Maven
        // process, where the framework is loaded by a Maven ClassRealm and is not
        // visible to the system class loader. In a forked test JVM this is the
        // system class loader, so the behaviour is unchanged.
        ClassLoader classLoader = ByteBuddyUtils.class.getClassLoader();
        if (classLoader == null) {
            classLoader = ClassLoader.getSystemClassLoader();
        }
        TypePool typePool = TypePool.Default.of(ClassFileLocator.ForClassLoader.of(classLoader));
        ClassFileLocator classFileLocator = ClassFileLocator.ForClassLoader.of(classLoader);

        Map<TypeDescription, byte[]> allTypes = new HashMap<>();
        for (String className : classNames) {
            if (isLoadedByBootClassLoader(className)) {
                continue;
            }
            @Cleanup DynamicType.Unloaded<?> unloaded = new ByteBuddy()
                    .redefine(typePool.describe(className).resolve(), classFileLocator)
                    .make();
            allTypes.putAll(unloaded.getAllTypes());
        }

        if (!allTypes.isEmpty()) {
            ClassInjector.UsingUnsafe.ofBootLoader().inject(allTypes);
        }
    }

    /**
     * Checks whether the given class is already visible from the bootstrap class loader.
     * <p>
     * Makes {@link #moveClassToBootClassLoader(String...)} idempotent: the bootstrap copy
     * must not be defined twice when several test modules share one JVM (for example,
     * when Surefire enumerates suites inside the Maven process).
     * </p>
     *
     * @param className fully qualified name of the class to check
     * @return {@code true} if the bootstrap class loader can already resolve the class
     */
    private static boolean isLoadedByBootClassLoader(String className) {
        try {
            Class.forName(className, false, null);
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }
}