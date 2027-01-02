package io.github.dimkich.integration.testing.format.xml.tnode;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

final class Namespace {
    private static final Map<String, Namespace> CACHE = new ConcurrentHashMap<>();
    static final Namespace NO_NAMESPACE = get("", "");
    static final Namespace XML_NAMESPACE = get("xml", "http://www.w3.org/XML/1998/namespace");

    private final String prefix;
    private final String uri;

    private Namespace(String prefix, String uri) {
        this.prefix = prefix;
        this.uri = uri;
    }

    static Namespace get(String prefix, String uri) {
        String normalizedPrefix = prefix == null ? "" : prefix;
        String normalizedUri = uri == null ? "" : uri;
        return CACHE.computeIfAbsent(normalizedPrefix + '\u0000' + normalizedUri,
                key -> new Namespace(normalizedPrefix, normalizedUri));
    }

    String getPrefix() {
        return prefix;
    }

    String getURI() {
        return uri;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if (!(object instanceof Namespace that)) {
            return false;
        }
        return prefix.equals(that.prefix) && uri.equals(that.uri);
    }

    @Override
    public int hashCode() {
        return Objects.hash(prefix, uri);
    }

    @Override
    public String toString() {
        return "Namespace [prefix: \"" + prefix + "\" uri: \"" + uri + "\"]";
    }
}
