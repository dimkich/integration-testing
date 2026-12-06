package io.github.dimkich.integration.testing.s3.storage;

import io.minio.MinioClient;
import io.minio.messages.Bucket;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Bucket set discovered at runtime: every bucket visible to the credentials is managed. The set
 * is listed on every snapshot, so objects created by a test in a new bucket are included in the
 * diff. Seeds create their target buckets themselves.
 */
@Slf4j
@RequiredArgsConstructor
public class DiscoveredBuckets implements S3BucketSet {

    private final String name;
    private final MinioClient client;
    private final S3BucketCreator creator;

    private boolean warningLogged;

    @Override
    public Collection<String> list() {
        logScanModeWarning();
        try {
            return client.listBuckets().stream().map(Bucket::name).sorted().toList();
        } catch (Exception e) {
            throw new IllegalStateException("Cannot list S3 buckets: set integration.testing.s3.connections."
                    + name + ".buckets explicitly", e);
        }
    }

    private void logScanModeWarning() {
        if (warningLogged) {
            return;
        }
        log.warn("integration.testing.s3.connections.{}.buckets is empty: all visible S3 buckets "
                + "of the connection are managed; an init declaration deletes their undeclared objects", name);
        warningLogged = true;
    }

    @Override
    public void ensureTarget(String bucket) {
        creator.create(bucket);
    }

    @Override
    public Set<String> ensurePresent(Set<String> declared, Set<String> existing) {
        return creator.createMissing(declared, existing);
    }

    @Override
    public Set<String> unexpectedBuckets(Set<String> declared, Set<String> existing) {
        Set<String> unexpected = new LinkedHashSet<>(existing);
        unexpected.removeAll(declared);
        return unexpected;
    }
}
