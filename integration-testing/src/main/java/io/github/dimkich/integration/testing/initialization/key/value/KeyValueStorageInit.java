package io.github.dimkich.integration.testing.initialization.key.value;

import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import io.github.dimkich.integration.testing.initialization.TestInit;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * Declares the content of a key-value storage for integration tests.
 * This class extends {@link io.github.dimkich.integration.testing.initialization.TestInit}
 * and provides a mechanism to initialize key-value storage systems (such as Redis, in-memory caches, etc.)
 * with a declared set of key-value pairs.
 *
 * <p>A declaration is the complete content of the storage. At a container or case boundary the
 * framework removes entries absent from the declaration and loads the declared map, so keys left
 * by a previous test no longer exist. A declaration inside a test part only adds or updates its
 * own keys and never deletes anything, because the framework applies parts on top of the current
 * state. An empty declaration declares the storage empty.
 *
 * <p>Example XML configurations:
 * <pre>{@code
 * <!-- Declare the complete storage content -->
 * <init type="keyValueStorageInit" name="redisCache">
 *     <map>
 *         <key1 type="string">value1</key1>
 *         <key2 type="integer">42</key2>
 *         <key3 type="boolean">true</key3>
 *     </map>
 * </init>
 *
 * <!-- Declare the storage empty -->
 * <init type="keyValueStorageInit" name="redisCache"/>
 *
 * <!-- Apply to specific test type -->
 * <init type="keyValueStorageInit" name="redisCache" applyTo="TestCase">
 *     <map>
 *         <config:timeout type="integer">5000</config:timeout>
 *     </map>
 * </init>
 * }</pre>
 *
 * @author dimkich
 * @see io.github.dimkich.integration.testing.initialization.TestInit
 * @see io.github.dimkich.integration.testing.storage.keyvalue.KeyValueDataStorage
 */
@Getter
@Setter
@ToString
public class KeyValueStorageInit extends TestInit {
    /**
     * The name of the key-value storage to initialize.
     * This should match the name of a configured {@link io.github.dimkich.integration.testing.storage.keyvalue.KeyValueDataStorage}
     * in the application context.
     * <p>
     * This is serialized as an XML attribute when using Jackson XML serialization.
     * <p>
     * XML Example:
     * <pre>{@code
     * <init type="keyValueStorageInit" name="redisCache"/>
     * }</pre>
     */
    @JacksonXmlProperty(isAttribute = true)
    private String name;

    /**
     * Map of key-value pairs that make up the declared content of the storage.
     * The keys are strings and values can be any object type (strings, numbers, booleans, etc.).
     * <p>
     * At a container or case boundary the map replaces the storage content: the framework removes
     * entries absent from the map and loads these entries. Inside a test part it writes only
     * entries added or changed since the previous state. A missing or empty map declares the
     * storage empty.
     * <p>
     * In XML, the map becomes child elements where each entry becomes an element with the key as
     * the element name and the value as the element content. The {@code type} attribute specifies
     * the value type.
     * <p>
     * XML Example:
     * <pre>{@code
     * <init type="keyValueStorageInit" name="redisCache">
     *     <map>
     *         <key1 type="string">value1</key1>
     *         <key2 type="integer">42</key2>
     *         <key3 type="boolean">true</key3>
     *         <nested:key type="string">nested value</nested:key>
     *     </map>
     * </init>
     * }</pre>
     */
    private Object map;
}
