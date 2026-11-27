package io.github.dimkich.integration.testing.web;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class UrlHolder {
    private final String url;

    public boolean isConfigured() {
        return url != null && url.startsWith("http://localhost:");
    }
}
