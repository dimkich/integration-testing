package io.github.dimkich.integration.testing.assertion;

import io.github.dimkich.integration.testing.TestCase;
import io.github.dimkich.integration.testing.TestContainer;
import io.github.dimkich.integration.testing.execution.TestExecutor;
import io.github.dimkich.integration.testing.format.CompositeTestMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.opentest4j.AssertionFailedError;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AssertionTest {
    @TempDir
    private Path dir;

    private final CompositeTestMapper mapper = mock(CompositeTestMapper.class);
    private final TestExecutor executor = mock(TestExecutor.class);

    @Test
    void fileAssertionIgnoresMatchingResult() throws Exception {
        Path out = dir.resolve("out");
        Files.createDirectories(out);
        when(executor.getTestsDir()).thenReturn(out);
        when(mapper.getSingleTestAsString(any())).thenReturn("<test/>");
        FileAssertion assertion = fileAssertion();

        TestCase expected = new TestCase();
        assertion.setExpected(expected);
        assertion.assertTestsEquals(new TestCase());

        assertThat(assertion.useTestTempDir()).isTrue();
        assertThat(out).isEmptyDirectory();
    }

    @Test
    void fileAssertionWritesDiffFilesAndReplacesFailedTestWithLink() throws Exception {
        Path out = dir.resolve("out");
        when(executor.getTestsDir()).thenReturn(out);
        TestCase expected = new TestCase();
        TestCase actual = new TestCase();
        when(mapper.getSingleTestAsString(expected)).thenReturn("<expected/>");
        when(mapper.getSingleTestAsString(actual)).thenReturn("<actual/>");
        when(mapper.getFilePath()).thenReturn("source.xml");
        when(mapper.getRootTestAsString(any())).thenReturn("<root/>");
        FileAssertion assertion = fileAssertion();
        assertion.setExpected(expected);

        assertThatThrownBy(() -> assertion.assertTestsEquals(actual))
                .isInstanceOf(FileComparisonFailure.class)
                .satisfies(t -> {
                    FileComparisonFailure failure = (FileComparisonFailure) t;
                    assertThat(failure.getFilePath()).endsWith("1_expected.xml");
                    assertThat(failure.getActualFilePath()).endsWith("1_actual.xml");
                });

        assertThat(out.resolve("1_expected.xml")).content().isEqualTo("<expected/>");
        assertThat(out.resolve("1_actual.xml")).content().isEqualTo("<actual/>");

        TestContainer root = new TestContainer();
        root.getSubTests().add(expected);
        assertion.afterTests(root);

        String settings = Files.readString(out.resolve("settings.txt"));
        assertThat(settings).startsWith("source.xml\n");
        String name = settings.substring(settings.indexOf('\n') + 1);
        assertThat(root.getSubTests()).hasSize(1).first().isInstanceOf(TestCase.class);
        assertThat(root.getSubTests().get(0).getName()).isEqualTo(name + "1");
        assertThat(out.resolve("template.xml")).content().isEqualTo("<root/>");
    }

    @Test
    void fileAssertionKeepsDirectoryInitializedBetweenMismatches() throws Exception {
        Path out = dir.resolve("out");
        when(executor.getTestsDir()).thenReturn(out);
        TestCase expected = new TestCase();
        when(mapper.getSingleTestAsString(any())).thenReturn("<actual/>", "<other/>");
        when(mapper.getSingleTestAsString(expected)).thenReturn("<expected/>");
        FileAssertion assertion = fileAssertion();
        assertion.setExpected(expected);

        assertThatThrownBy(() -> assertion.assertTestsEquals(new TestCase()))
                .isInstanceOf(FileComparisonFailure.class);
        assertThatThrownBy(() -> assertion.assertTestsEquals(new TestCase()))
                .isInstanceOf(FileComparisonFailure.class);

        assertThat(out.resolve("1_expected.xml")).exists();
        assertThat(out.resolve("2_expected.xml")).content().isEqualTo("<expected/>");
        assertThat(out.resolve("2_actual.xml")).content().isEqualTo("<other/>");
    }

    @Test
    void fileAssertionWithoutMismatchesDoesNotWriteSettings() throws Exception {
        Path out = dir.resolve("out");
        Files.createDirectories(out);
        when(executor.getTestsDir()).thenReturn(out);
        when(mapper.getSingleTestAsString(any())).thenReturn("<test/>");
        FileAssertion assertion = fileAssertion();
        assertion.setExpected(new TestCase());
        assertion.assertTestsEquals(new TestCase());

        assertion.afterTests(new TestContainer());

        assertThat(out).isEmptyDirectory();
    }

    @Test
    void singleFileAssertionIgnoresMatchingTree() throws Exception {
        Path source = dir.resolve("source.xml");
        Files.writeString(source, "<test/>");
        Path out = dir.resolve("out");
        Files.createDirectories(out);
        when(executor.getTestsDir()).thenReturn(out);
        when(mapper.getFilePath()).thenReturn(source.toString());
        when(mapper.getRootTestAsString(any())).thenReturn("<test/>");
        SingleFileAssertion assertion = new SingleFileAssertion(mapper);
        assertion.setTestExecutor(executor);

        assertThat(assertion.useTestTempDir()).isTrue();
        assertion.setExpected(new TestCase());
        assertion.assertTestsEquals(new TestCase());
        assertion.afterTests(new TestContainer());

        assertThat(out).isEmptyDirectory();
    }

    @Test
    void singleFileAssertionWritesActualTreeOnMismatch() throws Exception {
        Path source = dir.resolve("source.xml");
        Files.writeString(source, "<expected/>");
        Path out = dir.resolve("out");
        Files.createDirectories(out);
        when(executor.getTestsDir()).thenReturn(out);
        when(mapper.getFilePath()).thenReturn(source.toString());
        when(mapper.getRootTestAsString(any())).thenReturn("<actual/>");
        SingleFileAssertion assertion = new SingleFileAssertion(mapper);
        assertion.setTestExecutor(executor);

        assertThatThrownBy(() -> assertion.afterTests(new TestContainer()))
                .isInstanceOf(FileComparisonFailure.class)
                .satisfies(t -> {
                    FileComparisonFailure failure = (FileComparisonFailure) t;
                    assertThat(failure.getFilePath()).isEqualTo(source.toString());
                    assertThat(failure.getActualFilePath()).endsWith("actual.xml");
                });

        assertThat(out.resolve("actual.xml")).content().isEqualTo("<actual/>");
    }

    @Test
    void saveActualDataAssertionWritesRootTest() throws Exception {
        SaveActualDataAssertion assertion = new SaveActualDataAssertion(mapper);
        TestContainer root = new TestContainer();

        assertThat(assertion.useTestTempDir()).isFalse();
        assertion.setExpected(new TestCase());
        assertion.assertTestsEquals(new TestCase());
        assertion.afterTests(root);

        verify(mapper).writeRootTest(root);
    }

    @Test
    void comparisonFailureIsJunitAssertionFailure() {
        FileComparisonFailure failure = new FileComparisonFailure("message", "expected", "actual", null, null);

        assertThat(failure).isInstanceOf(AssertionFailedError.class);
        // IDEA 2024.1 shows a text diff for an AssertionFailedError with defined expected/actual
        // instead of the file comparison, so they must stay undefined
        assertThat(failure.isExpectedDefined()).isFalse();
        assertThat(failure.isActualDefined()).isFalse();
    }

    @Test
    void comparisonFailureRejectsNullsAndMissingFile() {
        assertThatThrownBy(() -> {
            throw new FileComparisonFailure("m", null, "a", null, null);
        }).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> {
            throw new FileComparisonFailure("m", "e", null, null, null);
        }).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> {
            throw new FileComparisonFailure("m", "e", "a", "missing.xml", null);
        }).isInstanceOf(NullPointerException.class);
    }

    private FileAssertion fileAssertion() {
        FileAssertion assertion = new FileAssertion(mapper);
        assertion.setExecutor(executor);
        return assertion;
    }
}
