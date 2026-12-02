package io.github.dimkich.integration.testing.kafka.inflight.ledger;

import lombok.extern.slf4j.Slf4j;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Tracks which topics each consumer is subscribed to, grouped by consumer group.
 *
 * <p>Two subscription shapes are supported:
 * <ul>
 *   <li>{@code registerExact} — the consumer subscribed to a fixed set of topics
 *       ({@code KafkaConsumer.subscribe(Collection)} or {@code assign(Collection)});</li>
 *   <li>{@code registerPattern} — the consumer subscribed via a regex
 *       ({@code KafkaConsumer.subscribe(Pattern)}).</li>
 * </ul>
 *
 * <p>Subscriptions are stored per consumer, not per group: Kafka allows consumers of
 * one group to subscribe to different topics, so a second consumer must not replace
 * the topics of the first one. A group is considered subscribed to a topic when any
 * of its consumers is. Re-subscribing a consumer replaces its previous subscription
 * of either shape, and closing or unsubscribing the consumer drops it.
 *
 * <p>Pattern matching results are memoized per group and topic to keep the
 * per-message hot path a plain {@link ConcurrentHashMap} lookup. The whole
 * per-group cache is dropped when the group's subscriptions change and cleared on
 * {@link #clearPatternCache()} (test boundary), so it never outlives its group.
 *
 * <p>Package-private: detail of {@link ClusterState}, not part of the ledger's
 * public surface.
 */
@Slf4j
final class TopicSubscriptions {

    private final ConcurrentHashMap<String, ConcurrentHashMap<Object, Set<String>>> exact = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ConcurrentHashMap<Object, Pattern>> patterns = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ConcurrentHashMap<String, Boolean>> patternCache = new ConcurrentHashMap<>();

    void registerExact(Object consumer, String groupId, Collection<String> topics) {
        exact.computeIfAbsent(groupId, g -> new ConcurrentHashMap<>())
                .put(consumer, new HashSet<>(topics));
        remove(patterns, groupId, consumer);
        patternCache.remove(groupId);
        log.debug("registered exact subscription: group [{}] -> topics {}", groupId, topics);
    }

    void registerPattern(Object consumer, String groupId, Pattern pattern) {
        patterns.computeIfAbsent(groupId, g -> new ConcurrentHashMap<>())
                .put(consumer, pattern);
        remove(exact, groupId, consumer);
        patternCache.remove(groupId);
        log.debug("registered pattern subscription: group [{}] -> pattern {}", groupId, pattern);
    }

    /** {@code true} if any consumer of {@code groupId} subscribes to {@code topic}. */
    boolean isSubscribed(String groupId, String topic) {
        ConcurrentHashMap<Object, Set<String>> groupExact = exact.get(groupId);
        if (groupExact != null) {
            for (Set<String> topics : groupExact.values()) {
                if (topics.contains(topic)) {
                    return true;
                }
            }
        }
        ConcurrentHashMap<Object, Pattern> groupPatterns = patterns.get(groupId);
        if (groupPatterns == null) {
            return false;
        }
        ConcurrentHashMap<String, Boolean> groupCache = patternCache.computeIfAbsent(
                groupId, g -> new ConcurrentHashMap<>());
        Boolean cached = groupCache.get(topic);
        if (cached != null) {
            return cached;
        }
        boolean matched = groupPatterns.values().stream().anyMatch(p -> p.matcher(topic).matches());
        groupCache.put(topic, matched);
        return matched;
    }

    /** All group ids that currently have at least one subscription. */
    Set<String> groupIds() {
        Set<String> all = new HashSet<>(exact.keySet());
        all.addAll(patterns.keySet());
        return all;
    }

    /** {@code true} if the group has at least one registered subscription. */
    boolean hasGroup(String groupId) {
        return exact.containsKey(groupId) || patterns.containsKey(groupId);
    }

    /** Drops the subscription of one consumer, e.g. when it unsubscribes or closes. */
    void removeConsumer(String groupId, Object consumer) {
        remove(exact, groupId, consumer);
        remove(patterns, groupId, consumer);
        patternCache.remove(groupId);
    }

    /** Drops all subscription state for a dead group. */
    void removeGroup(String groupId) {
        exact.remove(groupId);
        patterns.remove(groupId);
        patternCache.remove(groupId);
    }

    /** Clears only the pattern-match cache; subscriptions themselves are preserved. */
    void clearPatternCache() {
        patternCache.clear();
    }

    private static <V> void remove(ConcurrentHashMap<String, ConcurrentHashMap<Object, V>> subscriptions,
                                   String groupId, Object consumer) {
        ConcurrentHashMap<Object, V> consumers = subscriptions.get(groupId);
        if (consumers == null) {
            return;
        }
        consumers.remove(consumer);
        if (consumers.isEmpty()) {
            subscriptions.remove(groupId, consumers);
        }
    }
}
