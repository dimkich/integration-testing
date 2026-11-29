package io.github.dimkich.integration.testing.web.miniapp;

import io.github.dimkich.integration.testing.web.dto.ChargeResponse;
import io.github.dimkich.integration.testing.web.openapi.SpringErrorDto;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Controller of the mini web application. It returns real HTTP responses, including
 * {@link SpringErrorDto} bodies, so the tests cover Spring MVC request dispatch as well
 * as the OpenAPI proxy error handling.
 */
@RestController
@RequestMapping("/mini")
public class MiniController {
    // A fixed JSON string keeps the property order and the content length identical on Jackson 2
    // and Jackson 3: the tests assert the raw error message and the response headers.
    private static final String ERROR_JSON = "{\"status\":400,\"error\":\"Bad Request\","
            + "\"message\":\"Validation failed\",\"errors\":[{\"codes\":[\"Positive\"],"
            + "\"arguments\":null,\"defaultMessage\":\"must be positive\",\"objectName\":\"charge\","
            + "\"field\":\"amount\",\"rejectedValue\":\"abc\",\"bindingFailure\":false,"
            + "\"code\":\"Positive\"}],\"path\":\"/mini/charge/bad\"}";
    private static final int ERROR_LENGTH = ERROR_JSON.getBytes(StandardCharsets.UTF_8).length;

    /**
     * Returns a charge or a {@link SpringErrorDto} with a validation error.
     *
     * @param id charge identifier, {@code bad} produces the error response
     * @return charge or error body
     */
    @GetMapping("/charge/{id}")
    public ResponseEntity<?> getCharge(@PathVariable String id) {
        if ("bad".equals(id)) {
            return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON)
                    .contentLength(ERROR_LENGTH).body(ERROR_JSON);
        }
        return ResponseEntity.ok(new ChargeResponse("tx-" + id, "SUCCESS"));
    }

    /**
     * Echoes the request body.
     *
     * @param body request body
     * @return the same body
     */
    @PostMapping("/echo")
    public ResponseEntity<String> echo(@RequestBody String body) {
        return ResponseEntity.ok(body);
    }

    /**
     * Accepts a multipart file and returns its name and size.
     *
     * @param file uploaded file
     * @return file name and size
     */
    @PostMapping("/upload")
    public ResponseEntity<String> upload(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(file.getOriginalFilename() + ":" + file.getSize());
    }

    /**
     * Echoes a form parameter.
     *
     * @param value form parameter
     * @return prefixed parameter
     */
    @PostMapping("/form")
    public ResponseEntity<String> form(@RequestParam("value") String value) {
        return ResponseEntity.ok("form:" + value);
    }

    /**
     * Returns a response with a transient header and a body field that the test excludes from
     * comparison.
     *
     * @return response with a header and a body field to exclude
     */
    @GetMapping("/excluded")
    @SuppressWarnings("UastIncorrectHttpHeaderInspection")
    public ResponseEntity<Map<String, String>> excluded() {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("kept", "value");
        body.put("excluded", "secret");
        return ResponseEntity.ok()
                .header("X-Transient", "secret")
                .header("X-Trace-Token", "trace-1")
                .body(body);
    }

    /**
     * Echoes a PATCH body, so tests prove that the request factory supports PATCH.
     *
     * @param body request body
     * @return prefixed body
     */
    @PatchMapping("/patch")
    public ResponseEntity<String> patch(@RequestBody String body) {
        return ResponseEntity.ok("patched:" + body);
    }

    /**
     * Returns the session cookie or {@code none}. It proves that cookies stored by the client are
     * sent with the next request and can be cleared.
     *
     * @param session session cookie
     * @return cookie value or {@code none}
     */
    @GetMapping("/whoami")
    public ResponseEntity<String> whoami(@CookieValue(name = "session", required = false) String session) {
        return ResponseEntity.ok(session == null ? "none" : session);
    }

    /**
     * Returns a list of strings.
     *
     * @return response body
     */
    @GetMapping("/list")
    public ResponseEntity<List<String>> list() {
        return ResponseEntity.ok(List.of("alpha", "beta"));
    }

    /**
     * Returns a server error.
     *
     * @return error response
     */
    @GetMapping("/fail")
    public ResponseEntity<String> fail() {
        return ResponseEntity.internalServerError().body("boom");
    }

    /**
     * Returns a bad request with a response header excluded by the test configuration.
     *
     * @return error response
     */
    @GetMapping("/excluded-error")
    @SuppressWarnings("UastIncorrectHttpHeaderInspection")
    public ResponseEntity<String> excludedError() {
        return ResponseEntity.badRequest().header("X-Transient", "secret").body("invalid");
    }

    /**
     * Returns a bad request with a repeated response header.
     *
     * @return error response
     */
    @GetMapping("/multi-header")
    public ResponseEntity<String> multiHeader() {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.WARNING, "299 a");
        headers.add(HttpHeaders.WARNING, "299 b");
        return new ResponseEntity<>("invalid", headers, HttpStatus.BAD_REQUEST);
    }

    /**
     * Echoes the bearer token set by the client customizer.
     *
     * @param authorization authorization header
     * @return token value or {@code none}
     */
    @GetMapping("/header")
    public ResponseEntity<String> header(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        return ResponseEntity.ok(authorization == null ? "none" : authorization.replace("Bearer ", ""));
    }

    /**
     * Echoes the header set by the short customizer factory.
     *
     * @param factory factory header value
     * @return header value or {@code none}
     */
    @GetMapping("/header-factory")
    @SuppressWarnings("UastIncorrectHttpHeaderInspection")
    public ResponseEntity<String> headerFactory(
            @RequestHeader(name = "X-Factory", required = false) String factory) {
        return ResponseEntity.ok(factory == null ? "none" : factory);
    }

    /**
     * Echoes the header added by a {@code RestTemplateCustomizer}.
     *
     * @param restTemplate rest template header value
     * @return header value or {@code none}
     */
    @GetMapping("/rest-template-header")
    @SuppressWarnings("UastIncorrectHttpHeaderInspection")
    public ResponseEntity<String> restTemplateHeader(
            @RequestHeader(name = "X-Rest-Template", required = false) String restTemplate) {
        return ResponseEntity.ok(restTemplate == null ? "none" : restTemplate);
    }

    /**
     * Returns the length of the binary request body.
     *
     * @param body request body
     * @return body length
     */
    @PostMapping("/bytes")
    public ResponseEntity<String> bytes(@RequestBody byte[] body) {
        return ResponseEntity.ok(String.valueOf(body.length));
    }

    /**
     * Returns an empty response.
     *
     * @return response without body
     */
    @GetMapping("/no-content")
    public ResponseEntity<Void> noContent() {
        return ResponseEntity.noContent().build();
    }

    /**
     * Returns the path variable.
     *
     * @param id identifier
     * @return prefixed identifier
     */
    @GetMapping("/plain/{id}")
    public ResponseEntity<String> plain(@PathVariable String id) {
        return ResponseEntity.ok("id-" + id);
    }

    /**
     * Returns a body with a content type that no configured response converter supports.
     *
     * @return CSV response
     */
    @GetMapping(value = "/csv", produces = "text/csv")
    public ResponseEntity<String> csv() {
        return ResponseEntity.ok("a,b");
    }

    /**
     * Returns a response with the requested status code. The endpoint is used for status codes
     * that are not present in {@link org.springframework.http.HttpStatus}.
     *
     * @param code status code
     * @return response with the status code
     */
    @GetMapping("/status/{code}")
    public ResponseEntity<String> status(@PathVariable int code) {
        return ResponseEntity.status(code).body("status");
    }
}
