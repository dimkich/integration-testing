package io.github.dimkich.integration.testing;

import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class FileAssertSaverTest extends BasePlatformTestCase {

    public void testSaveReplacesExpectedPartInTargetFile() throws Exception {
        Path baseDir = Files.createTempDirectory("java_tests_");
        Path runDir = Files.createDirectory(baseDir.resolve("run1"));
        Path targetFile = Files.createTempFile("target", ".xml");

        String itemId = " id=\"abc\"";
        String template = """
                <test>
                  <testCase%s0"/>
                </test>
                """.formatted(itemId);
        String expected = """
                <testCase id="abc">
                  <assert>ok</assert>
                </testCase>
                """;
        String original = """
                <test>
                  <testCase id="abc">
                    <assert>old</assert>
                  </testCase>
                </test>
                """;

        Files.writeString(targetFile, original, StandardCharsets.UTF_8);
        //noinspection UnnecessaryCallToStringValueOf
        Files.writeString(runDir.resolve("settings.txt"),
                String.valueOf(targetFile) + "\n<testCase" + itemId + "\n", StandardCharsets.UTF_8);
        Files.writeString(runDir.resolve("template.xml"), template, StandardCharsets.UTF_8);
        Files.writeString(runDir.resolve("0_expected.xml"), expected, StandardCharsets.UTF_8);

        VirtualFile targetVirtualFile = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(targetFile);
        assertNotNull(targetVirtualFile);

        //noinspection UnnecessaryCallToStringValueOf
        new FileAssertSaver(String.valueOf(baseDir) + File.separator).save(getProject());

        String saved = Files.readString(targetFile, StandardCharsets.UTF_8).replace("\r\n", "\n");
        assertEquals("""
                <test>
                  <testCase id="abc">
                    <assert>ok</assert>
                  </testCase>
                </test>
                """, saved);
    }

    public void testSaveReadsExpectedFromOpenDocument() throws Exception {
        Path baseDir = Files.createTempDirectory("java_tests_");
        Path runDir = Files.createDirectory(baseDir.resolve("run1"));
        Path targetFile = Files.createTempFile("target", ".xml");
        Path expectedFile = runDir.resolve("0_expected.xml");

        String itemId = " id=\"abc\"";
        String template = """
                <test>
                  <testCase%s0"/>
                </test>
                """.formatted(itemId);
        String expectedOnDisk = """
                  <testCase id="abc">
                    <assert>disk</assert>
                  </testCase>
                """;
        String expectedInDocument = """
                  <testCase id="abc">
                    <assert>document</assert>
                  </testCase>
                """;
        String original = """
                <test>
                  <testCase id="abc">
                    <assert>old</assert>
                  </testCase>
                </test>
                """;

        Files.writeString(targetFile, original, StandardCharsets.UTF_8);
        //noinspection UnnecessaryCallToStringValueOf
        Files.writeString(runDir.resolve("settings.txt"),
                String.valueOf(targetFile) + "\n<testCase" + itemId + "\n", StandardCharsets.UTF_8);
        Files.writeString(runDir.resolve("template.xml"), template, StandardCharsets.UTF_8);
        Files.writeString(expectedFile, expectedOnDisk, StandardCharsets.UTF_8);

        VirtualFile targetVirtualFile = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(targetFile);
        VirtualFile expectedVirtualFile = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(expectedFile);
        assertNotNull(targetVirtualFile);
        assertNotNull(expectedVirtualFile);

        Document document = FileDocumentManager.getInstance().getDocument(expectedVirtualFile);
        assertNotNull(document);
        WriteCommandAction.runWriteCommandAction(getProject(), () -> document.setText(expectedInDocument));

        //noinspection UnnecessaryCallToStringValueOf
        new FileAssertSaver(String.valueOf(baseDir) + File.separator).save(getProject());

        String saved = Files.readString(targetFile, StandardCharsets.UTF_8);
        assertTrue(saved.contains("<assert>document</assert>"));
        assertFalse(saved.contains("<assert>disk</assert>"));
    }
}
