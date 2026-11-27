package io.github.dimkich.integration.testing.web.stream;

import io.netty.channel.Channel;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe registry of active channels grouped by connection and URL. Shared by all
 * streaming transports.
 */
public class ChannelSessionRegistry {
    private final ConcurrentHashMap<Key, Set<Channel>> sessions = new ConcurrentHashMap<>();

    public void register(String connection, String url, Channel channel) {
        sessions.compute(new Key(connection, url), (key, channels) -> {
            Set<Channel> result = channels == null ? ConcurrentHashMap.newKeySet() : channels;
            result.add(channel);
            return result;
        });
    }

    public void unregister(String connection, String url, Channel channel) {
        sessions.computeIfPresent(new Key(connection, url), (key, channels) -> {
            channels.remove(channel);
            return channels.isEmpty() ? null : channels;
        });
    }

    public Set<Channel> getChannels(String connection, String url) {
        return sessions.getOrDefault(new Key(connection, url), Set.of());
    }

    private record Key(String connection, String url) {
    }
}
