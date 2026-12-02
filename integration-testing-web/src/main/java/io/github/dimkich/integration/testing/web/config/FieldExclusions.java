package io.github.dimkich.integration.testing.web.config;

import io.github.dimkich.integration.testing.storage.exclusion.FieldExclusionTree;
import lombok.experimental.UtilityClass;

/**
 * Applies compiled field-exclusion trees to payloads.
 */
@UtilityClass
public final class FieldExclusions {

    /**
     * Applies body exclusions to a payload. A primitive array, for example a binary response, is
     * skipped by the tree: it has no fields.
     *
     * @param tree excluded body fields
     * @param body payload to clean, may be {@code null}
     */
    public static void processBody(FieldExclusionTree tree, Object body) {
        tree.process(body);
    }
}
