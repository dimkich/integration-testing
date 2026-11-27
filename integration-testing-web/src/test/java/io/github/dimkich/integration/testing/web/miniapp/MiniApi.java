package io.github.dimkich.integration.testing.web.miniapp;

import io.github.dimkich.integration.testing.web.dto.ChargeResponse;
import org.springframework.http.ResponseEntity;

import java.util.Map;

/**
 * API facade of the mini application. The test declares it in
 * {@code @EnableTestWeb.OpenApi}, so the resulting bean is wrapped by
 * {@code ApiFactory} and exercises the HTTP client error interceptor.
 */
public class MiniApi {
    private final MiniApiClient apiClient;

    /**
     * Creates the facade.
     *
     * @param apiClient HTTP client
     */
    public MiniApi(MiniApiClient apiClient) {
        this.apiClient = apiClient;
    }

    /**
     * Returns the charge with the HTTP response.
     *
     * @param id charge identifier
     * @return HTTP response
     */
    public ResponseEntity<ChargeResponse> getCharge(String id) {
        return apiClient.getCharge(id);
    }

    /**
     * Returns the charge body only. On an HTTP error the exception is rethrown.
     *
     * @param id charge identifier
     * @return charge body
     */
    public ChargeResponse getChargePlain(String id) {
        return apiClient.getChargePlain(id);
    }

    /**
     * Uploads a file through a multipart request.
     *
     * @param content file content
     * @return file name and size returned by the controller
     */
    public String upload(String content) {
        return apiClient.upload(content);
    }

    /**
     * Returns a response whose body contains a field excluded by the test configuration.
     *
     * @return response after field exclusion
     */
    public ResponseEntity<Map<String, String>> getExcluded() {
        return apiClient.getExcluded();
    }
}
