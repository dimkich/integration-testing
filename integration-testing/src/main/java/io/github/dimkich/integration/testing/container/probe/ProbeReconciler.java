package io.github.dimkich.integration.testing.container.probe;

import io.github.dimkich.integration.testing.config.ConnectionNames;
import io.github.dimkich.integration.testing.container.NamedContainerProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.ConfigurableEnvironment;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Compares the container specification resolved by the probe with the fully resolved application
 * environment.
 * <p>
 * Remote config sources are not available during the probe and may change a connection
 * declaration. The report points to the local configuration requirement instead of silently using
 * a container with a different specification.
 */
@RequiredArgsConstructor
final class ProbeReconciler {

    private final ProbeResult result;

    private final ConfigurableEnvironment environment;

    private final List<String> problems = new ArrayList<>();

    /**
     * Reconciles every probed connection.
     *
     * @return reconciliation report
     */
    Report reconcile() {
        for (NamedContainerProvider<?> provider : result.getProviders()) {
            Set<String> expected = expectedConnections(provider);
            Set<String> actual = ConnectionNames.from(environment, provider.getPrefix());
            for (String name : actual) {
                if (!expected.contains(name)) {
                    problems.add(provider.getLabel() + " connection '" + name
                            + "' is not visible in the local configuration used by the probe");
                }
            }
            for (String name : expected) {
                if (!actual.contains(name)) {
                    problems.add(provider.getLabel() + " connection '" + name
                            + "' disappeared from the application configuration");
                    continue;
                }
                reconcileConnection(provider, name);
            }
        }
        return new Report(List.copyOf(problems), result.getSkippedLocations());
    }

    private Set<String> expectedConnections(NamedContainerProvider<?> provider) {
        Set<String> expected = new LinkedHashSet<>();
        for (ProbeResult.ConnectionSpec spec : result.getConnections()) {
            if (spec.providerLabel().equals(provider.getLabel())) {
                expected.add(spec.connectionName());
            }
        }
        return expected;
    }

    private void reconcileConnection(NamedContainerProvider<?> provider, String name) {
        ConnectionSpecification current = ConnectionSpecification.resolve(environment, provider, name);
        ProbeResult.ConnectionSpec spec = result.findSpec(provider.getLabel(), name);
        if (spec == null) {
            problems.add(provider.getLabel() + " connection '" + name + "' has no probe result");
            return;
        }
        if (spec.matches(current)) {
            return;
        }
        StringBuilder sources = new StringBuilder();
        environment.getPropertySources().forEach(source ->
                sources.append(source.getName()).append(' '));
        problems.add(provider.getLabel() + " connection '" + name
                + "' container specification changed after the probe: probe=["
                + spec.specification().canonical() + "] main=[" + current.canonical()
                + "] sources=[" + sources + "]");
    }

    /**
     * Problems found by the reconciliation and the remote locations unavailable during the probe.
     *
     * @param problems         reconciliation problems
     * @param skippedLocations remote locations skipped by the probe
     */
    record Report(List<String> problems, List<String> skippedLocations) {

        boolean isEmpty() {
            return problems.isEmpty();
        }

        /**
         * Builds the failure message.
         *
         * @return detailed message
         */
        String message() {
            StringBuilder message = new StringBuilder(
                    "Container declarations changed between the pre-Spring probe and the fully "
                            + "resolved configuration:");
            for (String problem : problems) {
                message.append(System.lineSeparator()).append(" - ").append(problem);
            }
            if (!skippedLocations.isEmpty()) {
                message.append(System.lineSeparator())
                        .append("Remote config data locations were not available during the probe: ")
                        .append(skippedLocations);
            }
            message.append(System.lineSeparator())
                    .append("Declare containers only in the local configuration: application*.yml, "
                            + "profile-specific files, local spring.config.import, test properties or "
                            + "system properties.");
            return message.toString();
        }
    }
}
