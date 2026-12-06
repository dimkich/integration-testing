package io.github.dimkich.integration.testing.s3.storage;

import io.github.dimkich.integration.testing.s3.model.S3ObjectBody;
import io.github.dimkich.integration.testing.s3.model.S3ObjectEntry;
import io.github.dimkich.integration.testing.s3.model.S3ObjectId;
import io.github.dimkich.integration.testing.s3.model.S3ObjectMeta;
import io.github.dimkich.integration.testing.s3.registry.S3ObjectRegistry;
import io.github.dimkich.integration.testing.s3.util.S3Errors;
import io.github.dimkich.integration.testing.s3.util.S3Etags;
import io.minio.GetObjectArgs;
import io.minio.GetObjectResponse;
import io.minio.ListObjectsArgs;
import io.minio.MinioClient;
import io.minio.ObjectWriteResponse;
import io.minio.PutObjectArgs;
import io.minio.RemoveBucketArgs;
import io.minio.RemoveObjectsArgs;
import io.minio.Result;
import io.minio.errors.ErrorResponseException;
import io.minio.messages.DeleteError;
import io.minio.messages.DeleteObject;
import io.minio.messages.Item;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Stateless object repository of one S3 connection.
 * <p>
 * Object operations are delegated to {@link MinioClient}, content is encoded and decoded by
 * {@link S3ObjectRegistry}, so callers work with {@link S3ObjectEntry} and never see S3 request or
 * response types. The repository itself keeps no state: the current-state cache is owned by the
 * snapshot storage. Bucket discovery and creation belong to {@link S3BucketSet} and
 * {@link S3BucketCreator}.
 * <p>
 * A missing bucket is not an error for listing and removal: it is treated as an empty bucket,
 * because the test may delete a bucket or never create it before the first snapshot. A listing
 * also reports which buckets actually exist, so the snapshot can diff bucket existence.
 * <p>
 * The recursive listing requests MinIO object metadata in the same request. This exposes the
 * object content type without an additional {@code HEAD} or {@code GET} request.
 */
@Slf4j
@RequiredArgsConstructor
public class S3Repository {

    private static final int DELETE_BATCH = 1000;

    private static final String CONTENT_TYPE = "content-type";

    private final MinioClient client;
    private final S3ObjectRegistry objects;

    /**
     * Lists objects of several buckets and the existing bucket names.
     *
     * @param buckets bucket names
     * @return object metadata and existing buckets
     * @throws Exception when S3 fails
     */
    public S3Listing list(Collection<String> buckets) throws Exception {
        Map<S3ObjectId, S3ObjectMeta> objects = new LinkedHashMap<>();
        Set<String> existing = new LinkedHashSet<>();
        for (String bucket : buckets) {
            if (listInto(bucket, objects)) {
                existing.add(bucket);
            }
        }
        return new S3Listing(objects, existing);
    }

    /**
     * Lists objects of one bucket into the aggregate result and reports whether the bucket
     * exists. A missing bucket is treated as an empty bucket; objects already read before the
     * error are removed from the aggregate, so a bucket that disappeared during the listing does
     * not leave partial metadata behind.
     *
     * @param bucket bucket name
     * @param result object metadata of all listed buckets
     * @return {@code true} when the bucket exists
     * @throws Exception when S3 fails for another reason
     */
    private boolean listInto(String bucket, Map<S3ObjectId, S3ObjectMeta> result) throws Exception {
        int sizeBefore = result.size();
        try {
            for (Result<Item> resultItem : client.listObjects(
                    ListObjectsArgs.builder()
                            .bucket(bucket)
                            .recursive(true)
                            .includeUserMetadata(true)
                            .build())) {
                Item item = resultItem.get();
                if (!item.isDir()) {
                    result.put(new S3ObjectId(bucket, item.objectName()),
                            new S3ObjectMeta(item.size(), S3Etags.normalize(item.etag()),
                                    contentType(item.userMetadata())));
                }
            }
            return true;
        } catch (ErrorResponseException e) {
            if (!S3Errors.isNoSuchBucket(e)) {
                throw e;
            }
            if (result.size() > sizeBefore) {
                result.keySet().removeIf(id -> bucket.equals(id.bucket()));
            }
            log.debug("S3 bucket {} does not exist yet", bucket);
            return false;
        }
    }

    /**
     * Reads the object described by listing metadata and deserializes its content.
     *
     * @param id   object identity
     * @param meta object metadata from a listing
     * @return object with deserialized content
     * @throws Exception when S3 or the serde fails
     */
    public S3ObjectEntry load(S3ObjectId id, S3ObjectMeta meta) throws Exception {
        return toEntry(id, getContent(id, meta));
    }

    /**
     * Downloads the raw body of the object described by listing metadata.
     * <p>
     * The body is not deserialized: the background prefetcher only performs network I/O, and the
     * mirror turns the bytes into content on the test thread.
     *
     * @param id   object identity
     * @param meta object metadata from a listing
     * @return raw object body with the metadata returned by {@code GET}
     * @throws Exception when S3 fails
     */
    public S3ObjectBody getContent(S3ObjectId id, S3ObjectMeta meta) throws Exception {
        try (GetObjectResponse response = client.getObject(
                GetObjectArgs.builder().bucket(id.bucket()).object(id.key()).build())) {
            byte[] bytes = response.readAllBytes();
            String contentType = response.headers().get("Content-Type");
            if (contentType == null) {
                contentType = meta.contentType();
            }
            String etag = S3Etags.normalize(response.headers().get("ETag"));
            return new S3ObjectBody(bytes.length, etag == null ? meta.etag() : etag, contentType, bytes);
        }
    }

    /**
     * Deserializes a raw object body into a mirror entry using the content type of the body.
     *
     * @param id   object identity
     * @param body raw object body
     * @return object with deserialized content
     */
    public S3ObjectEntry toEntry(S3ObjectId id, S3ObjectBody body) {
        return toEntry(id, body, body.contentType());
    }

    /**
     * Deserializes a raw object body into a mirror entry using the authoritative content type.
     *
     * @param id          object identity
     * @param body        raw object body
     * @param contentType content type from the listing, may be {@code null}
     * @return object with deserialized content
     */
    public S3ObjectEntry toEntry(S3ObjectId id, S3ObjectBody body, String contentType) {
        String resolved = null == contentType ? body.contentType() : contentType;
        return new S3ObjectEntry(
                new S3ObjectMeta(body.size(), body.etag(), resolved),
                objects.read(id, resolved, body.bytes()));
    }

    /**
     * Uploads an object and returns its stored metadata.
     *
     * @param id          object identity
     * @param bytes       object body
     * @param contentType content type sent with the upload
     * @return metadata of the stored object
     * @throws Exception when S3 fails
     */
    public S3ObjectMeta put(S3ObjectId id, byte[] bytes, String contentType) throws Exception {
        try (ByteArrayInputStream inputStream = new ByteArrayInputStream(bytes)) {
            ObjectWriteResponse response = client.putObject(PutObjectArgs.builder()
                    .bucket(id.bucket())
                    .object(id.key())
                    .stream(inputStream, bytes.length, -1)
                    .contentType(contentType)
                    .build());
            String etag = S3Etags.normalize(response.etag());
            return new S3ObjectMeta(bytes.length, etag == null ? S3Etags.md5(bytes) : etag, contentType);
        }
    }

    /**
     * Deletes objects by key. A missing object is not an error; a missing bucket is ignored as
     * well. Any other per-object delete error fails the operation, because the caller would
     * otherwise record an object as deleted while it still exists.
     *
     * @param bucket bucket name
     * @param keys   object keys
     * @throws Exception when S3 fails
     */
    public void delete(String bucket, Collection<String> keys) throws Exception {
        List<String> failures = new ArrayList<>();
        List<DeleteObject> batch = new ArrayList<>(Math.min(DELETE_BATCH, keys.size()));
        try {
            for (String key : keys) {
                batch.add(new DeleteObject(key));
                if (batch.size() == DELETE_BATCH) {
                    deleteBatch(bucket, batch, failures);
                    batch.clear();
                }
            }
            if (false == batch.isEmpty()) {
                deleteBatch(bucket, batch, failures);
            }
        } catch (ErrorResponseException e) {
            if (false == S3Errors.isNoSuchBucket(e)) {
                throw e;
            }
            log.debug("S3 bucket {} does not exist during remove", bucket);
        }
        if (false == failures.isEmpty()) {
            throw new IllegalStateException("Cannot delete S3 objects from bucket '" + bucket + "': "
                    + String.join("; ", failures));
        }
    }

    private void deleteBatch(String bucket, List<DeleteObject> batch, List<String> failures)
            throws Exception {
        Iterable<Result<DeleteError>> results = client.removeObjects(
                RemoveObjectsArgs.builder().bucket(bucket).objects(batch).build());
        for (Result<DeleteError> result : results) {
            DeleteError error = result.get();
            if (null != error && false == S3Errors.isNoSuchKey(error)
                    && false == S3Errors.isNoSuchBucket(error)) {
                failures.add(error.objectName() + ": " + error.code() + " " + error.message());
            }
        }
    }

    /**
     * Removes an empty bucket. A missing bucket is ignored.
     *
     * @param bucket bucket name
     * @throws Exception when the bucket is not empty or S3 fails
     */
    public void removeBucket(String bucket) throws Exception {
        try {
            client.removeBucket(RemoveBucketArgs.builder().bucket(bucket).build());
        } catch (ErrorResponseException e) {
            if (!S3Errors.isNoSuchBucket(e)) {
                throw e;
            }
            log.debug("S3 bucket {} does not exist during removeBucket", bucket);
        }
    }

    private static String contentType(Map<String, String> metadata) {
        if (metadata == null) {
            return null;
        }
        String value = metadata.get(CONTENT_TYPE);
        if (value != null) {
            return value;
        }
        for (Map.Entry<String, String> entry : metadata.entrySet()) {
            if (CONTENT_TYPE.equalsIgnoreCase(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }
}
