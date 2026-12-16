package io.github.dimkich.integration.testing.format;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import io.github.dimkich.integration.testing.Test;
import io.github.dimkich.integration.testing.TestContainer;
import io.github.dimkich.integration.testing.util.TestUtils;
import lombok.Cleanup;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

@RequiredArgsConstructor
public abstract class TestMapper {
    private final ObjectMapper objectMapper;
    private String path;
    private File testResourceFile;
    private String filePath;
    private String canonicalPath;
    private ObjectWriter testWriter;

    public void setPath(String path) {
        this.path = path;
        testResourceFile = null;
        filePath = null;
        canonicalPath = null;
    }

    public String getFilePath() {
        if (filePath == null) {
            filePath = testResourceFile().getPath();
        }
        return filePath;
    }

    public Test readAllTests() throws IOException {
        File file = testResourceFile();
        if (file.exists()) {
            return objectMapper.readValue(file, TestContainer.class);
        }
        return objectMapper.readValue(new ClassPathResource(path).getInputStream(), TestContainer.class);
    }

    public void writeRootTest(Test test) throws IOException {
        @Cleanup FileWriter fileWriter = new FileWriter(testResourceFile(), StandardCharsets.UTF_8);
        fileWriter.write(getRootTestAsString(test));
    }

    public String getRootTestAsString(Test test) throws IOException {
        return getTestWriter().writeValueAsString(test);
    }

    public String getSingleTestAsString(Test test) throws IOException {
        return getTestWriter().writeValueAsString(test);
    }

    public String getCurrentPathAndLocation(Test test) throws IOException {
        if (canonicalPath == null) {
            canonicalPath = testResourceFile().getCanonicalPath().replace("\\", "/");
        }
        return canonicalPath + ":" + test.getLineNumber() + ":" + test.getColumnNumber();
    }

    private File testResourceFile() {
        if (testResourceFile == null) {
            testResourceFile = TestUtils.getTestResourceFile(path);
        }
        return testResourceFile;
    }

    private ObjectWriter getTestWriter() {
        if (testWriter == null) {
            testWriter = objectMapper.writerFor(Test.class);
        }
        return testWriter;
    }

    public ObjectMapper unwrap() {
        return objectMapper;
    }
}
