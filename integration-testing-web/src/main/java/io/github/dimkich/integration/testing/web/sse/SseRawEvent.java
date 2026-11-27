package io.github.dimkich.integration.testing.web.sse;

/**
 * One event parsed from a {@code text/event-stream} response.
 *
 * @param id      value of the {@code id} field
 * @param event   value of the {@code event} field
 * @param data    values of the {@code data} fields joined with a newline
 * @param comment comment lines joined with a newline
 */
record SseRawEvent(String id, String event, String data, String comment) {
}
