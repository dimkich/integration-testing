package io.github.dimkich.integration.testing.zookeeper.storage;

import io.github.dimkich.integration.testing.zookeeper.client.ZookeeperClient;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperMutation;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPlan;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperRawNode;
import org.apache.zookeeper.KeeperException;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Probe of the update-mode race handling.
 * <p>
 * The client reports that the updated node became ephemeral, while the declaration expects a
 * persistent node. The executor must treat this as a conflict and let the seeder rebuild the plan.
 */
public class ZookeeperModeProbe {

    /**
     * Applies an update whose actual mode differs from the declared one.
     *
     * @return {@code NodeExistsException} when the conflict is detected
     */
    public String updateModeRace() {
        ZookeeperClient client = updateRaceClient();
        try {
            new ZookeeperMutationExecutor(client).apply(new ZookeeperPlan(List.of(
                    new ZookeeperMutation.Update(
                            new ZookeeperPath("/test/mode-update"),
                            "new".getBytes(StandardCharsets.UTF_8), false))));
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Applies a creation whose existing node changes mode during the fallback update.
     *
     * @return {@code NodeExistsException} when the conflict is detected
     */
    public String createModeRace() {
        ZookeeperClient client = createRaceClient();
        try {
            new ZookeeperMutationExecutor(client).apply(new ZookeeperPlan(List.of(
                    new ZookeeperMutation.Create(
                            new ZookeeperPath("/test/mode-create"),
                            "new".getBytes(StandardCharsets.UTF_8), false, true))));
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Applies a creation whose existing node vanishes before the fallback read.
     *
     * @return {@code NodeExistsException} when the vanished node is reported
     */
    public String createVanishedNode() {
        return applyCreate(proxy((proxy, method, args) -> {
            if (method.getName().equals("create")) {
                throw new KeeperException.NodeExistsException("/test/mode-vanished");
            }
            if (method.getName().equals("getData")) {
                throw new KeeperException.NoNodeException("/test/mode-vanished");
            }
            return defaultValue(method.getReturnType());
        }), "/test/mode-vanished");
    }

    /**
     * Applies a creation whose fallback read reports no node data.
     *
     * @return {@code NodeExistsException} when the missing node is reported
     */
    public String createNullNode() {
        return applyCreate(proxy((proxy, method, args) -> {
            if (method.getName().equals("create")) {
                throw new KeeperException.NodeExistsException("/test/mode-null");
            }
            if (method.getName().equals("getData")) {
                return null;
            }
            return defaultValue(method.getReturnType());
        }), "/test/mode-null");
    }

    /**
     * Applies an update and an implicit creation without any declaration.
     *
     * @return outcomes of both mutations
     */
    public String executorWithoutDeclaration() {
        String update = applyMutation(proxy((proxy, method, args) -> {
            if (method.getName().equals("setData")) {
                return false;
            }
            return defaultValue(method.getReturnType());
        }), new ZookeeperMutation.Update(
                new ZookeeperPath("/test/mode-absent"), "new".getBytes(StandardCharsets.UTF_8),
                false));
        String create = applyMutation(proxy((proxy, method, args) -> {
            if (method.getName().equals("create")) {
                throw new KeeperException.NodeExistsException("/test/mode-absent");
            }
            if (method.getName().equals("getData")) {
                return new ZookeeperRawNode("old".getBytes(StandardCharsets.UTF_8), false);
            }
            return defaultValue(method.getReturnType());
        }), new ZookeeperMutation.Create(
                new ZookeeperPath("/test/mode-absent"), "new".getBytes(StandardCharsets.UTF_8),
                false, false));
        String delete = deleteMisuse();
        String deleteApply = applyMutation(proxy((proxy, method, args) ->
                defaultValue(method.getReturnType())), new ZookeeperMutation.Delete(
                new ZookeeperPath("/test/mode-absent")));
        return "update=" + update + ",create=" + create + ",delete=" + delete
                + ",deleteApply=" + deleteApply;
    }

    private String deleteMisuse() {
        ZookeeperClient unused = proxy((proxy, method, args) -> defaultValue(method.getReturnType()));
        try {
            new ZookeeperMutationExecutor(unused).deleteAll(new ZookeeperPlan(List.of(
                    new ZookeeperMutation.Create(new ZookeeperPath("/test/mode-absent"), null,
                            false, false))));
            return "accepted";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    private String applyMutation(ZookeeperClient client, ZookeeperMutation mutation) {
        try {
            new ZookeeperMutationExecutor(client).apply(new ZookeeperPlan(List.of(mutation)));
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    private String applyCreate(ZookeeperClient client, String path) {
        try {
            new ZookeeperMutationExecutor(client).apply(new ZookeeperPlan(List.of(
                    new ZookeeperMutation.Create(
                            new ZookeeperPath(path),
                            "new".getBytes(StandardCharsets.UTF_8), false, true))));
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    private ZookeeperClient updateRaceClient() {
        return proxy((proxy, method, args) -> {
            if (method.getName().equals("setData")) {
                return true;
            }
            return defaultValue(method.getReturnType());
        });
    }

    private ZookeeperClient createRaceClient() {
        return proxy((proxy, method, args) -> switch (method.getName()) {
            case "create" -> throw new KeeperException.NodeExistsException("/test/mode-create");
            case "getData" -> new ZookeeperRawNode("old".getBytes(StandardCharsets.UTF_8), false);
            case "setData" -> true;
            default -> defaultValue(method.getReturnType());
        });
    }

    private ZookeeperClient proxy(java.lang.reflect.InvocationHandler handler) {
        return (ZookeeperClient) Proxy.newProxyInstance(
                ZookeeperClient.class.getClassLoader(),
                new Class<?>[]{ZookeeperClient.class}, handler);
    }

    private Object defaultValue(Class<?> type) {
        if (type == int.class) {
            return 1000;
        }
        if (type == boolean.class) {
            return false;
        }
        if (type == long.class) {
            return 0L;
        }
        if (type == String.class) {
            return "modeProbe";
        }
        return null;
    }

}
