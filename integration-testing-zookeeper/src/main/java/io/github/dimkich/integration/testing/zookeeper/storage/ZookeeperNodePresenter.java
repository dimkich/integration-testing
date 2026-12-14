package io.github.dimkich.integration.testing.zookeeper.storage;

import io.github.dimkich.integration.testing.storage.diff.model.DiffAttributes;
import io.github.dimkich.integration.testing.storage.diff.model.DiffValue;
import io.github.dimkich.integration.testing.storage.diff.model.TypeNames;
import io.github.dimkich.integration.testing.storage.diff.presenter.DiffPresenter;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperNode;

/**
 * Presents a znode as its data with the ephemeral mode as metadata.
 * <p>
 * A persistent node has no attribute, an ephemeral node is written with {@code ephemeral="true"}.
 * The body type comes from the data type, so a string has no explicit type while a structure is
 * written as a typed element or as changed fields.
 */
public class ZookeeperNodePresenter implements DiffPresenter<ZookeeperNode> {

    @Override
    public Object present(ZookeeperNode value, DiffAttributes.Builder attributes) {
        if (value.isEphemeral()) {
            attributes.addAttribute("ephemeral", "true");
        }
        if (!value.hasData()) {
            // A znode without data must be distinguishable from an absent value and from an
            // empty value: without an attribute the diff engine treats the presentation as
            // absent and drops the entry.
            attributes.addAttribute("noData", "true");
        }
        return value.getData();
    }

    @Override
    public String type(ZookeeperNode value, DiffValue body, TypeNames types) {
        return types.typeOf(value.getData());
    }
}
