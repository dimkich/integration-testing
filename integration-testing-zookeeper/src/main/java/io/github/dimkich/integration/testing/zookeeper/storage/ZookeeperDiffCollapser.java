package io.github.dimkich.integration.testing.zookeeper.storage;

import io.github.dimkich.integration.testing.storage.diff.model.DiffEntry;
import io.github.dimkich.integration.testing.storage.diff.model.DiffOperation;
import io.github.dimkich.integration.testing.storage.diff.model.DiffTextKey;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPathSet;

import java.util.ArrayList;
import java.util.List;

/**
 * Presentation helpers for a ZooKeeper diff.
 * <p>
 * Diff entries carry textual keys, so a key is parsed into a path only at this presentation
 * boundary.
 */
class ZookeeperDiffCollapser {

    /**
     * Collapses the deletion entries of a removed subtree into one deletion of its topmost node.
     *
     * @param diff raw diff entries
     * @return entries without the descendants of a deleted path
     */
    List<DiffEntry> collapseDeletedSubtrees(List<DiffEntry> diff) {
        List<ZookeeperPath> deleted = new ArrayList<>();
        List<ZookeeperPath> parsedPaths = new ArrayList<>(diff.size());
        for (DiffEntry entry : diff) {
            if (entry.operation() == DiffOperation.DELETE
                    && entry.key() instanceof DiffTextKey key) {
                ZookeeperPath path = new ZookeeperPath(key.text());
                deleted.add(path);
                parsedPaths.add(path);
            } else {
                parsedPaths.add(null);
            }
        }
        ZookeeperPathSet topmost = new ZookeeperPathSet(deleted).topmost();
        List<DiffEntry> result = new ArrayList<>(diff.size());
        for (int i = 0; i < diff.size(); i++) {
            DiffEntry entry = diff.get(i);
            ZookeeperPath path = parsedPaths.get(i);
            if (path != null && topmost.containsAncestorOf(path)) {
                continue;
            }
            result.add(entry);
        }
        return result;
    }
}
