package io.github.dimkich.integration.testing.s3.storage.prefetch;

import io.github.dimkich.integration.testing.s3.model.S3ObjectBody;
import io.github.dimkich.integration.testing.s3.model.S3ObjectId;
import io.github.dimkich.integration.testing.s3.model.S3ObjectMeta;
import io.github.dimkich.integration.testing.s3.storage.S3ObjectPrefetcher;
import lombok.RequiredArgsConstructor;

/**
 * Null Object of the prefetcher: used for every connection that does not support or does not
 * enable object notifications. It keeps callers free of {@code null} checks and makes no network
 * requests.
 */
@RequiredArgsConstructor
public class NoopObjectPrefetcher implements S3ObjectPrefetcher {

    @Override
    public boolean start() {
        return false;
    }

    @Override
    public boolean isEnabled() {
        return false;
    }

    @Override
    public S3ObjectBody take(S3ObjectId id, S3ObjectMeta meta) {
        return null;
    }
}
