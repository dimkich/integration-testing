package io.github.dimkich.integration.testing.s3.storage;

import io.github.dimkich.integration.testing.s3.model.S3BucketEntry;
import io.github.dimkich.integration.testing.s3.model.S3ObjectBody;
import io.github.dimkich.integration.testing.s3.model.S3ObjectEntry;
import io.github.dimkich.integration.testing.s3.model.S3ObjectId;
import io.github.dimkich.integration.testing.s3.model.S3ObjectMeta;
import io.github.dimkich.integration.testing.s3.util.S3ContentTypes;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * In-memory mirror of the managed buckets of one S3 connection.
 * <p>
 * The mirror is synchronized by a recursive listing: objects absent from the listing are dropped
 * and only new or changed objects are downloaded, so unchanged bodies stay in memory. The listing
 * also carries the content type when the server supports the MinIO metadata extension, so a
 * content-type-only change is visible without a second request. The prefetcher may already have a
 * body of a changed object; the listing remains authoritative and decides which body is accepted.
 * The init reconciler compares declarations against the mirror and records its own uploads,
 * deletions and bucket changes, so a snapshot never needs a second listing or a download of an
 * object it has just uploaded.
 * <p>
 * Entries are immutable and are replaced rather than mutated by every synchronization and init
 * write, so a snapshot can share them with the mirror. Every change of the mirrored state
 * increments the version, so the storage can skip rebuilding and diffing an unchanged snapshot.
 */
@RequiredArgsConstructor
public class S3ObjectCache {

    private final S3Repository repository;
    private final S3ObjectPrefetcher prefetcher;
    private final S3BucketSet buckets;

    /** Mirrored objects by identity, in the order they were first seen. */
    private final Map<S3ObjectId, S3ObjectEntry> entries = new LinkedHashMap<>();

    /** Managed buckets that exist at the last synchronization. */
    private final Set<String> existingBuckets = new LinkedHashSet<>();

    /** Whether the entries reflect the real bucket content. */
    private boolean synchronizedWithS3;

    /**
     * Monotonic version of the mirrored state. The version changes whenever an object or a bucket
     * is added, replaced or removed, so equal versions mean equal snapshots.
     */
    @Getter
    private long version;

    /** Cached metadata snapshot and the state version it describes. */
    private long metadataVersion = -1;

    /** Immutable metadata snapshot reused while {@link #version} does not change. */
    private Map<S3ObjectId, S3ObjectMeta> metadata = Map.of();

    /**
     * Synchronizes the mirror with the managed buckets: objects absent from the listing are
     * dropped, new or changed objects are downloaded, unchanged objects keep their cached content,
     * and the existing bucket set is refreshed.
     * <p>
     * The flag is cleared before the first request, so a failure in the middle leaves the mirror
     * marked as stale and the next synchronization lists the buckets again. A failed
     * synchronization also drops the metadata cache, because entries may already have been
     * replaced without a version increment.
     *
     * @throws Exception when S3 or the serde fails
     */
    public void synchronize() throws Exception {
        synchronizedWithS3 = false;
        try {
            S3Listing actual = repository.list(buckets.list());
            boolean changed = entries.keySet().retainAll(actual.objects().keySet());
            if (false == existingBuckets.equals(actual.buckets())) {
                existingBuckets.clear();
                existingBuckets.addAll(actual.buckets());
                changed = true;
            }
            for (Map.Entry<S3ObjectId, S3ObjectMeta> entry : actual.objects().entrySet()) {
                S3ObjectEntry current = entries.get(entry.getKey());
                S3ObjectMeta meta = entry.getValue();
                if (null == current || false == current.isSameVersion(meta)) {
                    entries.put(entry.getKey(), load(entry.getKey(), meta));
                    changed = true;
                } else if (null != meta.contentType()
                        && false == Objects.equals(current.getContentType(), meta.contentType())) {
                    if (sameCodec(entry.getKey(), current.getContentType(), meta.contentType())) {
                        entries.put(entry.getKey(), current.withContentType(meta.contentType()));
                    } else {
                        entries.put(entry.getKey(), load(entry.getKey(), meta));
                    }
                    changed = true;
                }
            }
            if (changed) {
                version++;
            }
            synchronizedWithS3 = true;
        } catch (Exception e) {
            metadataVersion = -1;
            throw e;
        }
    }

    /**
     * Returns the metadata of every mirrored object. The same immutable snapshot is returned while
     * the mirrored state version is unchanged; a new snapshot is built after an object or bucket
     * change.
     *
     * @return metadata by object identity
     */
    public Map<S3ObjectId, S3ObjectMeta> metadata() {
        if (metadataVersion == version) {
            return metadata;
        }
        Map<S3ObjectId, S3ObjectMeta> fresh = new LinkedHashMap<>(entries.size());
        entries.forEach((id, entry) -> fresh.put(id, entry.getMeta()));
        metadata = Collections.unmodifiableMap(fresh);
        metadataVersion = version;
        return metadata;
    }

    /**
     * Returns whether the mirrored state still has the given version.
     *
     * @param version version captured earlier
     * @return {@code true} when the state did not change since the capture
     */
    public boolean hasVersion(long version) {
        return this.version == version;
    }

    private S3ObjectEntry load(S3ObjectId id, S3ObjectMeta meta) throws Exception {
        S3ObjectBody body = prefetcher.take(id, meta);
        if (null == body) {
            return repository.load(id, meta);
        }
        return repository.toEntry(id, body, meta.contentType());
    }

    /**
     * Returns whether two content types use the same codec configuration. A content-type change
     * within one format only updates metadata; a format or charset change rereads the object,
     * because the stored value was projected by another codec.
     *
     * @param id              object identity
     * @param firstContentType first content type, may be {@code null}
     * @param secondContentType second content type, may be {@code null}
     * @return {@code true} when the cached value stays valid
     */
    private static boolean sameCodec(S3ObjectId id, String firstContentType, String secondContentType) {
        String firstFormat = S3ContentTypes.format(firstContentType, id.key());
        String secondFormat = S3ContentTypes.format(secondContentType, id.key());
        if (!Objects.equals(firstFormat, secondFormat)) {
            return false;
        }
        boolean text = firstFormat == null || S3ContentTypes.STRING.equals(firstFormat);
        return !text || Objects.equals(S3ContentTypes.charset(firstContentType),
                S3ContentTypes.charset(secondContentType));
    }

    /**
     * Synchronizes the mirror only when it has not been synchronized yet.
     *
     * @return {@code true} when this call performed the synchronization
     * @throws Exception when S3 or the serde fails
     */
    public boolean synchronizeIfNeeded() throws Exception {
        if (synchronizedWithS3) {
            return false;
        }
        synchronize();
        return true;
    }

    /**
     * Builds a snapshot of the mirror keyed by the display form of the bucket or object identity.
     * Values are shared with the mirror: an entry is immutable, so the snapshot stays stable after
     * a later synchronization replaces an entry instead of mutating it.
     *
     * @return snapshot keyed by {@code bucket:<name>} and {@code bucket/key} in display order
     */
    public Map<String, Object> snapshot() {
        Map<String, Object> snapshot = new TreeMap<>();
        for (String bucket : existingBuckets) {
            snapshot.put(S3BucketEntry.displayKey(bucket), new S3BucketEntry(bucket));
        }
        entries.forEach((id, entry) -> snapshot.put(id.displayKey(), entry));
        return snapshot;
    }

    /**
     * Returns whether the mirrored object has the same size, ETag and content type.
     *
     * @param id          object identity
     * @param meta        expected size and ETag
     * @param contentType expected content type, may be {@code null}
     * @return {@code true} when the mirrored object matches the expected version
     */
    boolean isUpToDate(S3ObjectId id, S3ObjectMeta meta, String contentType) {
        S3ObjectEntry entry = entries.get(id);
        return entry != null
                && entry.isSameVersion(meta)
                && Objects.equals(entry.getContentType(), contentType);
    }

    /**
     * Returns the mirrored identities that are not declared by an init. Only unexpected identities
     * are collected, so a case whose seed covers the mirror does not copy every mirrored identity.
     *
     * @param declared identities declared by the init
     * @return undeclared identities, in the iteration order of the mirror
     */
    Set<S3ObjectId> unexpected(Set<S3ObjectId> declared) {
        Set<S3ObjectId> unexpected = new LinkedHashSet<>();
        for (S3ObjectId id : entries.keySet()) {
            if (!declared.contains(id)) {
                unexpected.add(id);
            }
        }
        return unexpected;
    }

    /**
     * Returns a read-only view of the existing managed buckets.
     *
     * @return existing bucket names
     */
    Set<String> existingBuckets() {
        return Collections.unmodifiableSet(existingBuckets);
    }

    /**
     * Records an object uploaded or re-typed by the init reconciler, so the following snapshot
     * does not download it again.
     *
     * @param id    object identity
     * @param entry uploaded object
     */
    void record(S3ObjectId id, S3ObjectEntry entry) {
        entries.put(id, entry);
        version++;
    }

    /**
     * Removes objects deleted by the init reconciler.
     *
     * @param ids deleted object identities
     */
    void removeAll(Collection<S3ObjectId> ids) {
        if (entries.keySet().removeAll(ids)) {
            version++;
        }
    }

    /**
     * Records a bucket created by the init reconciler.
     *
     * @param bucket bucket name
     */
    void addBucket(String bucket) {
        if (existingBuckets.add(bucket)) {
            version++;
        }
    }

    /**
     * Removes a bucket deleted by the init reconciler.
     *
     * @param bucket bucket name
     */
    void removeBucket(String bucket) {
        if (existingBuckets.remove(bucket)) {
            version++;
        }
    }

    /**
     * Marks the mirror as not reflecting S3, so the next synchronization lists the buckets again.
     */
    public void markStale() {
        synchronizedWithS3 = false;
    }
}
