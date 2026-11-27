package io.github.dimkich.integration.testing.web.sse;

/**
 * Formats Server-Sent Event chunks.
 * <p>
 * Data and comment values are split into lines before they are written with their field prefix,
 * because a line break inside such a field would terminate it. The recognized line breaks are the
 * ones of the Unicode {@code \R} class: CRLF, CR, LF, NEL, LS and PS. The {@code id} and
 * {@code event} fields are written as single lines.
 */
public class SseWriter {

    /**
     * Builds one SSE chunk.
     *
     * @param id      event id, may be {@code null}
     * @param event   event name, may be {@code null}
     * @param data    serialized data, may be {@code null}
     * @param comment comment text, may be {@code null}
     * @return formatted chunk ending with an empty line
     */
    public String format(String id, String event, String data, String comment) {
        StringBuilder result = new StringBuilder();
        if (comment != null) {
            appendLines(result, ": ", comment);
        }
        if (id != null) {
            result.append("id: ").append(id).append('\n');
        }
        if (event != null) {
            result.append("event: ").append(event).append('\n');
        }
        if (data != null) {
            appendLines(result, "data: ", data);
        }
        result.append('\n');
        return result.toString();
    }

    private static void appendLines(StringBuilder result, String prefix, String value) {
        int start = 0;
        int length = value.length();
        for (int i = 0; i < length; i++) {
            char current = value.charAt(i);
            if (!isLineBreak(current)) {
                continue;
            }
            result.append(prefix).append(value, start, i).append('\n');
            if (current == '\r' && i + 1 < length && value.charAt(i + 1) == '\n') {
                i++;
            }
            start = i + 1;
        }
        result.append(prefix).append(value, start, length).append('\n');
    }

    private static boolean isLineBreak(char value) {
        return value == '\r' || value == '\n' || value == '\u0085' || value == '\u2028' || value == '\u2029';
    }
}
