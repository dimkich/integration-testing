/**
 * Pure domain model of the ZooKeeper module.
 * <p>
 * The package contains logical and raw node values, the immutable path and node collections, the
 * raw read tree with its coverage, the managed snapshot that keeps the raw and logical value of
 * every node in one entry, the batched read level and the breadth-first tree assembly. It also
 * owns the managed scope, the declared state with its apply mode and apply request, the
 * reconciliation plan with its typed mutations and the state transition that folds the executed
 * plan into a snapshot, the operation result, the change vocabulary with the typed refresh action,
 * the event ledger, and the baseline state cache with its read and change ports. It depends only
 * on the JDK and Lombok: no Spring, no ZooKeeper client API, no schema registry and no storage.
 * Infrastructure talks to the model through the narrow
 * {@link io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNodeSerde},
 * {@link io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPathPolicy},
 * {@link io.github.dimkich.integration.testing.zookeeper.model.ZookeeperTreeSource} and
 * {@link io.github.dimkich.integration.testing.zookeeper.model.ZookeeperChangeSource} ports.
 */
package io.github.dimkich.integration.testing.zookeeper.model;
