package io.github.dimkich.integration.testing.web.config;

import io.github.dimkich.integration.testing.storage.exclusion.FieldExclusionTree;
import lombok.experimental.UtilityClass;

/**
 * Applies compiled field-exclusion trees to payloads.
 */
@UtilityClass
public final class FieldExclusions {

    /**
     * Applies body exclusions to a payload. Primitive arrays, for example a binary response, are
     * skipped: they have no fields, and the exclusion tree cannot traverse them.
     *
     * @param tree excluded body fields
     * @param body payload to clean
     */
    public static void processBody(FieldExclusionTree tree, Object body) {
        if (body == null || body.getClass().isArray() && body.getClass().getComponentType().isPrimitive()) {
            return;
        }
        tree.process(body);
    }
}
