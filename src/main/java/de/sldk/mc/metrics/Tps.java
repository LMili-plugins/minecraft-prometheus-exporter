package de.sldk.mc.metrics;

import de.sldk.mc.collectors.TpsCollector;
import de.sldk.mc.lmili.scheduler.Cancellable;
import io.prometheus.client.Gauge;
import org.bukkit.plugin.Plugin;

public class Tps extends Metric {

    private static final Gauge TPS = Gauge.build()
            .name(prefix("tps"))
            .help("Server TPS (ticks per second)")
            .create();

    private Cancellable task;

    private TpsCollector tpsCollector = new TpsCollector();

    public Tps(Plugin plugin) {
        super(plugin, TPS);
    }

    @Override
    public void enable() {
        super.enable();
        this.task = startTask();
    }

    @Override
    public void disable() {
        super.disable();
        if (task != null) {
            task.cancel();
        }
    }

    private Cancellable startTask() {
        // Global repeating poll, as upstream's sync repeating task. Note the
        // TPS metric is not Folia-capable, so on Folia/LMili it stays
        // disabled (config gate) and this task never starts there: a
        // unified-scheduler poll would not measure region tick rate anyway.
        return scheduler().runRepeating(tpsCollector, 0, TpsCollector.POLL_INTERVAL);
    }

    @Override
    public void doCollect() {
        TPS.set(tpsCollector.getAverageTPS());
    }
}
