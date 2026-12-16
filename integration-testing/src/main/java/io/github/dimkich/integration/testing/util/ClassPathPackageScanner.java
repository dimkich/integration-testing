package io.github.dimkich.integration.testing.util;

import lombok.SneakyThrows;
import lombok.experimental.UtilityClass;

import java.io.File;
import java.io.IOException;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

/**
 * Fast scanner of class names in a classpath package.
 * <p>
 * Unlike Spring's {@code ClassPathScanningCandidateComponentProvider}, this scanner only walks
 * classpath directories and jar entries and does not create resource/metadata wrappers for every
 * class. It is used for package subtype registration where the package contents are known from the
 * classpath itself.
 */
@UtilityClass
public class ClassPathPackageScanner {

    /**
     * Returns class names found under the given package on the classpath.
     * <p>
     * Inner class names containing {@code $} are skipped. Non-file and non-jar classpath resources
     * are not supported: {@link UnsupportedOperationException} is thrown so the caller can fall
     * back to Spring's scanner.
     *
     * @param packageName package to scan
     * @param classLoader class loader used to locate package roots
     * @return sorted class names grouped by classpath root
     */
    @SneakyThrows
    public static List<String> scan(String packageName, ClassLoader classLoader) {
        String packagePath = packageName.replace('.', '/');
        Enumeration<URL> roots = classLoader.getResources(packagePath);
        Set<String> classNames = new LinkedHashSet<>();
        while (roots.hasMoreElements()) {
            URL root = roots.nextElement();
            if ("file".equals(root.getProtocol())) {
                scanDirectory(root, packageName, classNames);
            } else if ("jar".equals(root.getProtocol())) {
                scanJar(root, packagePath, classNames);
            } else {
                throw new UnsupportedOperationException("Unsupported classpath resource protocol: " + root);
            }
        }
        return new ArrayList<>(classNames);
    }

    private static void scanDirectory(URL rootUrl, String packageName, Set<String> classNames)
            throws IOException {
        Path root = directoryPath(rootUrl);
        if (!Files.isDirectory(root)) {
            return;
        }
        List<String> found = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(root)) {
            for (Iterator<Path> iterator = paths.iterator(); iterator.hasNext(); ) {
                Path path = iterator.next();
                if (!Files.isRegularFile(path)) {
                    continue;
                }
                String fileName = path.getFileName().toString();
                if (!fileName.endsWith(".class")) {
                    continue;
                }
                String relative = root.relativize(path).toString().replace(File.separatorChar, '.');
                String className = packageName + "." + relative.substring(0, relative.length() - 6);
                if (!className.contains("$")) {
                    found.add(className);
                }
            }
        }
        Collections.sort(found);
        classNames.addAll(found);
    }

    private static Path directoryPath(URL rootUrl) {
        try {
            return Path.of(rootUrl.toURI());
        } catch (URISyntaxException e) {
            return Path.of(URLDecoder.decode(rootUrl.getPath(), StandardCharsets.UTF_8));
        }
    }

    private static void scanJar(URL rootUrl, String packagePath, Set<String> classNames)
            throws IOException {
        if (!(rootUrl.openConnection() instanceof JarURLConnection connection)) {
            throw new UnsupportedOperationException("Unsupported jar classpath resource: " + rootUrl);
        }
        connection.setUseCaches(false);
        String prefix = packagePath + "/";
        List<String> found = new ArrayList<>();
        try (JarFile jarFile = connection.getJarFile()) {
            Enumeration<JarEntry> entries = jarFile.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || !name.startsWith(prefix) || !name.endsWith(".class")) {
                    continue;
                }
                String className = name.substring(0, name.length() - 6).replace('/', '.');
                if (!className.contains("$")) {
                    found.add(className);
                }
            }
        }
        Collections.sort(found);
        classNames.addAll(found);
    }
}
