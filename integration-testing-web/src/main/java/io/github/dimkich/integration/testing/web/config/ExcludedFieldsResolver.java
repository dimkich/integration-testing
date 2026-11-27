package io.github.dimkich.integration.testing.web.config;

import io.github.dimkich.integration.testing.storage.exclusion.FieldExclusionProcessor;
import io.github.dimkich.integration.testing.storage.exclusion.FieldExclusionTree;
import lombok.RequiredArgsConstructor;

import java.util.Set;

/**
 * Compiles the configured header names and body paths into field-exclusion trees. Header names and
 * body paths are compiled separately, because they are applied to different objects: response
 * headers and the response body.
 */
@RequiredArgsConstructor
public class ExcludedFieldsResolver {
    private final FieldExclusionProcessor processor;

    /**
     * Compiles header names into a tree over the header map.
     *
     * @param properties excluded fields, may be {@code null}
     * @return tree over header names
     */
    public FieldExclusionTree headerTree(ExcludedFieldsProperties properties) {
        return processor.compile(headerNames(properties));
    }

    /**
     * Compiles body field paths into a tree over the response body.
     *
     * @param properties excluded fields, may be {@code null}
     * @return tree over body fields
     */
    public FieldExclusionTree bodyTree(ExcludedFieldsProperties properties) {
        Set<String> body = properties == null ? null : properties.getBody();
        return processor.compile(body);
    }

    private Set<String> headerNames(ExcludedFieldsProperties properties) {
        Set<String> headers = properties == null ? null : properties.getHeaders();
        return headers == null ? Set.of() : headers;
    }
}
