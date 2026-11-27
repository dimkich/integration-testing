package io.github.dimkich.integration.testing.web.dispatch;

import java.util.List;
import java.util.Map;

/**
 * Compares configured multi-value parameters with the actual request ones. The actual side is
 * described by a lookup so that query parameters, headers and any other multi-value source share
 * one comparison algorithm.
 */
public class MultiValueMatcher {

    /**
     * Checks that every configured value is present among the actual values of the same name.
     *
     * @param expected configured values, or {@code null}/empty to accept anything
     * @param actual   lookup of the actual values by name
     * @return {@code true} when all configured values are present
     */
    public boolean matches(Map<String, List<String>> expected, Values actual) {
        if (expected == null || expected.isEmpty()) {
            return true;
        }
        for (Map.Entry<String, List<String>> entry : expected.entrySet()) {
            List<String> actualValues = actual.values(entry.getKey());
            if (actualValues == null || !containsAll(actualValues, entry.getValue())) {
                return false;
            }
        }
        return true;
    }

    private boolean containsAll(List<String> actualValues, List<String> expectedValues) {
        for (String expectedValue : expectedValues) {
            if (!actualValues.contains(expectedValue)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Lookup of multi-value parameters by name.
     */
    @FunctionalInterface
    public interface Values {

        /**
         * Returns all actual values of the given parameter.
         *
         * @param name parameter name
         * @return actual values, or {@code null} when the parameter is absent
         */
        List<String> values(String name);
    }
}
