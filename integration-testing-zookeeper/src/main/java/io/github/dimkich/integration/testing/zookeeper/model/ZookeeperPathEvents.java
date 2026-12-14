package io.github.dimkich.integration.testing.zookeeper.model;

/**
 * Accumulated watch events and credited writes of one path.
 * <p>
 * The ledger replaces the accumulated value on every event or credit, so the tally itself is
 * immutable. A path with only credited writes has no event kind and therefore cannot be
 * considered a delete-only change.
 *
 * @param events     number of observed watch events
 * @param kind       kind of the last observed event, {@link ZookeeperEventKind#NONE} when no event
 *                   was observed
 * @param ownWrites  number of credited framework writes
 */
record ZookeeperPathEvents(int events, ZookeeperEventKind kind, int ownWrites) {

    /**
     * Returns the tally with one more observed event.
     *
     * @param kind event kind
     * @return updated tally
     */
    ZookeeperPathEvents withEvent(ZookeeperEventKind kind) {
        return new ZookeeperPathEvents(events + 1, kind, ownWrites);
    }

    /**
     * Returns the tally with one more credited write.
     *
     * @return updated tally
     */
    ZookeeperPathEvents withOwnWrite() {
        return new ZookeeperPathEvents(events, kind, ownWrites + 1);
    }
}
