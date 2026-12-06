package io.github.dimkich.integration.testing.s3.storage;

import io.github.dimkich.integration.testing.s3.model.S3ObjectBody;
import io.github.dimkich.integration.testing.s3.model.S3ObjectId;
import io.github.dimkich.integration.testing.s3.model.S3ObjectMeta;

import java.util.Map;

/**
 * Best-effort background prefetcher of changed S3 object bodies.
 * <p>
 * A prefetcher warms bodies that a test writes before the storage diff asks for them. It never
 * owns the authoritative state: the recursive listing performed by {@link S3ObjectCache} decides
 * which body is current, and a missed event, an unavailable listener or a failed download only
 * means that the diff downloads the body as usual.
 * <p>
 * The module uses {@code MinioObjectPrefetcher} for an embedded MinIO container and for an
 * external MinIO connection that explicitly enables prefetch. Every other connection receives
 * {@code NoopObjectPrefetcher}, so callers never branch on a missing prefetcher.
 */
public interface S3ObjectPrefetcher {

    /**
     * Starts the prefetcher once. A failure disables it without failing the test context.
     *
     * @return {@code true} when the prefetcher was opened by this call; {@code false} when it is
     * already started, unavailable or disabled
     */
    boolean start();

    /**
     * Returns whether the prefetcher uses a version baseline. A no-op prefetcher returns
     * {@code false}, so callers can skip building the baseline snapshot.
     *
     * @return {@code true} when {@link #updateBaseline(Map)} has an effect
     */
    default boolean isEnabled() {
        return true;
    }

    /**
     * Stops the prefetcher and releases its resources. The default implementation does nothing.
     */
    default void stop() {
    }

    /**
     * Replaces the version baseline used to skip events that cannot have changed the body. The
     * default implementation does nothing.
     *
     * @param baseline metadata of every mirrored object; the map is not mutated afterward
     */
    default void updateBaseline(Map<S3ObjectId, S3ObjectMeta> baseline) {
    }

    /**
     * Takes a prefetched body when it still describes the listed object version. A matching
     * download that is still in progress is awaited instead of issuing a duplicate request.
     *
     * @param id   object identity
     * @param meta metadata from the authoritative listing
     * @return matching body, or {@code null} when no usable body was prefetched
     */
    S3ObjectBody take(S3ObjectId id, S3ObjectMeta meta);

    /**
     * Marks an object written by the test framework itself, so its notification is skipped. The
     * default implementation does nothing.
     *
     * @param id   object identity
     * @param meta metadata of the body being written
     */
    default void expect(S3ObjectId id, S3ObjectMeta meta) {
    }

    /**
     * Drops pending and completed prefetches after the authoritative listing. The default
     * implementation does nothing.
     */
    default void clear() {
    }

    /**
     * Logs and resets the diagnostic counters of the last test. The default implementation does
     * nothing.
     */
    default void logStats() {
    }
}
