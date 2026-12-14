package io.github.dimkich.integration.testing.zookeeper.storage;

import io.github.dimkich.integration.testing.wait.completion.WaitCompletionList;
import io.github.dimkich.integration.testing.zookeeper.ZookeeperWaitCompletion;
import lombok.RequiredArgsConstructor;

import java.util.List;

/**
 * Test probe of the wait-completion registration.
 * <p>
 * The standard coordinator discovers {@code WaitCompletion} beans by type, so a missing
 * per-connection bean would silently fall back to the storage barrier in {@code getDiff}. The probe
 * proves that every configured connection contributes its own wait-completion task and that the
 * coordinator sees it.
 */
@RequiredArgsConstructor
public class ZookeeperWaitCompletionProbe {

    private final List<ZookeeperWaitCompletion> completions;
    private final WaitCompletionList waitCompletion;

    /**
     * Returns the number of registered ZooKeeper wait-completion tasks.
     *
     * @return registered and coordinated task counts
     */
    public String registered() {
        long coordinated = waitCompletion.getTasks().stream()
                .filter(task -> task instanceof ZookeeperWaitCompletion)
                .count();
        return "registered=" + completions.size() + ",coordinated=" + coordinated;
    }
}
