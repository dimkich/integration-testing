package io.github.dimkich.integration.testing.zookeeper.client;

import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperMutation;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPath;
import io.github.dimkich.integration.testing.zookeeper.model.ZookeeperPlan;
import org.apache.zookeeper.KeeperException;
import org.apache.zookeeper.OpResult;
import org.apache.zookeeper.ZooKeeper;
import org.apache.zookeeper.data.Stat;
import org.mockito.Mockito;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Probe of the transaction result checks that do not need a live server.
 * <p>
 * A mode race is reported by the same multi response that contains the updated stat, so the
 * check is verified with a scripted ZooKeeper response.
 */
public class ZookeeperMultiWriterProbe {

    /**
     * Applies a batched update whose actual mode differs from the expected one.
     *
     * @return {@code NodeExistsException} when the mode race is detected
     */
    public String updateModeRace() throws Exception {
        return applyWithResult(1L, "new".getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Applies a batched update whose actual mode matches the expected one.
     *
     * @return {@code ok} when the normal path succeeds
     */
    public String updateModeMatch() throws Exception {
        return applyWithResult(0L, "new".getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Checks the unexpected-result-count guard.
     *
     * @return {@code ZookeeperClientException}
     */
    public String unexpectedResultCount() throws Exception {
        ZooKeeper zooKeeper = Mockito.mock(ZooKeeper.class);
        Mockito.when(zooKeeper.multi(Mockito.any())).thenReturn(List.of());
        ZookeeperCallExecutor calls = executor(zooKeeper);
        try {
            new ZookeeperMultiWriter(calls).apply(new ZookeeperPlan(List.of(
                    new ZookeeperMutation.Update(
                            new ZookeeperPath("/test/multi-count"),
                            "new".getBytes(StandardCharsets.UTF_8), false))));
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    /**
     * Checks the protocol guards of a write transaction response.
     *
     * @return outcomes for a null result list, a wrong result type and a missing stat
     */
    public String responseGuards() throws Exception {
        return "null=" + applyWithResults(null)
                + ",type=" + applyWithResults(List.of(new OpResult.ErrorResult(
                        KeeperException.Code.BADARGUMENTS.intValue())))
                + ",stat=" + applyWithResults(List.of(new OpResult.SetDataResult(null)));
    }

    private String applyWithResults(List<OpResult> results) throws Exception {
        ZooKeeper zooKeeper = Mockito.mock(ZooKeeper.class);
        Mockito.when(zooKeeper.multi(Mockito.any())).thenReturn(results);
        ZookeeperCallExecutor calls = executor(zooKeeper);
        try {
            new ZookeeperMultiWriter(calls).apply(new ZookeeperPlan(List.of(
                    new ZookeeperMutation.Update(
                            new ZookeeperPath("/test/multi-guard"),
                            "new".getBytes(StandardCharsets.UTF_8), false))));
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    private String applyWithResult(long ephemeralOwner, byte[] data) throws Exception {
        ZooKeeper zooKeeper = Mockito.mock(ZooKeeper.class);
        Stat stat = new Stat();
        stat.setEphemeralOwner(ephemeralOwner);
        Mockito.when(zooKeeper.multi(Mockito.any())).thenReturn(
                List.of(new OpResult.SetDataResult(stat)));
        ZookeeperCallExecutor calls = executor(zooKeeper);
        try {
            new ZookeeperMultiWriter(calls).apply(new ZookeeperPlan(List.of(
                    new ZookeeperMutation.Update(
                            new ZookeeperPath("/test/multi-mode"), data, false))));
            return "ok";
        } catch (Exception e) {
            return e.getClass().getSimpleName();
        }
    }

    private ZookeeperCallExecutor executor(ZooKeeper zooKeeper) {
        return new ZookeeperCallExecutor("probe", null) {
            @Override
            <T> T execute(String description, KeeperCall<T> call)
                    throws KeeperException, InterruptedException {
                return call.execute(zooKeeper);
            }
        };
    }
}
