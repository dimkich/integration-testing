package io.github.dimkich.integration.testing.initialization.sql;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import io.github.dimkich.integration.testing.execution.BeanMethodCall;
import io.github.dimkich.integration.testing.initialization.TestInit;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.util.List;

/**
 * Configures table-change triggers of a SQL storage: a state that maps every table to a bean
 * method invoked when the table's database revision is ahead of the acknowledged cache revision.
 *
 * <p>The state is inherited and scoped by {@code applyTo}; an inner declaration replaces the
 * list for its own storage, and an empty {@code onTableChange} list disables the inherited
 * actions for its subtree. {@link OnTableChangeInitSetup} (order 11000) stores the effective
 * triggers on the storage, and {@link StaleTableSync} (order 12000) runs on every executable
 * leaf: it invokes the methods of stale tables and acknowledges their revisions. A leaf where no
 * table is stale does nothing.
 *
 * <p>If a root declaration uses {@code applyTo="TestLeaf"}, an override that must apply to all
 * nested leaves also has to use {@code applyTo="TestLeaf"}; otherwise the root rule is read again
 * on those leaves and overrides the inner declaration. Without {@code applyTo}, an empty inner
 * declaration behaves like other stateful inits and lasts until the end of its declaring test.
 *
 * <p>Example XML configuration:
 * <pre>{@code
 * <init type="OnTableChangeInit" name="dataSource">
 *     <onTableChange tableName="users" bean="cacheHook" method="reloadUsers"/>
 *     <onTableChange tableName="orders" bean="cacheHook" method="reloadOrders"/>
 * </init>
 * }</pre>
 *
 * @author dimkich
 * @see SqlStorageSetup
 */
@Getter
@Setter
@ToString
public class OnTableChangeInit extends TestInit {
    /**
     * The name of the SQL storage whose cache should be refreshed. This must match a configured
     * {@link io.github.dimkich.integration.testing.storage.sql.SQLDataStorageService}.
     */
    @JacksonXmlProperty(isAttribute = true)
    private String name;

    /**
     * Actions that associate a table with a bean method invoked when the table's cache is stale. An
     * empty list disables the actions inherited from an outer {@code OnTableChangeInit}.
     */
    private List<TableChangeAction> onTableChange;

    /**
     * Associates a database table with a bean method invoked to refresh the cache of that table.
     */
    @Data
    @EqualsAndHashCode(callSuper = true)
    @ToString(callSuper = true)
    @JsonPropertyOrder({"tableName", "bean", "method", "args"})
    public static class TableChangeAction extends BeanMethodCall {
        @JacksonXmlProperty(isAttribute = true)
        private String tableName;
    }
}
