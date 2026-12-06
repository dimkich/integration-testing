package io.github.dimkich.integration.testing.s3.model;

import io.github.dimkich.integration.testing.storage.diff.model.DiffAttributes;
import io.github.dimkich.integration.testing.storage.diff.model.DiffValue;
import io.github.dimkich.integration.testing.storage.diff.model.TypeNames;
import io.github.dimkich.integration.testing.storage.diff.presenter.DiffPresenter;

/**
 * Presents an S3 object as its content type and deserialized content.
 * <p>
 * The size and ETag are deliberately not written to the expected data: they are raw-byte
 * metadata used only to decide whether the content has to be downloaded. The content itself is
 * written by the general diff rules, so an XML or JSON body is compared structurally.
 */
public class S3ObjectPresenter implements DiffPresenter<S3ObjectEntry> {

    @Override
    public Object present(S3ObjectEntry value, DiffAttributes.Builder attributes) {
        if (value.getContentType() != null) {
            attributes.addAttribute("contentType", value.getContentType());
        }
        return value.getData();
    }

    @Override
    public String type(S3ObjectEntry value, DiffValue body, TypeNames types) {
        return types.typeOf(value.getData());
    }
}
