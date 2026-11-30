package dev.gens.plugin;

import dev.gens.core.Economy;
import dev.gens.core.GameConfig;
import dev.gens.core.Production;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** Thin Paper adapter over dev.gens.core. Cosmetics-only monetisation (Mojang EULA). */
public final class GensPlugin extends JavaPlugin {
    private GameConfig gameConfig;
    private List<TierStyle> styles;
    private Economy economy;
    private Production production;
    private Messages messages;
    private PlayerRepository repo;
    private GeneratorItems items;
    private GuiManager gui;
    private BukkitTask productionTask;
    private BukkitTask autosaveTask;
    private BukkitTask validationTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveResource("tiers.yml", false);
        saveResource("messages.yml", false);
        try {
            loadSettings();
        } catch (RuntimeException e) {
            getLogger().severe("Invalid configuration: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        repo = new PlayerRepository(this, getDataFolder().toPath().resolve("players"));
        repo.loadAll();
        items = new GeneratorItems(this);
        gui = new GuiManager(this);

        getServer().getPluginManager().registerEvents(new JoinQuitListener(this), this);
        getServer().getPluginManager().registerEvents(new GeneratorListener(this), this);
        getServer().getPluginManager().registerEvents(gui, this);

        GensCommand cmd = new GensCommand(this);
        for (String name : List.of("gens", "sell", "prestige", "baltop", "prestigetop")) {
            var pc = getCommand(name);
            if (pc != null) {
                pc.setExecutor(cmd);
                pc.setTabCompleter(cmd);
            }
        }
        scheduleTasks();
        getLogger().info("Gens enabled: " + repo.all().size() + " player records, cosmetics-only monetisation.");
    }

    @Override
    public void onDisable() {
        if (productionTask != null) {
            productionTask.cancel();
        }
        if (autosaveTask != null) {
            autosaveTask.cancel();
        }
        if (validationTask != null) {
            validationTask.cancel();
        }
        if (repo != null) {
            long now = System.currentTimeMillis() / 1000L;
            for (Player p : Bukkit.getOnlinePlayers()) {
                var s = repo.get(p.getUniqueId());
                if (s != null) {
                    s.setLastSeenEpochSec(now);
                }
            }
            repo.shutdown(); // drain queued async writes first so the synchronous snapshot below is the newest
            repo.all().forEach(repo::saveNow); // synchronous: nothing may be lost on shutdown
        }
    }

    /** (Re)reads config.yml, tiers.yml and messages.yml. Throws on invalid config; old values stay. */
    void loadSettings() {
        reloadConfig();
        YamlConfiguration tiers = YamlConfiguration.loadConfiguration(new File(getDataFolder(), "tiers.yml"));
        YamlConfiguration msgs = YamlConfiguration.loadConfiguration(new File(getDataFolder(), "messages.yml"));
        ConfigLoader cl = new ConfigLoader(getConfig(), tiers);
        this.gameConfig = cl.game;
        this.styles = cl.styles;
        this.economy = new Economy(gameConfig);
        this.production = new Production(gameConfig);
        this.messages = new Messages(msgs);
        if (repo != null) {
            repo.dropUnknownTiers(); // a reload may have removed tiers that players still have placed
        }
    }

    /**
     * Drops recorded generators whose block is no longer the expected material. Only inspects loaded chunks
     * (never force-loads), so it is cheap enough to run for online players every 30 s and on join.
     * Returns the number dropped.
     */
    int validateGens(dev.gens.core.PlayerState s) {
        int dropped = 0;
        for (java.util.Iterator<dev.gens.core.Generator> it = s.gens().iterator(); it.hasNext(); ) {
            dev.gens.core.Generator g = it.next();
            dev.gens.core.BlockPos b = g.pos();
            org.bukkit.World w = getServer().getWorld(b.world());
            if (w == null || !w.isChunkLoaded(b.x() >> 4, b.z() >> 4)) {
                continue; // cannot tell: keep, do not lose data
            }
            if (w.getBlockAt(b.x(), b.y(), b.z()).getType() != style(g.tier()).block()) {
                it.remove();
                repo.indexRemove(b);
                dropped++;
            }
        }
        return dropped;
    }

    private void scheduleTasks() {
        // One production tick per second on the main thread: arithmetic only, O(total gens).
        // Elapsed wall time is used (not a fixed 1.0) so server lag does not slow production; one tick is capped
        // at 10 s so a long freeze cannot be abused and a clock jump cannot mint items.
        final long[] last = {System.nanoTime()};
        productionTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            long nowN = System.nanoTime();
            double dt = Math.max(0.0, Math.min(10.0, (nowN - last[0]) / 1_000_000_000.0));
            last[0] = nowN;
            for (Player p : Bukkit.getOnlinePlayers()) {
                var s = repo.get(p.getUniqueId());
                if (s != null) {
                    production.tick(s, dt);
                }
            }
        }, 20L, 20L);
        validationTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                var s = repo.get(p.getUniqueId());
                if (s != null) {
                    int dropped = validateGens(s);
                    if (dropped > 0) {
                        messages.send(p, "gens-dropped", Messages.p("count", dropped));
                    }
                }
            }
        }, 600L, 600L);
        long period = Math.max(20L, getConfig().getLong("autosave-seconds", 300L) * 20L);
        autosaveTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            long now = System.currentTimeMillis() / 1000L;
            for (Player p : Bukkit.getOnlinePlayers()) {
                var s = repo.get(p.getUniqueId());
                if (s != null) {
                    s.setLastSeenEpochSec(now);
                    repo.saveAsync(s);
                }
            }
        }, period, period);
    }

    GameConfig gameConfig() { return gameConfig; }
    Economy economy() { return economy; }
    Production production() { return production; }
    Messages messages() { return messages; }
    PlayerRepository repo() { return repo; }
    GeneratorItems items() { return items; }
    GuiManager gui() { return gui; }

    TierStyle style(int tierId) {
        return styles.get(tierId - 1);
    }

    int tierCount() {
        return styles.size();
    }
}
