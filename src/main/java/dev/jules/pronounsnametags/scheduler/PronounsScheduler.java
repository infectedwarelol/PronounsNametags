package dev.jules.pronounsnametags.scheduler;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class PronounsScheduler {

    private static final long MILLIS_PER_TICK = 50L;

    private final Plugin plugin;
    private final AtomicBoolean commandUpdatePending = new AtomicBoolean();

    public PronounsScheduler(Plugin plugin) {
        this.plugin = plugin;
    }

    public void runFor(Entity entity, Runnable task) {
        if (Bukkit.isOwnedByCurrentRegion(entity)) {
            task.run();
            return;
        }
        entity.getScheduler().execute(plugin, task, null, 1L);
    }

    public void runForLater(Entity entity, Runnable task, long delayTicks) {
        entity.getScheduler().execute(plugin, task, null, Math.max(1L, delayTicks));
    }

    public ScheduledTask runGlobalTimer(Runnable task, long delayTicks, long periodTicks) {
        return Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, ignored -> task.run(),
                Math.max(1L, delayTicks), Math.max(1L, periodTicks));
    }

    public void updateCommandsSoon() {
        if (!plugin.isEnabled() || !commandUpdatePending.compareAndSet(false, true)) {
            return;
        }
        Bukkit.getGlobalRegionScheduler().runDelayed(plugin, ignored -> {
            commandUpdatePending.set(false);
            for (Player online : Bukkit.getOnlinePlayers()) {
                runFor(online, online::updateCommands);
            }
        }, 2L);
    }

    public void runAsync(Runnable task) {
        Bukkit.getAsyncScheduler().runNow(plugin, ignored -> task.run());
    }

    public void runAsyncLater(Runnable task, long delayTicks) {
        Bukkit.getAsyncScheduler().runDelayed(plugin, ignored -> task.run(),
                Math.max(1L, delayTicks) * MILLIS_PER_TICK, TimeUnit.MILLISECONDS);
    }

    public ScheduledTask runAsyncTimer(Runnable task, long delayTicks, long periodTicks) {
        return Bukkit.getAsyncScheduler().runAtFixedRate(plugin, ignored -> task.run(),
                Math.max(1L, delayTicks) * MILLIS_PER_TICK, Math.max(1L, periodTicks) * MILLIS_PER_TICK,
                TimeUnit.MILLISECONDS);
    }
}
