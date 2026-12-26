package io.github.dimkich.integration.testing.instrumentation;

import io.github.dimkich.integration.testing.execution.junit.JunitExtension;
import org.junit.jupiter.api.Test;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.support.descriptor.ClassSource;
import org.junit.platform.launcher.Launcher;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;

/**
 * Verifies that a failure in an instrumentation plugin's {@code cleanup()} is reported instead
 * of being silently swallowed.
 */
class InstrumentationCleanupTest {

    @Test
    void cleanupFailureFailsTestClass() {
        CleanupFailingPlugin.reset();
        CleanupRecordingPlugin.reset();

        Launcher launcher = LauncherFactory.create();
        List<TestExecutionResult> classResults = new ArrayList<>();
        List<String> tests = new ArrayList<>();
        launcher.registerTestExecutionListeners(new TestExecutionListener() {
            @Override
            @SuppressWarnings("NullableProblems")
            public void executionFinished(TestIdentifier identifier, TestExecutionResult result) {
                if (identifier.getSource().filter(ClassSource.class::isInstance).isPresent()) {
                    classResults.add(result);
                } else if (identifier.isTest()) {
                    tests.add(identifier.getDisplayName() + "=" + result.getStatus());
                }
            }
        });
        launcher.execute(LauncherDiscoveryRequestBuilder.request()
                .selectors(selectClass(CleanupTargetIT.class))
                .build());

        assertThat(tests).containsExactly("passes()=SUCCESSFUL");
        assertThat(classResults).hasSize(1);
        TestExecutionResult classResult = classResults.get(0);
        assertThat(classResult.getStatus()).isEqualTo(TestExecutionResult.Status.FAILED);
        Throwable failure = classResult.getThrowable().orElseThrow();
        assertThat(failureMessages(failure))
                .anySatisfy(message -> assertThat(message).contains(CleanupFailingPlugin.class.getName()))
                .anySatisfy(message -> assertThat(message).isEqualTo("cleanup boom"));
        assertThat(CleanupFailingPlugin.isCleaned()).isTrue();
        assertThat(CleanupRecordingPlugin.isCleaned()).isTrue();
        assertThat(InstrumentationManager.getActivePlugins()).isEmpty();
        assertThat(JunitExtension.getCurrentTestClass()).isNull();
    }

    private static List<String> failureMessages(Throwable failure) {
        List<String> messages = new ArrayList<>();
        for (Throwable current = failure; current != null; current = current.getCause()) {
            messages.add(current.getMessage());
            for (Throwable suppressed : current.getSuppressed()) {
                messages.add(suppressed.getMessage());
            }
        }
        return messages;
    }
}
