package io.github.dimkich.integration.testing.format.xml.tnode;

import lombok.experimental.UtilityClass;

import java.io.IOException;

/**
 * Escaping rules of the XML 1.1 character model previously provided by Woodstox.
 */
@UtilityClass
class XmlEscaper {
    private static final int HIGH_CHAR = 0xFFFE;

    String escapeText(String text) throws IOException {
        if (text == null) {
            return null;
        }
        StringBuilder escaped = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '<') {
                escaped.append("&lt;");
            } else if (c == '&') {
                escaped.append("&amp;");
            } else if (c == '>') {
                if (i == 0 || text.charAt(i - 1) == ']') {
                    escaped.append("&gt;");
                } else {
                    escaped.append(c);
                }
            } else if (c == '\t' || c == '\n') {
                escaped.append(c);
            } else if (c < 0x20) {
                if (c == 0) {
                    throw new IOException("Invalid null character in text to output");
                }
                appendEntity(escaped, c);
            } else if (c >= 0x7F && c <= 0x9F) {
                appendEntity(escaped, c);
            } else if (c >= HIGH_CHAR) {
                appendEntity(escaped, c);
            } else {
                escaped.append(c);
            }
        }
        return escaped.toString();
    }

    String escapeAttribute(String text) throws IOException {
        if (text == null) {
            return null;
        }
        StringBuilder escaped = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') {
                escaped.append("&quot;");
            } else if (c == '<') {
                escaped.append("&lt;");
            } else if (c == '&') {
                escaped.append("&amp;");
            } else if (c < 0x20) {
                if (c == 0) {
                    throw new IOException("Invalid null character in text to output");
                }
                appendEntity(escaped, c);
            } else if (c >= HIGH_CHAR) {
                appendEntity(escaped, c);
            } else {
                escaped.append(c);
            }
        }
        return escaped.toString();
    }

    private void appendEntity(StringBuilder escaped, int c) {
        escaped.append("&#x").append(Integer.toHexString(c)).append(';');
    }
}
