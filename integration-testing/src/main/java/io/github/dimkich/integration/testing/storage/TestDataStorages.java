package io.github.dimkich.integration.testing.storage;

import io.github.dimkich.integration.testing.TestDataStorage;
import io.github.dimkich.integration.testing.execution.StubAnswer;
import io.github.dimkich.integration.testing.execution.TestExecutionPool;
import io.github.dimkich.integration.testing.storage.diff.model.DiffEntry;
import io.github.dimkich.integration.testing.storage.diff.model.StorageDiff;
import io.github.dimkich.integration.testing.util.FastPath;
import io.github.dimkich.integration.testing.util.TestTimings;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

@SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
@Component
@RequiredArgsConstructor
public class TestDataStorages {
    private final Map<String, TestDataStorage> storageMap;
    private final TestExecutionPool pool;

    @PostConstruct
    void init() {
        Map<String, TestDataStorage> map = new LinkedHashMap<>(FastPath.hashCapacity(storageMap.size()));
        for (TestDataStorage storage : storageMap.values()) {
            TestDataStorage previous = map.putIfAbsent(storage.getName(), storage);
            if (previous != null) {
                throw new IllegalStateException("Duplicate TestDataStorage name '" + storage.getName()
                        + "': " + previous.getClass().getName() + " and " + storage.getClass().getName());
            }
        }
        storageMap.clear();
        storageMap.putAll(map);
    }

    public <T extends TestDataStorage> T getTestDataStorage(String name, Class<T> cls) {
        TestDataStorage storage = storageMap.get(name);
        if (storage == null) {
            throw new IllegalStateException(String.format("TestDataStorage '%s' not found", name));
        }
        return cls.cast(storage);
    }

    public <T extends TestDataStorage> Stream<T> getTestDataStorages(Class<T> cls) {
        return storageMap.values().stream().filter(cls::isInstance).map(cls::cast);
    }

    /**
     * Computes the difference of every storage in parallel on the shared test pool.
     * <p>
     * The tasks are submitted together and every one of them is awaited, even when another
     * storage has already failed: this keeps no work running on the shared pool for the next
     * test. The first failure in storage order is rethrown, and the later ones are attached to
     * it as suppressed exceptions. The result keeps the deterministic order by storage name.
     *
     * @return differences of the storages that changed, or {@code null} when no storage changed
     */
    public List<StorageDiff> getDiff() {
        List<TestDataStorage> storages = new ArrayList<>(storageMap.values());
        List<List<DiffEntry>> entries = pool.invokeAll(storages, storage -> {
            if (TestTimings.isEnabled()) {
                long start = TestTimings.start();
                try {
                    return storage.getDiff();
                } finally {
                    TestTimings.stop("case.run.diff." + storage.getName(), start);
                }
            }
            return storage.getDiff();
        });
        List<StorageDiff> diff = new ArrayList<>();
        for (int i = 0; i < storages.size(); i++) {
            List<DiffEntry> storageEntries = entries.get(i);
            if (storageEntries != null && !storageEntries.isEmpty()) {
                diff.add(new StorageDiff(storages.get(i).getName(), storageEntries));
            }
        }
        diff.sort(Comparator.comparing(StorageDiff::storage));
        return diff.isEmpty() ? null : diff;
    }

    /**
     * Prepares all storages for the upcoming test. Snapshot storages refresh their baseline;
     * other storages keep the default no-op implementation.
     */
    public void prepareForTest() throws Exception {
        StubAnswer.enable(() -> {
            for (TestDataStorage storage : storageMap.values()) {
                prepareStorage(storage);
            }
        });
    }

    private static void prepareStorage(TestDataStorage storage) throws Exception {
        if (TestTimings.isEnabled()) {
            long start = TestTimings.start();
            try {
                storage.prepareForTest();
            } finally {
                TestTimings.stop("case.before.storages." + storage.getName(), start);
            }
        } else {
            storage.prepareForTest();
        }
    }
}
