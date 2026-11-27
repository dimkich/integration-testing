package io.github.dimkich.integration.testing.web.miniapp;

import io.github.dimkich.integration.testing.web.dto.ChargeResponse;
import lombok.Setter;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * Client of the mini application, shaped like an OpenAPI generated {@code ApiClient}:
 * it is constructed with a {@link RestTemplate} and receives the base path through a
 * bean property.
 */
public class MiniApiClient {
    private final RestTemplate restTemplate;
    @Setter
    private String basePath = "";

    /**
     * Creates the client.
     *
     * @param restTemplate template used for HTTP calls
     */
    public MiniApiClient(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    /**
     * Calls the charge endpoint and keeps the HTTP response.
     *
     * @param id charge identifier
     * @return HTTP response
     */
    public ResponseEntity<ChargeResponse> getCharge(String id) {
        return restTemplate.exchange(basePath + "/mini/charge/" + id, HttpMethod.GET, jsonEntity(),
                ChargeResponse.class);
    }

    /**
     * Calls the charge endpoint and returns the body only.
     *
     * @param id charge identifier
     * @return charge body
     */
    public ChargeResponse getChargePlain(String id) {
        return restTemplate.exchange(basePath + "/mini/charge/" + id, HttpMethod.GET, jsonEntity(),
                ChargeResponse.class).getBody();
    }

    /**
     * Uploads a file through a multipart request.
     *
     * @param content file content
     * @return file name and size returned by the controller
     */
    public String upload(String content) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new ByteArrayResource(content.getBytes(StandardCharsets.UTF_8)) {
            @Override
            public String getFilename() {
                return "file.txt";
            }
        });
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        return restTemplate.postForObject(basePath + "/mini/upload", new HttpEntity<>(body, headers), String.class);
    }

    /**
     * Reads a response whose body contains a field excluded by the test configuration.
     *
     * @return response after field exclusion
     */
    public ResponseEntity<Map<String, String>> getExcluded() {
        return restTemplate.exchange(basePath + "/mini/excluded", HttpMethod.GET, jsonEntity(),
                new ParameterizedTypeReference<>() {
                });
    }

    private HttpEntity<Void> jsonEntity() {
        HttpHeaders headers = new HttpHeaders();
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        return new HttpEntity<>(headers);
    }
}
