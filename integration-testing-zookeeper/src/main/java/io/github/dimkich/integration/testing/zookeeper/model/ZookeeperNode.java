package io.github.dimkich.integration.testing.zookeeper.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.util.Arrays;
import java.util.Objects;

/**
 * Data and mode of one znode.
 * <p>
 * The wrapper is used both in a {@code KeyValueStorageInit} declaration and in the diff
 * presentation. {@link #data} is the logical value after serde; {@code null} means that the znode
 * has no data and an empty string means that it has empty data. {@link #ephemeral} is the creation
 * mode of a declared node and the observed mode of a node in a snapshot.
 * <p>
 * Equality includes the data and the ephemeral flag only. Server metadata (version, session id,
 * timestamps) is intentionally ignored: a test asserts the state, not the history of a znode.
 */
@Getter
@Setter
@NoArgsConstructor
@ToString
public class ZookeeperNode {

    /**
     * Logical node data, or {@code null} when the znode has no data.
     */
    private Object data;

    /**
     * Whether the znode is ephemeral.
     */
    private boolean ephemeral;

    /**
     * Creates a persistent node with the given data.
     *
     * @param data logical node data, may be {@code null}
     */
    public ZookeeperNode(Object data) {
        this.data = data;
    }

    /**
     * Creates a node with the given data and mode.
     *
     * @param data      logical node data, may be {@code null}
     * @param ephemeral whether the node is ephemeral
     */
    public ZookeeperNode(Object data, boolean ephemeral) {
        this.data = data;
        this.ephemeral = ephemeral;
    }

    /**
     * Returns whether the znode has data.
     *
     * @return {@code true} when the data is not {@code null}
     */
    public boolean hasData() {
        return data != null;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ZookeeperNode node)) {
            return false;
        }
        return ephemeral == node.ephemeral && Objects.deepEquals(data, node.data);
    }

    @Override
    public int hashCode() {
        return Arrays.deepHashCode(new Object[]{data, ephemeral});
    }
}
