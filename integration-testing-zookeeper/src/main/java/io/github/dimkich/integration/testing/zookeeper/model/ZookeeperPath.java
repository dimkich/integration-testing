package io.github.dimkich.integration.testing.zookeeper.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Absolute normalized path of a ZooKeeper namespace.
 * <p>
 * The value object owns every operation on a path: validation, navigation and ordering. The root
 * {@code /} itself is a valid path because it is the boundary of the server namespace and the
 * anchor of the recursive watch, but it is not a znode: use {@link #isZnode()} to distinguish a
 * managed node from the root.
 * <p>
 * The record is comparable by the textual value, so it can be used as a key of a sorted map
 * without converting it back to a string.
 *
 * @param value absolute normalized path
 */
public record ZookeeperPath(String value) implements Comparable<ZookeeperPath> {

    public ZookeeperPath {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("ZooKeeper path must not be blank");
        }
        if (!value.startsWith("/")) {
            throw new IllegalStateException("ZooKeeper path '" + value + "' must be absolute");
        }
        int length = value.length();
        if (length > 1 && value.charAt(length - 1) == '/') {
            throw new IllegalStateException("ZooKeeper path '" + value + "' must not end with a slash");
        }
        int segmentStart = 1;
        for (int i = 1; i < length; i++) {
            char current = value.charAt(i);
            if (current == '\0') {
                throw new IllegalStateException("ZooKeeper path must not contain a NUL character");
            }
            if (current != '/') {
                continue;
            }
            int segmentLength = i - segmentStart;
            if (segmentLength == 0) {
                throw new IllegalStateException("ZooKeeper path '" + value
                        + "' contains an empty segment");
            }
            validateSegment(value, segmentStart, segmentLength);
            segmentStart = i + 1;
        }
        if (length > 1) {
            validateSegment(value, segmentStart, length - segmentStart);
        }
    }

    /**
     * Returns whether the path is the server root.
     *
     * @return {@code true} for {@code /}
     */
    public boolean isRoot() {
        return value.length() == 1;
    }

    /**
     * Returns whether the path is a real znode rather than the server root.
     *
     * @return {@code true} when the path is not the root
     */
    public boolean isZnode() {
        return !isRoot();
    }

    /**
     * Returns the path of a child below this path.
     *
     * @param name child name without a slash
     * @return absolute child path
     */
    public ZookeeperPath child(String name) {
        if (name == null || name.isEmpty()) {
            throw new IllegalStateException("ZooKeeper child name must not be empty");
        }
        if (name.indexOf('/') >= 0 || name.indexOf('\0') >= 0) {
            throw new IllegalStateException("ZooKeeper child name '" + name + "' is invalid");
        }
        if (".".equals(name) || "..".equals(name)) {
            throw new IllegalStateException("ZooKeeper child name '" + name + "' is invalid");
        }
        return new ZookeeperPath(isRoot() ? value + name : value + "/" + name);
    }

    /**
     * Returns the parent path. The parent of the server root is the server root itself.
     *
     * @return parent path
     */
    public ZookeeperPath parent() {
        if (isRoot()) {
            return this;
        }
        int index = value.lastIndexOf('/');
        return index <= 0 ? new ZookeeperPath("/") : new ZookeeperPath(value.substring(0, index));
    }

    /**
     * Returns the ancestors of the path from the top down, excluding the server root and the path
     * itself. For {@code /a/b/c} the result is {@code [/a, /a/b]}.
     *
     * @return ancestors in top-down order
     */
    public List<ZookeeperPath> ancestors() {
        List<ZookeeperPath> ancestors = new ArrayList<>();
        int index = value.indexOf('/', 1);
        while (index > 0) {
            ancestors.add(new ZookeeperPath(value.substring(0, index)));
            index = value.indexOf('/', index + 1);
        }
        return ancestors;
    }

    /**
     * Returns the number of path segments: the root has depth zero, {@code /a} has depth one.
     *
     * @return segment count
     */
    public int depth() {
        if (isRoot()) {
            return 0;
        }
        int depth = 1;
        for (int i = 1; i < value.length(); i++) {
            if (value.charAt(i) == '/') {
                depth++;
            }
        }
        return depth;
    }

    /**
     * Returns whether this path is a strict descendant of the given path.
     *
     * @param ancestor supposed ancestor
     * @return {@code true} for a strict descendant
     */
    public boolean isDescendantOf(ZookeeperPath ancestor) {
        if (ancestor == null || equals(ancestor)) {
            return false;
        }
        if (ancestor.isRoot()) {
            return true;
        }
        int ancestorLength = ancestor.value.length();
        return value.length() > ancestorLength
                && value.charAt(ancestorLength) == '/'
                && value.startsWith(ancestor.value);
    }

    private void validateSegment(String path, int start, int length) {
        if (length == 1 && path.charAt(start) == '.') {
            throw new IllegalStateException("ZooKeeper path '" + path
                    + "' contains a relative segment");
        }
        if (length == 2 && path.charAt(start) == '.' && path.charAt(start + 1) == '.') {
            throw new IllegalStateException("ZooKeeper path '" + path
                    + "' contains a relative segment");
        }
    }

    @Override
    public int compareTo(ZookeeperPath other) {
        return value.compareTo(other.value);
    }

    @Override
    public String toString() {
        return value;
    }
}
