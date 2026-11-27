package io.github.dimkich.integration.testing.web.config;

import io.github.dimkich.integration.testing.storage.exclusion.FieldExclusionTree;

/**
 * Field-exclusion trees shared by test HTTP clients and {@code RestTemplate} beans. Both apply
 * the same {@code integration.testing.web.excluded-fields} configuration to responses, so the
 * trees are compiled once and reused.
 */
public class WebExclusions {
    private final FieldExclusionTree headerTree;
    private final FieldExclusionTree bodyTree;

    /**
     * Compiles the configured exclusions.
     *
     * @param resolver      compiler of exclusion trees
     * @param configuration normalized web configuration
     */
    public WebExclusions(ExcludedFieldsResolver resolver, WebConfiguration configuration) {
        ExcludedFieldsProperties properties = configuration.excludedFields();
        this.headerTree = resolver.headerTree(properties);
        this.bodyTree = resolver.bodyTree(properties);
    }

    /**
     * Returns the tree of header names excluded from responses.
     *
     * @return tree over response headers
     */
    public FieldExclusionTree headerTree() {
        return headerTree;
    }

    /**
     * Returns the tree of body field paths excluded from responses.
     *
     * @return tree over the response body
     */
    public FieldExclusionTree bodyTree() {
        return bodyTree;
    }
}
