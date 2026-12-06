package io.github.dimkich.integration.testing.s3;

import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.GetObjectResponse;
import io.minio.ListObjectsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveBucketArgs;
import io.minio.RemoveObjectArgs;
import io.minio.RemoveObjectsArgs;
import io.minio.Result;
import io.minio.messages.DeleteError;
import io.minio.messages.DeleteObject;
import io.minio.messages.Item;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * Small application facade used by the XML tests: the SUT side of the S3 integration.
 */
@RequiredArgsConstructor
public class S3TestFacade {

    private final MinioClient client;

    /**
     * Uploads a UTF-8 text object.
     *
     * @param bucket  bucket name
     * @param key     object key
     * @param content object body
     * @throws Exception when S3 fails
     */
    public void put(String bucket, String key, String content) throws Exception {
        put(bucket, key, content, "text/plain");
    }

    /**
     * Uploads an object with an explicit content type.
     *
     * @param bucket      bucket name
     * @param key         object key
     * @param content     object body
     * @param contentType content type
     * @throws Exception when S3 fails
     */
    public void put(String bucket, String key, String content, String contentType) throws Exception {
        put(bucket, key, content.getBytes(StandardCharsets.UTF_8), contentType);
    }

    /**
     * Uploads a text object encoded in an explicit charset.
     *
     * @param bucket      bucket name
     * @param key         object key
     * @param content     object body
     * @param contentType content type
     * @param charset     charset used to encode the body
     * @throws Exception when S3 fails
     */
    public void putCharset(String bucket, String key, String content, String contentType,
                           String charset) throws Exception {
        put(bucket, key, content.getBytes(Charset.forName(charset)), contentType);
    }

    /**
     * Uploads raw bytes with an explicit content type.
     *
     * @param bucket      bucket name
     * @param key         object key
     * @param content     object body
     * @param contentType content type
     * @throws Exception when S3 fails
     */
    public void putBytes(String bucket, String key, byte[] content, String contentType) throws Exception {
        put(bucket, key, content, contentType);
    }

    /**
     * Uploads raw bytes with {@code application/octet-stream}.
     *
     * @param bucket  bucket name
     * @param key     object key
     * @param content object body
     * @throws Exception when S3 fails
     */
    public void putBytes(String bucket, String key, byte[] content) throws Exception {
        putBytes(bucket, key, content, "application/octet-stream");
    }

    /**
     * Creates a bucket when it does not exist and uploads a UTF-8 text object into it.
     *
     * @param bucket  bucket name
     * @param key     object key
     * @param content object body
     * @throws Exception when S3 fails
     */
    public void putToNewBucket(String bucket, String key, String content) throws Exception {
        if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
            client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
        }
        put(bucket, key, content);
    }

    /**
     * Uploads a classpath resource with an explicit content type.
     *
     * @param bucket      bucket name
     * @param key         object key
     * @param resource    classpath resource with the object body
     * @param contentType content type
     * @throws Exception when S3 or the resource fails
     */
    public void putResource(String bucket, String key, String resource, String contentType) throws Exception {
        try (InputStream inputStream = new ClassPathResource(resource).getInputStream()) {
            put(bucket, key, inputStream.readAllBytes(), contentType);
        }
    }

    /**
     * Uploads a classpath resource with a generic binary content type, so the object format has
     * to be resolved from the key extension.
     *
     * @param bucket   bucket name
     * @param key      object key
     * @param resource classpath resource with the object body
     * @throws Exception when S3 or the resource fails
     */
    public void putResource(String bucket, String key, String resource) throws Exception {
        putResource(bucket, key, resource, "application/octet-stream");
    }

    /**
     * Reads an object, replaces the first occurrence of a token and writes the body back with the
     * same content type.
     *
     * @param bucket bucket name
     * @param key    object key
     * @param from   token to replace
     * @param to     replacement
     * @throws Exception when S3 fails
     */
    public void replace(String bucket, String key, String from, String to) throws Exception {
        byte[] bytes;
        String contentType;
        try (GetObjectResponse response = client.getObject(
                GetObjectArgs.builder().bucket(bucket).object(key).build())) {
            bytes = response.readAllBytes();
            contentType = response.headers().get("Content-Type");
        }
        String body = new String(bytes, StandardCharsets.UTF_8);
        if (!body.contains(from)) {
            throw new IllegalArgumentException(
                    "Object " + bucket + "/" + key + " does not contain " + from);
        }
        put(bucket, key, body.replace(from, to).getBytes(StandardCharsets.UTF_8), contentType);
    }

    /**
     * Reads a UTF-8 text object.
     *
     * @param bucket bucket name
     * @param key    object key
     * @return object body
     * @throws Exception when S3 fails
     */
    public String get(String bucket, String key) throws Exception {
        try (GetObjectResponse response = client.getObject(
                GetObjectArgs.builder().bucket(bucket).object(key).build())) {
            return new String(response.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /**
     * Returns whether a UTF-8 text object contains the given token.
     *
     * @param bucket bucket name
     * @param key    object key
     * @param token  text to find
     * @return {@code true} when the object body contains the token
     * @throws Exception when S3 fails
     */
    public boolean contains(String bucket, String key, String token) throws Exception {
        return get(bucket, key).contains(token);
    }

    /**
     * Reads a text object encoded in an explicit charset.
     *
     * @param bucket  bucket name
     * @param key     object key
     * @param charset charset used to decode the object body
     * @return object body
     * @throws Exception when S3 fails
     */
    public String getCharset(String bucket, String key, String charset) throws Exception {
        try (GetObjectResponse response = client.getObject(
                GetObjectArgs.builder().bucket(bucket).object(key).build())) {
            return new String(response.readAllBytes(), Charset.forName(charset));
        }
    }

    /**
     * Reads an object body as lowercase hex, without applying any serde.
     *
     * @param bucket bucket name
     * @param key    object key
     * @return hex-encoded body
     * @throws Exception when S3 fails
     */
    public String getHex(String bucket, String key) throws Exception {
        try (GetObjectResponse response = client.getObject(
                GetObjectArgs.builder().bucket(bucket).object(key).build())) {
            return HexFormat.of().formatHex(response.readAllBytes());
        }
    }

    /**
     * Returns an object's content type as S3 reports it.
     *
     * @param bucket bucket name
     * @param key    object key
     * @return content type header, may be {@code null}
     * @throws Exception when S3 fails
     */
    public String contentType(String bucket, String key) throws Exception {
        try (GetObjectResponse response = client.getObject(
                GetObjectArgs.builder().bucket(bucket).object(key).build())) {
            return response.headers().get("Content-Type");
        }
    }

    /**
     * Returns whether a bucket exists.
     *
     * @param bucket bucket name
     * @return {@code true} when the bucket exists
     * @throws Exception when S3 fails
     */
    public boolean bucketExists(String bucket) throws Exception {
        return client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
    }

    /**
     * Creates an empty bucket.
     *
     * @param bucket bucket name
     * @throws Exception when S3 fails
     */
    public void createBucket(String bucket) throws Exception {
        client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
    }

    /**
     * Lists object keys under a prefix.
     *
     * @param bucket bucket name
     * @param prefix key prefix
     * @return object keys
     * @throws Exception when S3 fails
     */
    public List<String> list(String bucket, String prefix) throws Exception {
        List<String> keys = new ArrayList<>();
        for (Result<Item> result : client.listObjects(ListObjectsArgs.builder()
                .bucket(bucket).prefix(prefix).recursive(true).build())) {
            Item item = result.get();
            if (!item.isDir()) {
                keys.add(item.objectName());
            }
        }
        return keys;
    }

    /**
     * Deletes an object.
     *
     * @param bucket bucket name
     * @param key    object key
     * @throws Exception when S3 fails
     */
    public void remove(String bucket, String key) throws Exception {
        client.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(key).build());
    }

    /**
     * Deletes a bucket with all its objects. S3 refuses to delete a non-empty bucket, so the
     * objects are removed first.
     *
     * @param bucket bucket name
     * @throws Exception when S3 fails
     */
    public void removeBucket(String bucket) throws Exception {
        List<DeleteObject> objects = new ArrayList<>();
        for (Result<Item> result : client.listObjects(ListObjectsArgs.builder()
                .bucket(bucket).recursive(true).build())) {
            Item item = result.get();
            if (!item.isDir()) {
                objects.add(new DeleteObject(item.objectName()));
            }
        }
        if (!objects.isEmpty()) {
            for (Result<DeleteError> result : client.removeObjects(RemoveObjectsArgs.builder()
                    .bucket(bucket).objects(objects).build())) {
                result.get();
            }
        }
        client.removeBucket(RemoveBucketArgs.builder().bucket(bucket).build());
    }

    private void put(String bucket, String key, byte[] bytes, String contentType) throws Exception {
        try (ByteArrayInputStream inputStream = new ByteArrayInputStream(bytes)) {
            PutObjectArgs.Builder builder = PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(key)
                    .stream(inputStream, bytes.length, -1);
            if (contentType != null && !contentType.isEmpty()) {
                builder.contentType(contentType);
            }
            client.putObject(builder.build());
        }
    }
}
