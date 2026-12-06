package io.github.dimkich.integration.testing.s3.model;

import io.github.dimkich.integration.testing.storage.diff.model.DiffAttributes;
import io.github.dimkich.integration.testing.storage.diff.model.DiffValue;
import io.github.dimkich.integration.testing.storage.diff.model.TypeNames;
import io.github.dimkich.integration.testing.storage.diff.presenter.DiffPresenter;

/**
 * Presents a bucket as a bodyless entry with the type {@code bucket}. The bucket name is already
 * the snapshot key, so a difference shows only the creation or deletion of the bucket.
 */
public class S3BucketPresenter implements DiffPresenter<S3BucketEntry> {

    @Override
    public Object present(S3BucketEntry value, DiffAttributes.Builder attributes) {
        return null;
    }

    @Override
    public String type(S3BucketEntry value, DiffValue body, TypeNames types) {
        return "bucket";
    }
}
