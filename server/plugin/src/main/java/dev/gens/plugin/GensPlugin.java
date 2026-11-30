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
        if (repo != null) {
            long now = System.currentTimeMillis() / 1000L;
            for (Player p : Bukkit.getOnlinePlayers()) {
                var s = repo.get(p.getUniqueId());
                if (s != null) {
                    s.setLastSeenEpochSec(now);
                }
            }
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
    }

    private void scheduleTasks() {
        // One production tick per second on the main thread: arithmetic only, O(total gens).
        productionTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                var s = repo.get(p.getUniqueId());
                if (s != null) {
                    production.tick(s, 1.0);
                }
            }
        }, 20L, 20L);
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
