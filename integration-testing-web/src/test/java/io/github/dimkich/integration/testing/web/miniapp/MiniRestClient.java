package io.github.dimkich.integration.testing.web.miniapp;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.RequestEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * Client backed by the {@code @EnableTestWeb.RestTemplate} bean. It sends plain and multipart
 * requests through the mock MVC request factory.
 */
public class MiniRestClient {
    private final RestTemplate restTemplate;

    /**
     * Creates the client.
     *
     * @param restTemplate test rest template
     */
    public MiniRestClient(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    /**
     * Sends a request described by a {@link RequestEntity}.
     *
     * @param request request to send
     * @return response
     */
    public ResponseEntity<String> exchange(RequestEntity<String> request) {
        return restTemplate.exchange(request, String.class);
    }

    /**
     * Returns an {@link HttpEntity} to exercise its serialization.
     *
     * @return entity with a header and a body
     */
    public HttpEntity<String> httpEntity() {
        HttpHeaders headers = new HttpHeaders();
        headers.add("Accept-Language", "en");
        return new HttpEntity<>("payload", headers);
    }

    /**
     * Uploads a file through a multipart request.
     *
     * @param content file content
     * @return file name and size returned by the controller
     */
    public ResponseEntity<String> upload(String content) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new ByteArrayResource(content.getBytes(StandardCharsets.UTF_8)) {
            @Override
            public String getFilename() {
                return "file.txt";
            }
        });
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        return restTemplate.postForEntity("/mini/upload", new HttpEntity<>(body, headers), String.class);
    }

    /**
     * Sends a PATCH request, which the default {@code SimpleClientHttpRequestFactory} cannot do.
     *
     * @param payload request body
     * @return patched body
     */
    public ResponseEntity<String> patch(String payload) {
        return restTemplate.exchange("/mini/patch", HttpMethod.PATCH, new HttpEntity<>(payload), String.class);
    }

    /**
     * Reads the header added by a {@code RestTemplateCustomizer}.
     *
     * @return header value or {@code none}
     */
    public String restTemplateHeader() {
        return restTemplate.getForObject("/mini/rest-template-header", String.class);
    }

    /**
     * Sends a request that ends with an HTTP client error.
     */
    public void badRequest() {
        HttpHeaders headers = new HttpHeaders();
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        restTemplate.exchange("/mini/charge/bad", HttpMethod.GET, new HttpEntity<>(headers), String.class);
    }

    /**
     * Sends a request that ends with an HTTP client error and a repeated response header.
     */
    public void multiHeaderError() {
        restTemplate.getForEntity("/mini/multi-header", String.class);
    }

    /**
     * Sends a request that ends with an HTTP client error and carries a response header excluded
     * by the test configuration.
     */
    public void excludedError() {
        restTemplate.getForEntity("/mini/excluded-error", String.class);
    }

    /**
     * Reads a response whose body contains a field excluded by the test configuration.
     *
     * @return response after field exclusion
     */
    public ResponseEntity<Map<String, String>> excluded() {
        HttpHeaders headers = new HttpHeaders();
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        return restTemplate.exchange("/mini/excluded", HttpMethod.GET, new HttpEntity<>(headers),
                new ParameterizedTypeReference<>() {
                });
    }
}
