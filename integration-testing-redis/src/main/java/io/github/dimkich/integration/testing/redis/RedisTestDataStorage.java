package io.github.dimkich.integration.testing.redis;

import io.github.dimkich.integration.testing.NowSetter;
import io.github.dimkich.integration.testing.initialization.InitializationService;
import io.github.dimkich.integration.testing.initialization.key.value.KeyValueStorageInit;
import io.github.dimkich.integration.testing.redis.replication.RedisInMemoryStore;
import io.github.dimkich.integration.testing.storage.SnapshotTestDataStorage;
import io.github.dimkich.integration.testing.storage.diff.ObjectsDifference;
import io.github.dimkich.integration.testing.storage.diff.model.DiffEntry;
import io.github.dimkich.integration.testing.storage.keyvalue.KeyValueDataStorage;
import lombok.Getter;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

/**
 * {@link KeyValueDataStorage} backed by a live Redis connection and an in-memory mirror
 * maintained by replication.
 * <p>
 * Spring registers one bean per configured connection
 * ({@link io.github.dimkich.integration.testing.redis.config.RedisConfig}); the bean name is
 * {@code connectionName + "TestDataStorage"}. The class connects the snapshot lifecycle with the
 * connection: {@link RedisKeyValueSeeder} reconciles declarations, {@link #doGetCurrentValue()}
 * reads the mirror, and {@link #setNow} advances virtual time.
 * <p>
 * A repeated full declaration writes only the declaration delta and the declared keys changed by
 * the application, so a large container declaration is not rewritten for every case inside the
 * container. Removal of undeclared keys uses a targeted {@code DEL} against the replication
 * mirror.
 * <p>
 * {@link #clearAll()} issues {@code FLUSHALL} only when the mirror is not empty and clears it
 * immediately, so the baseline never observes keys that the server has already removed but
 * replication has not yet delivered.
 *
 * @see io.github.dimkich.integration.testing.redis.replication.RedisInMemoryStore
 * @see RedisKeyValueSeeder
 * @see KeyValueDataStorage
 */
public class RedisTestDataStorage extends SnapshotTestDataStorage implements KeyValueDataStorage, NowSetter {
    @Getter
    private final String name;
    private final RedisInMemoryStore memStore;
    private final RedisKeyValueSeeder seeder;
    @Setter(onMethod_ = {@Autowired, @Lazy})
    private InitializationService initializationService;

    public RedisTestDataStorage(String name, RedisInMemoryStore memStore, RedisKeyValueSeeder seeder,
                                ObjectsDifference objectsDifference) {
        super(objectsDifference);
        this.name = name;
        this.memStore = memStore;
        this.seeder = seeder;
    }

    /**
     * Advances virtual time for this Redis instance: purges expired entries in the in-memory store
     * and on the server, then marks this storage as changed so the baseline is refreshed before the
     * test.
     *
     * @param dateTime new "current" time for TTL evaluation and purge
     */
    @Override
    public void setNow(ZonedDateTime dateTime) {
        seeder.purgeExpired(dateTime);
        markAffected();
    }

    /**
     * {@inheritDoc}
     * <p>
     * Flushes the server and clears the mirror immediately, so a baseline taken right after the
     * clear cannot contain keys that the server has already removed.
     */
    @Override
    public void clearAll() {
        if (seeder.clearAll()) {
            markAffected();
        }
    }

    /**
     * {@inheritDoc}
     * <p>
     * Delegates the reconciliation to {@link RedisKeyValueSeeder} and refreshes the baseline only
     * when the storage actually changed.
     */
    @Override
    public void applyInit(Map<Object, Object> declared, Map<Object, Object> changed, boolean removeUnexpected) {
        if (seeder.applyInit(declared, changed, removeUnexpected)) {
            markAffected();
        }
    }

    /**
     * {@inheritDoc}
     * <p>
     * Returns a clone of the in-memory replication snapshot and remembers the mirror version that
     * the snapshot corresponds to.
     *
     * @return snapshot map from the paired in-memory store
     */
    @Override
    protected Map<String, Object> doGetCurrentValue() {
        seeder.snapshotTaken();
        return memStore.getSnapshot();
    }

    /**
     * {@inheritDoc}
     * <p>
     * Marks the beginning of a test and refreshes the baseline when a full apply happened and a
     * later initializer changed the mirror after it.
     */
    @Override
    protected void beforePrepareForTest() {
        if (seeder.beforeTest()) {
            markAffected();
        }
    }

    /**
     * {@inheritDoc}
     * <p>
     * When the mirror did not change, the snapshot and diff are skipped and the next apply is not
     * forced: no copy of the init state is taken and no full apply with a mirror scan is run.
     * Otherwise remembers the top-level keys that changed, so the next full apply can restore only
     * those declared entries. Resets initialization status to {@link KeyValueStorageInit}.
     */
    @Override
    public List<DiffEntry> getDiff() throws Exception {
        boolean unchanged = seeder.versionUnchanged();
        List<DiffEntry> diff = unchanged ? List.of() : super.getDiff();
        seeder.diffTaken(diff);
        if (!unchanged) {
            initializationService.changeCurrentStatus(KeyValueStorageInit.class);
        }
        return diff;
    }
}
