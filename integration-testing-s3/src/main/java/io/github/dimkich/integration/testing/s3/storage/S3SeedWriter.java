package io.github.dimkich.integration.testing.s3.storage;

import io.github.dimkich.integration.testing.s3.initialization.S3SeedObject;
import io.github.dimkich.integration.testing.s3.model.S3ObjectEntry;
import io.github.dimkich.integration.testing.s3.model.S3ObjectId;
import io.github.dimkich.integration.testing.s3.model.S3ObjectMeta;
import io.github.dimkich.integration.testing.s3.registry.S3ObjectRegistry;
import io.github.dimkich.integration.testing.s3.util.S3Errors;
import io.github.dimkich.integration.testing.s3.util.S3Etags;
import io.minio.errors.ErrorResponseException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Writes the objects declared by an init.
 * <p>
 * The declaration is immutable, so the serialized metadata is prepared once per declaration
 * identity. A case that does not change an object compares only this metadata and never reads the
 * body again. Every upload is marked in the prefetcher as a self-write, so the notification caused
 * by the seeder does not download the body that is already in memory.
 */
@Slf4j
@RequiredArgsConstructor
public class S3SeedWriter {

    private final S3Repository repository;
    private final S3BucketSet buckets;
    private final S3ObjectRegistry objects;
    private final S3ObjectCache cache;
    private final S3ObjectPrefetcher prefetcher;

    /** Prepared bodies by declaration; a declaration is immutable, so one preparation lasts. */
    private final Map<S3SeedObject, PreparedSeed> preparedSeeds = new IdentityHashMap<>();

    /**
     * Writes every declared object that differs from the mirror.
     *
     * @param seeds declared objects by resolved identity
     * @return number of uploaded objects
     * @throws Exception when S3 or the serde fails
     */
    int writeAll(Map<S3ObjectId, S3SeedObject> seeds) throws Exception {
        int uploaded = 0;
        for (Map.Entry<S3ObjectId, S3SeedObject> entry : seeds.entrySet()) {
            if (writeIfChanged(entry.getKey(), entry.getValue())) {
                uploaded++;
            }
        }
        return uploaded;
    }

    private boolean writeIfChanged(S3ObjectId id, S3SeedObject seed) throws Exception {
        PreparedSeed prepared = preparedSeeds.get(seed);
        if (null == prepared) {
            String contentType = seed.resolveContentType();
            byte[] bytes = body(id, seed, contentType);
            prepared = new PreparedSeed(contentType,
                    new S3ObjectMeta(bytes.length, S3Etags.md5(bytes), contentType));
            preparedSeeds.put(seed, prepared);
            if (isUpToDate(id, prepared)) {
                return false;
            }
            upload(id, bytes, contentType, prepared.meta());
            return true;
        }
        if (isUpToDate(id, prepared)) {
            return false;
        }
        upload(id, body(id, seed, prepared.contentType()), prepared.contentType(), prepared.meta());
        return true;
    }

    private boolean isUpToDate(S3ObjectId id, PreparedSeed prepared) {
        boolean upToDate = cache.isUpToDate(id, prepared.meta(), prepared.contentType());
        if (upToDate) {
            log.debug("S3 object {}/{} is up to date", id.bucket(), id.key());
        }
        return upToDate;
    }

    private byte[] body(S3ObjectId id, S3SeedObject seed, String contentType) throws IOException {
        return seed.body(value -> objects.write(id, contentType, value));
    }

    private void upload(S3ObjectId id, byte[] bytes, String contentType, S3ObjectMeta expected)
            throws Exception {
        prefetcher.expect(id, expected);
        for (int attempt = 1; ; attempt++) {
            try {
                S3ObjectMeta stored = repository.put(id, bytes, contentType);
                cache.record(id, new S3ObjectEntry(stored, objects.read(id, contentType, bytes)));
                return;
            } catch (ErrorResponseException e) {
                if (attempt > 1 || !S3Errors.isNoSuchBucket(e)) {
                    throw e;
                }
                buckets.ensureTarget(id.bucket());
                cache.addBucket(id.bucket());
            }
        }
    }

    /** Serialized declaration: the content type and the metadata used to compare versions. */
    private record PreparedSeed(String contentType, S3ObjectMeta meta) {
    }
}
