package io.github.dimkich.integration.testing.s3.util;

import io.minio.errors.ErrorResponseException;
import io.minio.errors.ServerException;
import io.minio.messages.ErrorResponse;
import lombok.experimental.UtilityClass;

/**
 * Classification of S3 errors that the module handles instead of propagating.
 */
@UtilityClass
public class S3Errors {

    private static final int SERVER_NOT_READY_STATUS = 503;
    private static final String NO_SUCH_BUCKET = "NoSuchBucket";
    private static final String NO_SUCH_KEY = "NoSuchKey";
    private static final String BUCKET_ALREADY_OWNED_BY_YOU = "BucketAlreadyOwnedByYou";
    private static final String MINIO_SERVER_NOT_INITIALIZED = "XMinioServerNotInitialized";
    private static final String SERVER_NOT_INITIALIZED = "ServerNotInitialized";

    /**
     * Returns whether the error means that the bucket does not exist.
     *
     * @param exception error returned by S3
     * @return {@code true} for {@code NoSuchBucket}
     */
    public static boolean isNoSuchBucket(ErrorResponseException exception) {
        return isNoSuchBucket(exception.errorResponse());
    }

    /**
     * Returns whether the error response means that the bucket does not exist.
     *
     * @param response error response, may be {@code null}
     * @return {@code true} for {@code NoSuchBucket}
     */
    public static boolean isNoSuchBucket(ErrorResponse response) {
        return response != null && NO_SUCH_BUCKET.equals(response.code());
    }

    /**
     * Returns whether the error means that the bucket already exists in the account. A create
     * request for a bucket that appeared after the listing is therefore not a failure.
     *
     * @param exception error returned by S3
     * @return {@code true} for {@code BucketAlreadyOwnedByYou}
     */
    public static boolean isBucketAlreadyOwnedByYou(ErrorResponseException exception) {
        ErrorResponse response = exception.errorResponse();
        return response != null && BUCKET_ALREADY_OWNED_BY_YOU.equals(response.code());
    }

    /**
     * Returns whether the error response means that the object did not exist when it was deleted.
     * S3 delete is idempotent, so such an error is not a failure of the operation.
     *
     * @param response error response, may be {@code null}
     * @return {@code true} for {@code NoSuchKey}
     */
    public static boolean isNoSuchKey(ErrorResponse response) {
        return response != null && NO_SUCH_KEY.equals(response.code());
    }

    /**
     * Returns whether the error means that the MinIO server is still starting and the operation
     * can be retried.
     *
     * @param exception error returned by S3
     * @return {@code true} for a 503 or a server-not-initialized response
     */
    public static boolean isServerStarting(Exception exception) {
        if (exception instanceof ServerException serverException) {
            return serverException.statusCode() == SERVER_NOT_READY_STATUS;
        }
        if (exception instanceof ErrorResponseException errorResponseException) {
            ErrorResponse response = errorResponseException.errorResponse();
            return response != null && (MINIO_SERVER_NOT_INITIALIZED.equals(response.code())
                    || SERVER_NOT_INITIALIZED.equals(response.code()));
        }
        return false;
    }
}
