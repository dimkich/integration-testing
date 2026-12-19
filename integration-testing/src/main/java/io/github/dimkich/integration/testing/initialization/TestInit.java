package io.github.dimkich.integration.testing.initialization;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import io.github.dimkich.integration.testing.Test;
import lombok.Getter;
import lombok.Setter;

/**
 * Abstract base class for test initialization configurations.
 * This class provides common properties for configuring how tests are initialized,
 * including the test type to apply the initialization to and a reference to the parent test.
 */
@Getter
@Setter
public abstract class TestInit {
    /**
     * The scope of tests that this initialization configuration applies to, including
     * {@link Test.Scope#TestLeaf} for every executable leaf.
     * This is serialized as an XML attribute when using Jackson XML serialization.
     */
    @JacksonXmlProperty(isAttribute = true)
    private Test.Scope applyTo;

    /**
     * Reference to the parent test that contains this initialization configuration.
     * This is marked as a back reference to prevent circular serialization issues
     * when using Jackson JSON serialization.
     */
    @JsonBackReference
    private Test test;

    /**
     * Returns the cursor level of an init that is expanded to several tests. An explicit
     * {@code applyTo} always wins; without it the init belongs to the case (or to the part itself
     * when declared in a part). A stateful init without {@code applyTo} is attached directly to its
     * declaring test and has no cursor level.
     *
     * @return the level used for cursor routing
     */
    @JsonIgnore
    public Test.Scope getApplyToOrDefault() {
        if (applyTo != null) {
            return applyTo;
        }
        return test.getScope() == Test.Scope.TestPart ? Test.Scope.TestPart : Test.Scope.TestCase;
    }
}
