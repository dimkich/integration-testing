package io.github.dimkich.integration.testing.s3.storage;

import io.github.dimkich.integration.testing.TestDataStorage;
import io.github.dimkich.integration.testing.initialization.InitializationService;
import io.github.dimkich.integration.testing.s3.initialization.S3SeedObject;
import io.github.dimkich.integration.testing.s3.initialization.S3StorageInit;
import io.github.dimkich.integration.testing.s3.model.S3ObjectId;
import io.github.dimkich.integration.testing.storage.SnapshotTestDataStorage;
import io.github.dimkich.integration.testing.storage.diff.ObjectsDifference;
import io.github.dimkich.integration.testing.storage.diff.model.DiffEntry;
import jakarta.annotation.PreDestroy;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * S3-compatible snapshot {@link TestDataStorage}.
 * <p>
 * The storage keeps a typed current-state mirror of every object and of the managed bucket set:
 * metadata from {@code LIST} and content deserialized by the module serde. The mirror belongs to
 * {@link S3ObjectCache}; seed reconciliation is delegated to {@link S3Seeder}, so this class only
 * connects the snapshot lifecycle with the managed storage. The mirror is synchronized once after
 * a test:
 * <ol>
 *   <li>{@code LIST} returns the current keys, sizes and ETags without reading object bodies;</li>
 *   <li>a key whose metadata did not change keeps the cached content and is not downloaded;</li>
 *   <li>a changed key is downloaded and compared by content.</li>
 * </ol>
 * {@link SnapshotTestDataStorage} captures the mirror before the test and compares it after.
 * {@link #doGetCurrentValue()} only takes a snapshot; S3 is read by {@link #getDiff()} before the
 * comparison, so the baseline and the diff share one listing.
 * <p>
 * A prefetcher may warm changed bodies while the test action runs. Embedded MinIO and an external
 * MinIO connection that enables prefetch use it; every other connection gets a no-op prefetcher.
 * It is best-effort:
 * the listing in {@link #getDiff()} stays authoritative, and a prefetcher that misses an event or
 * cannot start only makes the diff download the body itself.
 */
public class S3DataStorage extends SnapshotTestDataStorage {

    private final String name;
    private final S3Seeder seeder;
    private final S3ObjectCache cache;
    private final S3ObjectPrefetcher prefetcher;

    /** Version of the cache captured by the last snapshot, used to skip an unchanged diff. */
    private long snapshotVersion = -1;

    /**
     * Requests a re-apply of the S3 init before the next test: a test changes real objects, so
     * the container seed must be restored for every case. Injected lazily because the
     * initialization service depends on the init setups and therefore on this storage.
     */
    @Setter(onMethod_ = {@Autowired, @Lazy})
    private InitializationService initializationService;

    /**
     * Creates a storage.
     * <p>
     * The constructor is written manually because the superclass requires the diff engine before
     * the remaining fields can be assigned; Lombok cannot forward an argument to {@code super}.
     * All arguments are still constructor-injected by the Spring bean definition.
     *
     * @param name              storage name used in {@code <diff storage="...">}
     * @param seeder            seed reconciler
     * @param cache             current-state cache of the managed buckets
     * @param prefetcher        background body prefetcher, never {@code null}
     * @param objectsDifference diff engine
     */
    public S3DataStorage(String name, S3Seeder seeder, S3ObjectCache cache,
                         S3ObjectPrefetcher prefetcher, ObjectsDifference objectsDifference) {
        super(objectsDifference);
        this.name = name;
        this.seeder = seeder;
        this.cache = cache;
        this.prefetcher = prefetcher;
    }

    @Override
    public String getName() {
        return name;
    }

    /**
     * Returns a snapshot of the mirror. The init has already synchronized the mirror, so taking
     * the baseline of a regular test costs no network request.
     *
     * @return typed snapshot of the managed buckets
     */
    @Override
    protected Map<String, Object> doGetCurrentValue() {
        if (prefetcher.start()) {
            updateBaseline();
        }
        Map<String, Object> snapshot = cache.snapshot();
        snapshotVersion = cache.getVersion();
        return snapshot;
    }

    /**
     * {@inheritDoc}
     * <p>
     * Synchronizes the mirror with S3 before the comparison and marks the init state as changed,
     * so the seed is applied again before the next test case. Without it, objects mutated by a
     * test would leak into its neighbours and the suite would depend on the declaration order.
     * <p>
     * When the synchronization changes nothing, the previous snapshot is still current: the
     * storage returns an empty diff without rebuilding the snapshot map and without walking every
     * key through the diff engine. The network level is unchanged, because the synchronization
     * still lists the managed buckets.
     */
    @Override
    public List<DiffEntry> getDiff() throws Exception {
        cache.synchronize();
        afterSynchronize();
        List<DiffEntry> diff;
        if (cache.hasVersion(snapshotVersion)) {
            diff = List.of();
        } else {
            diff = super.getDiff();
        }
        initializationService.changeCurrentStatus(S3StorageInit.class);
        return diff;
    }

    /**
     * Reconciles the managed buckets with an {@code S3StorageInit} declaration using the mirror:
     * declared objects and buckets are created when they differ from the mirror, and undeclared
     * objects and discovered buckets are deleted. The mirror records every change, so the
     * following snapshot needs no download.
     *
     * @param buckets          buckets that must exist, including declared empty buckets
     * @param objects          objects that must be present
     * @param removeUnexpected whether objects and discovered buckets absent from the declaration
     *                         are deleted
     * @throws Exception when S3 or the serde fails
     */
    public void applyInit(Set<String> buckets, Map<S3ObjectId, S3SeedObject> objects,
                          boolean removeUnexpected) throws Exception {
        if (cache.synchronizeIfNeeded()) {
            afterSynchronize();
        }
        boolean changed;
        try {
            changed = seeder.apply(removeUnexpected, buckets, objects);
        } catch (Exception e) {
            cache.markStale();
            throw e;
        }
        if (changed) {
            updateBaseline();
            markAffected();
        }
    }

    /**
     * Stops the background prefetcher when the test context is closed.
     */
    @PreDestroy
    public void close() {
        prefetcher.stop();
    }

    private void afterSynchronize() {
        if (false == prefetcher.isEnabled()) {
            return;
        }
        updateBaseline();
        prefetcher.clear();
        prefetcher.logStats();
    }

    private void updateBaseline() {
        if (false == prefetcher.isEnabled()) {
            return;
        }
        prefetcher.updateBaseline(cache.metadata());
    }
}
