package io.github.dimkich.integration.testing.assertion;

import com.intellij.rt.execution.junit.FileComparisonData;
import lombok.Getter;
import org.opentest4j.AssertionFailedError;

import java.io.File;

@Getter
public class FileComparisonFailure extends AssertionFailedError implements FileComparisonData {
    private final String filePath;
    private final String actualFilePath;
    private final String actualStringPresentation;
    private final String expectedStringPresentation;

    public FileComparisonFailure(String message, String expected, String actual, String expectedFilePath,
                                 String actualFilePath) {
        // expected and actual are kept as string presentation only: IDEA 2024.1 treats an
        // AssertionFailedError with defined expected/actual as a text comparison failure and
        // shows a text diff instead of the file comparison, so they must stay undefined
        super(message);
        if (expected == null) throw new NullPointerException("'expected' must not be null");
        if (actual == null) throw new NullPointerException("'actual' must not be null");
        expectedStringPresentation = expected;
        this.actualStringPresentation = actual;
        filePath = expectedFilePath;
        if (expectedFilePath != null && !new File(expectedFilePath).isFile()) {
            throw new NullPointerException("'expectedFilePath' should point to the existing file or be null; got: "
                                           + expectedFilePath);
        }
        this.actualFilePath = actualFilePath;
    }
}
