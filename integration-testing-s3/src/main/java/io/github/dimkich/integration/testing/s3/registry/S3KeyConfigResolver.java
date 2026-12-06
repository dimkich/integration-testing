package io.github.dimkich.integration.testing.s3.registry;

import io.github.dimkich.integration.testing.s3.config.connection.S3ConnectionProperties;
import io.github.dimkich.integration.testing.s3.config.connection.S3KeyProperties;
import io.github.dimkich.integration.testing.util.PrefixTrie;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;

import java.util.Map;

/**
 * Resolves the key pattern of an object.
 * <p>
 * A bucket-qualified pattern is looked up as a prefix of {@code bucket/key} and takes precedence
 * over a bare pattern matched against the key alone; within each kind the longest prefix wins.
 * When no pattern matches, the connection defaults are used.
 */
@RequiredArgsConstructor
public class S3KeyConfigResolver {

    private final S3ConnectionProperties connection;
    private final PrefixTrie<S3KeyConfig> patterns = new PrefixTrie<>();

    private S3KeyConfig defaultConfig;

    /**
     * Prepares the pattern trie and the connection defaults from the connection settings.
     */
    @PostConstruct
    void init() {
        this.defaultConfig = new S3KeyConfig(0, connection.getContent(), connection.getExcludedFields());
        int configId = 1;
        for (Map.Entry<String, S3KeyProperties> entry : connection.getKeys().entrySet()) {
            S3KeyProperties properties = entry.getValue();
            patterns.insert(entry.getKey(),
                    new S3KeyConfig(configId++, properties, properties.getExcludedFields()));
        }
    }

    /**
     * Resolves the configuration of an object.
     *
     * @param bucket bucket name
     * @param key    object key
     * @return matched key configuration, or the connection defaults
     */
    S3KeyConfig resolve(String bucket, String key) {
        String bucketPrefix = bucket + "/";
        S3KeyConfig scoped = patterns.findLongest(bucketPrefix + key, bucketPrefix.length());
        if (null != scoped) {
            return scoped;
        }
        S3KeyConfig bare = patterns.findLongest(key);
        return null == bare ? defaultConfig : bare;
    }
}
