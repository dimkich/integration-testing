package io.github.dimkich.integration.testing.instrumentation;

import io.github.dimkich.integration.testing.initialization.Failure;
import io.github.dimkich.integration.testing.util.TestTimings;
import lombok.Getter;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.agent.ByteBuddyAgent;
import net.bytebuddy.agent.builder.AgentBuilder;
import net.bytebuddy.agent.builder.ResettableClassFileTransformer;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.implementation.Implementation;
import net.bytebuddy.matcher.ElementMatchers;
import net.bytebuddy.utility.JavaModule;

import java.lang.instrument.Instrumentation;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static net.bytebuddy.matcher.ElementMatchers.nameStartsWith;

/**
 * Manages the lifecycle of Byte Buddy instrumentation and plugins within the application.
 */
public class InstrumentationManager {
    private static final Set<Class<?>> transformedClasses = ConcurrentHashMap.newKeySet();
    private static final Map<ClassLoader, List<Class<? extends InstrumentationPlugin>>> pluginProviders =
            new ConcurrentHashMap<>();
    private static ResettableClassFileTransformer transformer;
    private static AgentBuilder agentBuilder;

    private static Instrumentation instrumentation;
    @Getter
    private static final List<InstrumentationPlugin> activePlugins = new ArrayList<>();

    /**
     * Installs the ByteBuddy agent, discovers applicable plugins, and applies transformations.
     */
    public static void install(Class<?> testClass) throws Exception {
        long attachStart = TestTimings.start();
        instrumentation = ByteBuddyAgent.install();
        TestTimings.stop("instrumentation.attach", attachStart);

        long pluginsStart = TestTimings.start();
        ClassLoader classLoader = Thread.currentThread().getContextClassLoader();
        if (classLoader == null) {
            classLoader = InstrumentationManager.class.getClassLoader();
        }
        List<Class<? extends InstrumentationPlugin>> providers = pluginProviders.computeIfAbsent(classLoader,
                InstrumentationManager::loadPluginProviders);
        for (Class<? extends InstrumentationPlugin> provider : providers) {
            InstrumentationPlugin plugin = newPlugin(provider);
            if (plugin.isApplicable(testClass)) {
                activePlugins.add(plugin);
            }
        }
        TestTimings.stop("instrumentation.plugins", pluginsStart);

        long beforeStart = TestTimings.start();
        for (InstrumentationPlugin plugin : activePlugins) {
            plugin.beforeInstall(testClass, instrumentation);
        }
        TestTimings.stop("instrumentation.before-install", beforeStart);

        long configureStart = TestTimings.start();
        AgentBuilder builder = createAgentBuilder();
        for (InstrumentationPlugin plugin : activePlugins) {
            builder = configurePlugin(plugin, testClass, builder);
        }
        TestTimings.stop("instrumentation.configure", configureStart);

        long installOnStart = TestTimings.start();
        if (builder != agentBuilder) {
            transformer = builder.installOn(instrumentation);
        }
        TestTimings.stop("instrumentation.install-on", installOnStart);

        long afterStart = TestTimings.start();
        for (InstrumentationPlugin plugin : activePlugins) {
            plugin.afterInstall(testClass, instrumentation);
        }
        TestTimings.stop("instrumentation.after-install", afterStart);
    }

    private static AgentBuilder configurePlugin(InstrumentationPlugin plugin, Class<?> testClass,
                                                AgentBuilder builder) {
        return TestTimings.measureValue(
                "instrumentation.configure." + plugin.getClass().getSimpleName(),
                () -> plugin.configureBuilder(testClass, builder));
    }

    private static List<Class<? extends InstrumentationPlugin>> loadPluginProviders(ClassLoader classLoader) {
        List<Class<? extends InstrumentationPlugin>> providers = new ArrayList<>();
        for (ServiceLoader.Provider<InstrumentationPlugin> provider
                : ServiceLoader.load(InstrumentationPlugin.class, classLoader).stream().toList()) {
            providers.add(provider.type());
        }
        return List.copyOf(providers);
    }

    private static InstrumentationPlugin newPlugin(Class<? extends InstrumentationPlugin> provider) {
        try {
            return provider.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot create instrumentation plugin " + provider.getName(), e);
        }
    }

    private static AgentBuilder createAgentBuilder() {
        return agentBuilder = new AgentBuilder.Default()
                .disableClassFormatChanges()
                .with(new ByteBuddy().with(Implementation.Context.Disabled.Factory.INSTANCE))
                .with(AgentBuilder.InitializationStrategy.NoOp.INSTANCE)
                .with(AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)
                .with(AgentBuilder.RedefinitionStrategy.DiscoveryStrategy.Reiterating.INSTANCE)
                .with(AgentBuilder.TypeStrategy.Default.REDEFINE)
                // HYBRID describes already loaded classes via reflection and does not read
                // their class files. POOL_FIRST called TypePool.describe() for every loaded
                // class during the retroactive RETRANSFORMATION scan, which read tens of
                // thousands of class files on the second test class in the same JVM.
                .with(AgentBuilder.DescriptionStrategy.Default.HYBRID)
                .with(new AgentBuilder.Listener.Adapter() {
                    @Override
                    @SuppressWarnings("NullableProblems")
                    public void onTransformation(TypeDescription td, ClassLoader cl, JavaModule m, boolean loaded, DynamicType dt) {
                        if (loaded) {
                            try {
                                transformedClasses.add(Class.forName(td.getName(), false, cl));
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                })
                .ignore(nameStartsWith("net.bytebuddy.")
                        .or(ElementMatchers.nameStartsWith("jdk.proxy")));
    }

    /**
     * Removes the installed transformer, reverts class modifications, and cleans up plugins.
     * <p>
     * Every active plugin is cleaned up even when an earlier cleanup fails, and the transformer is
     * reset regardless of plugin failures, so a broken plugin cannot leave instrumentation installed.
     * A cleanup failure is not swallowed: it is rethrown, because a plugin that did not release its
     * global state would otherwise leak it into the next test class without any diagnostics. The first
     * failure is the primary one and names the failed plugin; later ones are attached as suppressed.
     */
    public static void clear() {
        Throwable failure = null;
        for (InstrumentationPlugin plugin : activePlugins) {
            try {
                plugin.cleanup();
            } catch (Exception e) {
                failure = Failure.combine(failure, new IllegalStateException(
                        "Failed to clean up instrumentation plugin " + plugin.getClass().getName(), e));
            }
        }
        activePlugins.clear();

        if (transformer != null && instrumentation != null) {
            try {
                if (!transformedClasses.isEmpty()) {
                    transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.RETRANSFORMATION,
                            new AgentBuilder.RedefinitionStrategy.DiscoveryStrategy.Explicit(transformedClasses));
                } else {
                    transformer.reset(instrumentation, AgentBuilder.RedefinitionStrategy.DISABLED);
                }
            } catch (RuntimeException e) {
                failure = Failure.combine(failure, e);
            } finally {
                transformer = null;
                transformedClasses.clear();
                agentBuilder = null;
                instrumentation = null;
            }
        }
        Failure.rethrow(failure);
    }
}
