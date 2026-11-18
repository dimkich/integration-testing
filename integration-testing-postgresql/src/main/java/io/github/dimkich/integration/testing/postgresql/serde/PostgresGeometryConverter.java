package io.github.dimkich.integration.testing.postgresql.serde;

import io.github.dimkich.integration.testing.postgresql.model.metadata.PostgresColumnSerdeContext;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Converts a PostgreSQL geometric literal into maps and lists of {@link Double} coordinates.
 * Point-like values become {@code {x, y}} maps; multi-point types become lists of such maps.
 * The order of keys follows the order of coordinates in the literal.
 */
final class PostgresGeometryConverter extends PostgresConverter {

    private final String typeName;

    PostgresGeometryConverter(String typeName) {
        this.typeName = typeName;
    }

    @Override
    public Object convert(ByteBuffer input, PostgresColumnSerdeContext context) {
        if (input == null) {
            return null;
        }
        Cursor cursor = new Cursor(decode(input));
        Object result = switch (typeName) {
            case "point" -> readPoint(cursor);
            case "line" -> readLine(cursor);
            case "lseg" -> readPoints(cursor, '[', ']');
            case "box" -> readBox(cursor);
            case "path", "polygon" -> readPath(cursor);
            case "circle" -> readCircle(cursor);
            default -> throw new IllegalArgumentException("Unsupported geometric type " + typeName);
        };
        cursor.finish();
        return result;
    }

    private static Map<String, Object> readPoint(Cursor cursor) {
        cursor.expect('(');
        String x = cursor.readNumber();
        cursor.expect(',');
        String y = cursor.readNumber();
        cursor.expect(')');
        Map<String, Object> point = new LinkedHashMap<>(2);
        point.put("x", Double.valueOf(x));
        point.put("y", Double.valueOf(y));
        return point;
    }

    private static Map<String, Object> readLine(Cursor cursor) {
        cursor.expect('{');
        String a = cursor.readNumber();
        cursor.expect(',');
        String b = cursor.readNumber();
        cursor.expect(',');
        String c = cursor.readNumber();
        cursor.expect('}');
        Map<String, Object> line = new LinkedHashMap<>(3);
        line.put("a", Double.valueOf(a));
        line.put("b", Double.valueOf(b));
        line.put("c", Double.valueOf(c));
        return line;
    }

    private static List<Map<String, Object>> readPoints(Cursor cursor, char open, char close) {
        cursor.expect(open);
        List<Map<String, Object>> points = new ArrayList<>();
        if (cursor.peek(close)) {
            cursor.expect(close);
            return points;
        }
        while (true) {
            points.add(readPoint(cursor));
            if (cursor.peek(',')) {
                cursor.expect(',');
                continue;
            }
            cursor.expect(close);
            return points;
        }
    }

    private static Map<String, Object> readBox(Cursor cursor) {
        Map<String, Object> first = readPoint(cursor);
        cursor.expect(',');
        Map<String, Object> second = readPoint(cursor);
        Map<String, Object> box = new LinkedHashMap<>(4);
        box.put("x1", first.get("x"));
        box.put("y1", first.get("y"));
        box.put("x2", second.get("x"));
        box.put("y2", second.get("y"));
        return box;
    }

    private static List<Map<String, Object>> readPath(Cursor cursor) {
        char open = cursor.peek('[') ? '[' : '(';
        char close = open == '[' ? ']' : ')';
        return readPoints(cursor, open, close);
    }

    private static Map<String, Object> readCircle(Cursor cursor) {
        cursor.expect('<');
        Map<String, Object> center = readPoint(cursor);
        cursor.expect(',');
        String radius = cursor.readNumber();
        cursor.expect('>');
        Map<String, Object> circle = new LinkedHashMap<>(3);
        circle.put("x", center.get("x"));
        circle.put("y", center.get("y"));
        circle.put("radius", Double.valueOf(radius));
        return circle;
    }

    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class Cursor {
        private final String text;
        private int pos;

        private void skipWhitespace() {
            while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
                pos++;
            }
        }

        private boolean peek(char ch) {
            skipWhitespace();
            return pos < text.length() && text.charAt(pos) == ch;
        }

        private void expect(char ch) {
            if (!peek(ch)) {
                throw new IllegalArgumentException("Malformed geometric literal at index " + pos
                        + ", expected '" + ch + "'");
            }
            pos++;
        }

        private String readNumber() {
            skipWhitespace();
            int start = pos;
            while (pos < text.length()) {
                char ch = text.charAt(pos);
                if (ch == ',' || ch == '(' || ch == ')' || ch == '[' || ch == ']'
                        || ch == '{' || ch == '}' || ch == '<' || ch == '>'
                        || Character.isWhitespace(ch)) {
                    break;
                }
                pos++;
            }
            if (start == pos) {
                throw new IllegalArgumentException("Malformed geometric literal at index " + pos
                        + ", expected a number");
            }
            return text.substring(start, pos);
        }

        private void finish() {
            skipWhitespace();
            if (pos != text.length()) {
                throw new IllegalArgumentException("Malformed geometric literal at index " + pos
                        + ", unexpected '" + text.charAt(pos) + "'");
            }
        }
    }
}
