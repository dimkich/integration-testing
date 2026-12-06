package io.github.dimkich.integration.testing.s3.initialization;

import io.github.dimkich.integration.testing.s3.model.S3ObjectId;
import lombok.Getter;
import lombok.ToString;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Objects and buckets declared by {@link S3StorageInit} for one storage.
 * <p>
 * An empty set is an authoritative declaration of emptiness, not an absent declaration: merging
 * an empty set clears the accumulated objects and buckets of its storage. A non-empty set is
 * merged by bucket and object identity. A difference between two sets yields the buckets and
 * objects declared since the previous state, which is how a test part applies only its own
 * declarations.
 */
@Getter
@ToString
class S3SeedSet {

    /** Declared buckets, including empty groups; {@code null} means the connection default. */
    private final Set<String> buckets = new LinkedHashSet<>();

    /** Declared objects by identity, in declaration order. */
    private final Map<S3ObjectId, S3SeedObject> objects = new LinkedHashMap<>();

    /**
     * Creates a set from an init declaration in one pass: objects and buckets are added straight
     * from their bucket groups, so no intermediate maps are built.
     *
     * @param init init declaration
     * @return declared objects and buckets
     */
    static S3SeedSet of(S3StorageInit init) {
        S3SeedSet seeds = new S3SeedSet();
        if (init.getBuckets() != null) {
            for (S3SeedBucket bucket : init.getBuckets()) {
                seeds.buckets.add(bucket.getName());
                if (bucket.getObjects() == null) {
                    continue;
                }
                for (S3SeedObject object : bucket.getObjects()) {
                    seeds.objects.put(bucket.objectId(object), object);
                }
            }
        }
        return seeds;
    }

    /**
     * Creates an empty set that declares the storage empty.
     *
     * @return empty declared set
     */
    static S3SeedSet empty() {
        return new S3SeedSet();
    }

    /**
     * Merges another declaration into this set. An empty set replaces the accumulated objects and
     * buckets, because it declares the storage empty; a non-empty set overrides objects with the
     * same identity and adds its buckets.
     *
     * @param other declared set to merge
     * @return this set
     */
    S3SeedSet merge(S3SeedSet other) {
        if (other.buckets.isEmpty() && other.objects.isEmpty()) {
            buckets.clear();
            objects.clear();
            return this;
        }
        buckets.addAll(other.buckets);
        objects.putAll(other.objects);
        return this;
    }

    /**
     * Returns the buckets and objects declared since the previous state.
     *
     * @param previous previous declared set
     * @return changed or new buckets and objects
     */
    S3SeedSet difference(S3SeedSet previous) {
        S3SeedSet difference = new S3SeedSet();
        for (String bucket : buckets) {
            if (!previous.buckets.contains(bucket)) {
                difference.buckets.add(bucket);
            }
        }
        objects.forEach((id, object) -> {
            S3SeedObject previousObject = previous.objects.get(id);
            if (previousObject == object) {
                return;
            }
            if (false == object.equals(previousObject)) {
                difference.objects.put(id, object);
            }
        });
        return difference;
    }

    /**
     * Creates a copy for the state stack: the sets are copied, the declared objects are shared.
     *
     * @return copied set
     */
    S3SeedSet copy() {
        S3SeedSet copy = new S3SeedSet();
        copy.buckets.addAll(buckets);
        copy.objects.putAll(objects);
        return copy;
    }
}
