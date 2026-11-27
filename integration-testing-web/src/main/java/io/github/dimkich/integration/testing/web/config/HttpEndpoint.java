package io.github.dimkich.integration.testing.web.config;

import io.github.dimkich.integration.testing.serde.StandardSerdeProperties;

/**
 * Resolved configuration of one HTTP endpoint for a concrete request method.
 * <p>
 * The value object groups everything a request handler needs from the endpoint index, so callers
 * do not repeat the lookup and do not reach through the server context.
 *
 * @param request        request serde configuration, may be {@code null}
 * @param response       response serde configuration, may be {@code null}
 * @param excludedFields fields excluded from comparison, may be {@code null}
 */
public record HttpEndpoint(StandardSerdeProperties request, StandardSerdeProperties response,
                           ExcludedFieldsProperties excludedFields) {
}
