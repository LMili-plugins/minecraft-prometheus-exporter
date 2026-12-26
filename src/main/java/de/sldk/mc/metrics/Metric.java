package de.sldk.mc.metrics;

import de.sldk.mc.lmili.scheduler.PlatformDetector;
import de.sldk.mc.lmili.scheduler.SchedulerAdapter;
import io.prometheus.client.Collector;
import io.prometheus.client.CollectorRegistry;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

public abstract class Metric {

    private final static String COMMON_PREFIX = "mc_";

    private final Plugin plugin;
    private final Collector collector;
    private final SchedulerAdapter scheduler;

    private boolean enabled = false;

    protected Metric(Plugin plugin, Collector collector) {
        this.plugin = plugin;
        this.collector = collector;
        // LMili adaptation: all scheduling via the adapter (LMili unified
        // scheduler / Folia region schedulers / BukkitScheduler); no
        // CompletableFuture common-pool or BukkitScheduler callSyncMethod.
        this.scheduler = PlatformDetector.createAdapter(plugin);
    }

    protected SchedulerAdapter scheduler() {
        return scheduler;
    }

    protected Plugin getPlugin() {
        return plugin;
    }

    @Nullable
    public CompletableFuture<Void> collect() {
        if (!isEnabled()) {
            return null;
        }

        CompletableFuture<Void> future = new CompletableFuture<>();
        Runnable collectTask = () -> {
            try {
                doCollect();
            } catch (Exception e) {
                logException(e);
            } finally {
                future.complete(null);
            }
        };
        try {
            if (isAsyncCapable()) {
                // Off the tick threads: unified scheduler on LMili.
                scheduler.runAsync(collectTask);
            } else {
                // Global/main-thread equivalent. On Folia/LMili such metrics
                // are already gated off by isFoliaCapable() unless they are
                // async-capable, so this never touches region state there.
                // don't call .get() on the future from a tick thread.
                scheduler.runGlobal(collectTask);
            }
        } catch (Exception e) {
            logException(e);
            future.complete(null);
        }
        return future;
    }

    protected abstract void doCollect();

    /**
     * This method is called during the Metric collection
     * to determine if it is safe to do it async.
     * By default, all Metrics are sync unless this method
     * is overridden.
     */
    protected boolean isAsyncCapable() {
        return false;
    }

    /**
     * Upstream Folia gate, kept as-is: LMili is Folia-based (RegionizedServer
     * present), so metrics that are not Folia-capable are likewise not
     * enabled on LMili. See PrometheusExporterConfig.isFolia().
     */
    public boolean isFoliaCapable() {
        return false;
    }

    private void logException(Exception e) {
        final Logger log = plugin.getLogger();
        final String className = getClass().getSimpleName();

        log.throwing(className, "collect", e);
        log.info("Failed to collect " + className + ": ");
        e.printStackTrace();
    }

    protected static String prefix(String name) {
        return COMMON_PREFIX + name;
    }

    public void enable() {
        CollectorRegistry.defaultRegistry.register(collector);
        enabled = true;
    }

    public void disable() {
        CollectorRegistry.defaultRegistry.unregister(collector);
        enabled = false;
    }

    public boolean isEnabled() {
        return enabled;
    }
}
