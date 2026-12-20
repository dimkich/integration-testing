package io.github.dimkich.integration.testing.web.sse;

import io.github.dimkich.integration.testing.web.client.TestHttpClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.RequestEntity;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * HTTP subscription and reader thread of one SSE connection.
 * <p>
 * The subscription opens the event stream, validates the response status and reads events on a
 * daemon thread. Opening waits until the server sends the response headers; closing cancels the
 * request and closes the body stream.
 */
@Slf4j
final class SseSubscription {
    private final TestHttpClient client;
    private final RequestEntity<?> request;
    private final String name;
    private final String url;
    private final Duration connectTimeout;
    private final Consumer<SseRawEvent> events;
    private final Runnable onTerminate;
    private final CountDownLatch opened = new CountDownLatch(1);
    private final CountDownLatch closed = new CountDownLatch(1);

    private volatile Throwable openError;
    private volatile InputStream input;
    private volatile CompletableFuture<HttpResponse<InputStream>> future;
    private volatile boolean closing;

    SseSubscription(TestHttpClient client, RequestEntity<?> request, String name, Duration connectTimeout,
                    Consumer<SseRawEvent> events, Runnable onTerminate) {
        this.client = client;
        this.request = request;
        this.name = name;
        this.url = request.getUrl().toString();
        this.connectTimeout = connectTimeout;
        this.events = events;
        this.onTerminate = onTerminate;
    }

    /**
     * Opens the subscription and waits until the server has sent the response headers.
     */
    void start() {
        URI target = client.resolve(request.getUrl());
        HttpHeaders headers = client.prepareHeaders(request.getHeaders(), HttpMethod.GET, target);
        try {
            future = client.openSse(target, headers);
        } catch (RuntimeException e) {
            close();
            throw e;
        }
        Thread thread = new Thread(this::read, "sse-" + name);
        thread.setDaemon(true);
        thread.start();
        try {
            if (!opened.await(connectTimeout.toMillis(), TimeUnit.MILLISECONDS)) {
                close();
                throw new IllegalStateException("SSE subscription to " + url + " timed out after "
                        + connectTimeout);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            close();
            throw new IllegalStateException("SSE subscription to " + url + " was interrupted", e);
        }
        if (openError != null) {
            close();
            throw new IllegalStateException("SSE subscription to " + url + " failed", openError);
        }
    }

    /**
     * Checks whether the subscription is still open: neither closed by the client nor terminated
     * by the server.
     *
     * @return {@code true} while the subscription is open
     */
    boolean isOpen() {
        return !closing && closed.getCount() > 0;
    }

    /**
     * Waits until the connection is closed by the server or by the client.
     *
     * @param timeout maximum wait
     */
    void awaitClosed(Duration timeout) {
        try {
            if (!closed.await(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                log.warn("SSE connection [{}] did not close in time", name);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Cancels the subscription and closes the response body.
     */
    void close() {
        closing = true;
        onTerminate.run();
        CompletableFuture<HttpResponse<InputStream>> current = future;
        if (current != null) {
            current.cancel(true);
        }
        closeInput();
    }

    private void read() {
        try {
            HttpResponse<InputStream> response = future.get();
            if (response.statusCode() != 200) {
                String body;
                try (InputStream responseBody = response.body()) {
                    body = new String(responseBody.readAllBytes(), StandardCharsets.UTF_8);
                }
                openError = new IllegalStateException("status " + response.statusCode()
                        + ", body: " + body);
                opened.countDown();
                return;
            }
            input = response.body();
            opened.countDown();
            try (InputStream stream = input) {
                SseReader.read(stream, events);
            } finally {
                input = null;
            }
        } catch (CancellationException e) {
            // closed by the test
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Throwable e) {
            if (opened.getCount() > 0) {
                openError = e;
                opened.countDown();
            } else if (!closing) {
                log.warn("SSE connection [{}] failed", name, e);
            }
        } finally {
            onTerminate.run();
            closed.countDown();
            closeInput();
        }
    }

    private void closeInput() {
        InputStream stream = input;
        input = null;
        if (stream != null) {
            try {
                stream.close();
            } catch (IOException e) {
                log.debug("Failed to close SSE connection [{}]", name, e);
            }
        }
    }
}
