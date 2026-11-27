package io.github.dimkich.integration.testing.web.client;

import io.github.dimkich.integration.testing.web.dto.SseReceivedEvent;
import io.github.dimkich.integration.testing.web.server.WebServerManager;
import lombok.RequiredArgsConstructor;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * JDK HTTP client that consumes Server-Sent Events in a background thread.
 */
@RequiredArgsConstructor
public class SseTestClient {
    private final WebServerManager manager;
    private final BlockingQueue<SseReceivedEvent> events = new LinkedBlockingQueue<>();
    private volatile InputStream stream;

    public void subscribe(String path) {
        subscribeOn("default", path);
    }

    public void subscribeOn(String server, String path) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(manager.getUrl(server) + path))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();
        try {
            HttpResponse<InputStream> response = client().send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("SSE subscription failed with status " + response.statusCode());
            }
            InputStream input = response.body();
            stream = input;
            Thread reader = new Thread(() -> read(input), "sse-test-reader");
            reader.setDaemon(true);
            reader.start();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to subscribe to SSE", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("SSE subscription interrupted", e);
        }
    }

    public SseReceivedEvent awaitEvent() {
        try {
            SseReceivedEvent event = events.poll(10, TimeUnit.SECONDS);
            if (event == null) {
                throw new IllegalStateException("SSE event timeout");
            }
            return event;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for SSE event", e);
        }
    }

    public void close() {
        InputStream input = stream;
        stream = null;
        if (input != null) {
            try {
                input.close();
            } catch (IOException e) {
                // ignore
            }
        }
    }

    private void read(InputStream input) {
        String id = null;
        String event = null;
        String comment = null;
        StringBuilder data = new StringBuilder();
        boolean hasData = false;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty()) {
                    if (id != null || event != null || comment != null || hasData) {
                        events.add(new SseReceivedEvent(id, event, hasData ? data.toString() : null, comment));
                    }
                    id = null;
                    event = null;
                    comment = null;
                    data.setLength(0);
                    hasData = false;
                } else if (line.startsWith(":")) {
                    String value = line.substring(1).trim();
                    comment = comment == null ? value : comment + '\n' + value;
                } else if (line.startsWith("id:")) {
                    id = line.substring(3).trim();
                } else if (line.startsWith("event:")) {
                    event = line.substring(6).trim();
                } else if (line.startsWith("data:")) {
                    if (hasData) {
                        data.append('\n');
                    }
                    data.append(line.substring(5).trim());
                    hasData = true;
                }
            }
        } catch (IOException e) {
            // connection closed
        }
    }

    private static HttpClient client() {
        return InsecureHttpClientFactory.builder().build();
    }
}
