package io.github.dimkich.integration.testing.util;

import io.github.dimkich.integration.testing.TestSetupModule;
import io.github.dimkich.integration.testing.collections.probe.CollectionsProbe;
import io.github.dimkich.integration.testing.collections.probe.HashMapSubclass;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.RegexPatternTypeFilter;

import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies that fast package scanning used by {@link TestSetupModule#addSubTypes(String)}
 * registers the same subtypes as Spring's class path scanner for directory and jar packages.
 */
class ClassPathPackageScannerTest {

    @Test
    void scansDirectoryPackageLikeSpringScanner() {
        String packageName = "io.github.dimkich.integration.testing.collections.probe";

        TestSetupModule module = new TestSetupModule().addSubTypes(packageName);

        assertThat(module.getSubTypes().stream().map(Class::getName))
                .containsExactlyInAnyOrderElementsOf(springCandidates(packageName))
                .contains(CollectionsProbe.class.getName(), HashMapSubclass.class.getName());
    }

    @Test
    void scansJarPackageLikeSpringScanner() {
        String packageName = "org.springframework.core.annotation";

        TestSetupModule module = new TestSetupModule().addSubTypes(packageName);

        assertThat(module.getSubTypes().stream().map(Class::getName))
                .containsExactlyInAnyOrderElementsOf(springCandidates(packageName));
    }

    @Test
    void appliesExclusions() {
        TestSetupModule module = new TestSetupModule().addSubTypes(
                "io.github.dimkich.integration.testing.collections.probe", Set.of(CollectionsProbe.class));

        assertThat(module.getSubTypes()).containsExactly(HashMapSubclass.class);
    }

    private static Set<String> springCandidates(String packageName) {
        ClassPathScanningCandidateComponentProvider provider = new ClassPathScanningCandidateComponentProvider(false);
        provider.addIncludeFilter(new RegexPatternTypeFilter(Pattern.compile("[^$]*")));
        Set<BeanDefinition> beans = provider.findCandidateComponents(packageName);
        return beans.stream().map(BeanDefinition::getBeanClassName)
                .collect(Collectors.toCollection(TreeSet::new));
    }
}
