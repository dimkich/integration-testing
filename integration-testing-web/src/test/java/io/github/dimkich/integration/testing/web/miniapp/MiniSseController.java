package io.github.dimkich.integration.testing.web.miniapp;

import io.github.dimkich.integration.testing.web.delivery.WebDelivery;
import io.github.dimkich.integration.testing.web.dto.ChatMessage;
import lombok.SneakyThrows;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * SSE endpoint of the embedded test application. It requires the cookie set by {@code /sut/login}
 * and sends a ping event on subscribe, so tests cover the shared cookie store and the automatic
 * delivery waiting. The {@code /sse-multi/{name}} endpoints keep independent streams for tests of
 * several simultaneous subscriptions.
 */
@RestController
@RequestMapping("/sut")
public class MiniSseController {
    private final Map<String, SseEmitter> emitters = new ConcurrentHashMap<>();
    private final Map<String, SseEmitter> multiEmitters = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> multiSequences = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    /**
     * Logs in by setting the session cookie.
     *
     * @return response with the {@code Set-Cookie} header
     */
    @GetMapping("/login")
    public ResponseEntity<String> login() {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.SET_COOKIE, "session=abc; Path=/");
        return new ResponseEntity<>("ok", headers, HttpStatus.OK);
    }

    /**
     * Logs out by deleting the session cookie.
     *
     * @return response with an expired {@code Set-Cookie} header
     */
    @GetMapping("/logout")
    public ResponseEntity<String> logout() {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.SET_COOKIE, "session=; Path=/; Max-Age=0");
        return new ResponseEntity<>("ok", headers, HttpStatus.OK);
    }

    /**
     * Returns a response with an invalid {@code Set-Cookie} header. The test client must ignore
     * the header and must not store a cookie.
     *
     * @return response with an invalid cookie
     */
    @GetMapping("/login-invalid")
    public ResponseEntity<String> loginInvalid() {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.SET_COOKIE, "session");
        return new ResponseEntity<>("ok", headers, HttpStatus.OK);
    }

    /**
     * Subscribes to the event stream.
     *
     * @param session session cookie
     * @return event stream
     */
    @GetMapping("/sse")
    public SseEmitter subscribe(@CookieValue(name = "session", required = false) String session) {
        if (!"abc".equals(session)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        SseEmitter emitter = new SseEmitter(30_000L);
        emitter.onCompletion(() -> emitters.remove(session, emitter));
        emitter.onError(error -> emitters.remove(session, emitter));
        emitters.put(session, emitter);
        try {
            emitter.send(SseEmitter.event().id(session + ":0").name("ping").data(new ChatMessage("ping")));
        } catch (IOException e) {
            emitter.completeWithError(e);
        }
        return emitter;
    }

    /**
     * Writes a stream with comments, multiline data, a field without a colon, an empty id and a
     * trailing event without a final blank line. The endpoint is used to test the client-side
     * parser of the Server-Sent Events wire format.
     *
     * @return raw event stream
     */
    @GetMapping(value = "/sse-raw", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<StreamingResponseBody> raw() {
        StreamingResponseBody body = output -> {
            WebDelivery.sseDelivery().recordSse("raw:1");
            String payload = """
                    : keep-alive
                    : still alive
                    event: note
                    data: first
                    data: second

                    unknown-field

                    : solo

                    id:
                    event: novalue
                    data: payload

                    id: raw:1
                    event: tail
                    data: last""";
            output.write(payload.getBytes(StandardCharsets.UTF_8));
            output.flush();
        };
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_EVENT_STREAM)
                .body(body);
    }

    /**
     * Delays the response headers by two seconds so an SSE client can hit its one-second
     * subscription timeout. The delay is longer than the connect timeout of the diagnostic test
     * connection.
     *
     * @return raw event stream
     */
    @SneakyThrows
    @GetMapping(value = "/sse-slow", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<String> slow() {
        Thread.sleep(2000);
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_EVENT_STREAM)
                .body("data: late\n\n");
    }

    /**
     * Sends an event whose data cannot be deserialized into the data type declared by the client.
     *
     * @return event stream
     */
    @GetMapping("/sse-bad")
    public SseEmitter bad() {
        SseEmitter emitter = new SseEmitter(30_000L);
        try {
            emitter.send(SseEmitter.event().id("bad:1").name("bad").data("not-json"));
        } catch (IOException e) {
            emitter.completeWithError(e);
        }
        return emitter;
    }

    /**
     * Sends an event whose id starts with a space. The space is stripped by the client parser and
     * by the event-id extraction used for delivery waiting.
     *
     * @return event stream
     */
    @GetMapping("/sse-spaced-id")
    public SseEmitter spacedId() {
        SseEmitter emitter = new SseEmitter(30_000L);
        try {
            emitter.send(SseEmitter.event().id(" spaced").name("spaced").data("value"));
        } catch (IOException e) {
            emitter.completeWithError(e);
        }
        return emitter;
    }

    /**
     * Sends an event without an id and then an event with an id. The second event acts as a
     * barrier, so the test can wait until the id-less event has been received.
     *
     * @return event stream
     */
    @GetMapping("/sse-no-id")
    public SseEmitter noId() {
        SseEmitter emitter = new SseEmitter(30_000L);
        try {
            emitter.send(SseEmitter.event().name("noid").data("hello"));
            emitter.send(SseEmitter.event().id("noid:1").name("noid-end").data("done"));
        } catch (IOException e) {
            emitter.completeWithError(e);
        }
        return emitter;
    }

    /**
     * Subscribes to an independent named event stream and sends an initial ping event.
     *
     * @param name stream name
     * @return event stream
     */
    @GetMapping("/sse-multi/{name}")
    public SseEmitter subscribeMulti(@PathVariable String name) {
        SseEmitter emitter = new SseEmitter(30_000L);
        emitter.onCompletion(() -> multiEmitters.remove(name, emitter));
        emitter.onError(error -> multiEmitters.remove(name, emitter));
        multiEmitters.put(name, emitter);
        multiSequences.put(name, new AtomicLong());
        try {
            emitter.send(SseEmitter.event().id(name + ":0").name("ping")
                    .data(new ChatMessage("ping-" + name)));
        } catch (IOException e) {
            emitter.completeWithError(e);
        }
        return emitter;
    }

    /**
     * Pushes an event to the named stream.
     *
     * @param name    stream name
     * @param message message to push
     * @return response body
     */
    @PostMapping("/sse-multi/{name}/push")
    public ResponseEntity<String> pushMulti(@PathVariable String name, @RequestBody ChatMessage message)
            throws IOException {
        SseEmitter emitter = multiEmitters.get(name);
        if (emitter == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        AtomicLong streamSequence = multiSequences.computeIfAbsent(name, key -> new AtomicLong());
        long next = streamSequence.incrementAndGet();
        emitter.send(SseEmitter.event().id(name + ":" + next).name("message").data(message));
        return ResponseEntity.ok("sent");
    }

    /**
     * Pushes an event to the active stream.
     *
     * @param session session cookie
     * @param message message to push
     * @return response body
     */
    @PostMapping("/sse/push")
    public ResponseEntity<String> push(@CookieValue("session") String session,
                                       @RequestBody ChatMessage message) throws IOException {
        SseEmitter emitter = emitters.get(session);
        if (emitter == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        long next = sequence.incrementAndGet();
        emitter.send(SseEmitter.event().id(session + ":" + next).name("message").data(message));
        return ResponseEntity.ok("sent");
    }
}
