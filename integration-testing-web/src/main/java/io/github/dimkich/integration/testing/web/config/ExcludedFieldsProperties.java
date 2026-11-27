package io.github.dimkich.integration.testing.web.config;

import lombok.Data;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Fields excluded from comparison of web responses and mock requests. Header names are matched
 * case-insensitively; body paths are dot-separated field paths of the serialized body.
 * <p>
 * Values are inherited from the web level to a server, then to an HTTP endpoint and its method
 * override; sets are merged by union.
 */
@Data
public class ExcludedFieldsProperties {
    private Set<String> headers = new LinkedHashSet<>();
    private Set<String> body = new LinkedHashSet<>();
}
