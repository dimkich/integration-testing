package io.github.dimkich.integration.testing.collections;

import io.github.dimkich.integration.testing.instrumentation.InstrumentationPlugin;
import io.github.dimkich.integration.testing.util.ByteBuddyUtils;
import net.bytebuddy.agent.builder.AgentBuilder;
import net.bytebuddy.asm.AsmVisitorWrapper;
import net.bytebuddy.asm.MemberSubstitution;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.jar.asm.ClassReader;
import net.bytebuddy.jar.asm.ClassVisitor;
import net.bytebuddy.jar.asm.MethodVisitor;
import net.bytebuddy.jar.asm.Opcodes;
import net.bytebuddy.matcher.ElementMatcher;
import net.bytebuddy.utility.OpenedClassReader;
import org.springframework.core.annotation.AnnotatedElementUtils;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static net.bytebuddy.matcher.ElementMatchers.any;
import static net.bytebuddy.matcher.ElementMatchers.is;
import static net.bytebuddy.matcher.ElementMatchers.nameStartsWith;

/**
 * Instrumentation plugin that activates ordered collection replacements for a test class
 * annotated with {@link DeterministicCollections}.
 *
 * <p>For every class whose fully qualified name starts with one of the prefixes declared in
 * {@link DeterministicCollections#value()}, the plugin:</p>
 * <ul>
 *     <li>substitutes order-sensitive JDK collection factories with
 *         {@link OrderedCollections} methods;</li>
 *     <li>optionally rewrites {@code new HashMap(...)} and {@code new HashSet(...)} to
 *         {@code new LinkedHashMap(...)} and {@code new LinkedHashSet(...)} using
 *         {@link HashCollectionRewriter}.</li>
 * </ul>
 */
public class DeterministicCollectionsPlugin implements InstrumentationPlugin {

    private static final Set<String> COLLECTOR_METHODS = Set.of(
            "toSet", "toUnmodifiableSet", "toMap", "toUnmodifiableMap", "groupingBy");
    private static final Set<String> MAP_METHODS = Set.of("of", "ofEntries", "copyOf");
    private static final Set<String> SET_METHODS = Set.of("of", "copyOf");

    @Override
    public boolean isApplicable(Class<?> testClass) {
        return AnnotatedElementUtils.findMergedAnnotation(testClass, DeterministicCollections.class) != null;
    }

    @Override
    public AgentBuilder configureBuilder(Class<?> testClass, AgentBuilder builder) {
        DeterministicCollections annotation = AnnotatedElementUtils
                .findMergedAnnotation(testClass, DeterministicCollections.class);
        if (annotation == null) {
            return builder;
        }
        if (annotation.value().length == 0) {
            throw new IllegalStateException(
                    "@DeterministicCollections requires at least one class/package prefix in value()");
        }

        Set<DeterministicCollections.Feature> disabled =
                EnumSet.noneOf(DeterministicCollections.Feature.class);
        disabled.addAll(Arrays.asList(annotation.disabled()));

        AsmVisitorWrapper substitution = createSubstitution(disabled).on(any());
        HashCollectionRewriter hashCollectionRewriter = new HashCollectionRewriter();

        ElementMatcher.Junction<TypeDescription> typeMatcher = ByteBuddyUtils.prefixesMatchBytecode(
                testClass.getClassLoader(), annotation.value(), DeterministicCollectionsPlugin::referencesTargets);

        return builder
                .ignore(nameStartsWith(OrderedCollections.class.getName())
                        .or(nameStartsWith(DeterministicCollectionsPlugin.class.getName()))
                        .or(nameStartsWith(HashCollectionRewriter.class.getName())))
                .type(typeMatcher)
                .transform((builderToTransform, typeDescription, classLoader, module, domain) -> {
                    DynamicType.Builder<?> result = builderToTransform.visit(substitution)
                            .visit(ByteBuddyUtils.getParameterWritingVisitorWrapper().apply(typeDescription));
                    if (!disabled.contains(DeterministicCollections.Feature.HASH_COLLECTIONS)) {
                        result = result.visit(hashCollectionRewriter);
                    }
                    return result;
                });
    }

    private static MemberSubstitution createSubstitution(Set<DeterministicCollections.Feature> disabled) {
        MemberSubstitution substitution = MemberSubstitution.relaxed();
        if (!disabled.contains(DeterministicCollections.Feature.MAP_OF)) {
            substitution = substitute(substitution, Map.class, "of", "mapOf");
            substitution = substitute(substitution, Map.class, "ofEntries", "mapOfEntries");
        }
        if (!disabled.contains(DeterministicCollections.Feature.COPY_OF)) {
            substitution = substitute(substitution, Map.class, "copyOf", "mapCopyOf");
            substitution = substitute(substitution, Set.class, "copyOf", "setCopyOf");
        }
        if (!disabled.contains(DeterministicCollections.Feature.SET_OF)) {
            substitution = substitute(substitution, Set.class, "of", "setOf");
        }
        if (!disabled.contains(DeterministicCollections.Feature.COLLECTORS)) {
            substitution = substituteCollectors(substitution);
        }
        return substitution;
    }

    private static MemberSubstitution substitute(MemberSubstitution substitution, Class<?> type,
                                                 String sourceName, String replacementName) {
        MemberSubstitution result = substitution;
        for (Method source : declaredStaticMethods(type, sourceName)) {
            Method replacement = findReplacement(replacementName, source.getParameterTypes());
            if (replacement == null) {
                throw new IllegalStateException("No replacement " + replacementName + " for " + source);
            }
            result = result.method(is(source)).replaceWith(replacement);
        }
        return result;
    }

    private static MemberSubstitution substituteCollectors(MemberSubstitution substitution) {
        MemberSubstitution result = substitution;
        for (Method source : Collectors.class.getDeclaredMethods()) {
            if (!Modifier.isStatic(source.getModifiers()) || !COLLECTOR_METHODS.contains(source.getName())) {
                continue;
            }
            if ("toMap".equals(source.getName()) && source.getParameterCount() == 4) {
                continue;
            }
            Method replacement = findReplacement(source.getName(), source.getParameterTypes());
            if (replacement != null) {
                result = result.method(is(source)).replaceWith(replacement);
            }
        }
        return result;
    }

    private static boolean referencesTargets(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        CollectionTargetVisitor visitor = new CollectionTargetVisitor();
        reader.accept(visitor, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return visitor.found;
    }

    private static final class CollectionTargetVisitor extends ClassVisitor {
        private static final String MAP = "java/util/Map";
        private static final String SET = "java/util/Set";
        private static final String COLLECTORS = "java/util/Collectors";
        private static final String HASH_MAP = "java/util/HashMap";
        private static final String HASH_SET = "java/util/HashSet";

        private boolean found;

        private CollectionTargetVisitor() {
            super(OpenedClassReader.ASM_API);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                                         String[] exceptions) {
            return new MethodVisitor(OpenedClassReader.ASM_API) {
                @Override
                public void visitTypeInsn(int opcode, String type) {
                    if (opcode == Opcodes.NEW && (HASH_MAP.equals(type) || HASH_SET.equals(type))) {
                        found = true;
                    }
                }

                @Override
                public void visitMethodInsn(int opcode, String owner, String name, String descriptor,
                                            boolean isInterface) {
                    if (isTarget(owner, name)) {
                        found = true;
                    }
                }
            };
        }

        private static boolean isTarget(String owner, String name) {
            if (MAP.equals(owner)) {
                return MAP_METHODS.contains(name);
            }
            if (SET.equals(owner)) {
                return SET_METHODS.contains(name);
            }
            return COLLECTORS.equals(owner) && COLLECTOR_METHODS.contains(name);
        }
    }

    private static List<Method> declaredStaticMethods(Class<?> type, String name) {
        return Arrays.stream(type.getDeclaredMethods())
                .filter(method -> Modifier.isStatic(method.getModifiers()))
                .filter(method -> method.getName().equals(name))
                .collect(Collectors.toList());
    }

    private static Method findReplacement(String name, Class<?>[] parameterTypes) {
        try {
            return OrderedCollections.class.getMethod(name, parameterTypes);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }
}
