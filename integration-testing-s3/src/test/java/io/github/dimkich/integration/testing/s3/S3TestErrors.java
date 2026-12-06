package io.github.dimkich.integration.testing.s3;

import io.minio.errors.ErrorResponseException;
import io.minio.errors.ServerException;
import io.minio.messages.ErrorResponse;
import lombok.experimental.UtilityClass;

import java.io.Serial;

/**
 * S3 errors used by stubs to simulate MinIO failures in integration tests.
 * <p>
 * MinIO exceptions have no Jackson-friendly constructors, so a {@code <result>} declared in XML
 * cannot instantiate them directly. Every class here has a public no-argument constructor and is
 * registered as a subtype in the S3 test setup module.
 */
@UtilityClass
public class S3TestErrors {

    /** MinIO is starting and answers with HTTP 503. */
    public static class ServerUnavailableException extends ServerException {
        @Serial
        private static final long serialVersionUID = 1L;

        public ServerUnavailableException() {
            super("S3 server is not ready", 503, "");
        }
    }

    /** MinIO reports its legacy not-initialized error code. */
    public static class MinioNotInitializedException extends ErrorResponseException {
        @Serial
        private static final long serialVersionUID = 1L;

        public MinioNotInitializedException() {
            super(new CodeErrorResponse("XMinioServerNotInitialized"), null, "");
        }
    }

    /** S3 reports the standard not-initialized error code. */
    public static class ServerNotInitializedException extends ErrorResponseException {
        @Serial
        private static final long serialVersionUID = 1L;

        public ServerNotInitializedException() {
            super(new CodeErrorResponse("ServerNotInitialized"), null, "");
        }
    }

    /** S3 reports that the bucket does not exist. */
    public static class NoSuchBucketException extends ErrorResponseException {
        @Serial
        private static final long serialVersionUID = 1L;

        public NoSuchBucketException() {
            super(new CodeErrorResponse("NoSuchBucket"), null, "");
        }
    }

    /** Error response with a predefined S3 error code. */
    private static final class CodeErrorResponse extends ErrorResponse {
        @Serial
        private static final long serialVersionUID = 1L;

        private final String code;

        private CodeErrorResponse(String code) {
            this.code = code;
        }

        @Override
        public String code() {
            return code;
        }
    }
}
