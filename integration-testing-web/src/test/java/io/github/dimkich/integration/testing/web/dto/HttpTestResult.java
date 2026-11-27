package io.github.dimkich.integration.testing.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class HttpTestResult {
    private int status;

    private String body;

    public HttpTestResult(int status, String body) {
        this.status = status;
        this.body = body;
    }
}
