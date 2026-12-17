package io.github.dimkich.integration.testing.redis.replication.handler.stream.stream;

import com.moilioncircle.redis.replicator.cmd.impl.XTrimCommand;
import com.moilioncircle.redis.replicator.event.Event;
import io.github.dimkich.integration.testing.redis.model.RedisStream;
import io.github.dimkich.integration.testing.redis.replication.RedisInMemoryStore;
import io.github.dimkich.integration.testing.redis.replication.event.listener.RedisStreamHandler;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Component
public class XTrimCommandHandler implements RedisStreamHandler<XTrimCommand> {

    @Override
    public boolean canHandle(Class<? extends Event> eventClass) {
        return eventClass == XTrimCommand.class;
    }

    @Override
    public void handle(XTrimCommand event, RedisInMemoryStore store) {
        store.compute(event.getKey(), RedisStream.class, (schema, stream) -> {
            if (stream.isEmpty()) {
                return;
            }

            if (event.getMaxLen() != null) {
                long maxLen = event.getMaxLen().getCount();
                while (!stream.isEmpty() && stream.size() > maxLen) {
                    stream.pollFirstEntry();
                }
            } else if (event.getMinId() != null) {
                String minId = new String(event.getMinId().getId(), StandardCharsets.UTF_8);
                stream.headMap(minId, false).clear();
            }
        });
    }
}
