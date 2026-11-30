package dev.gens.plugin;

import dev.gens.core.GameConfig;
import dev.gens.core.Tier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

/** Builds the core GameConfig and tier styles from config.yml / tiers.yml. Defaults come from core. */
final class ConfigLoader {
    final GameConfig game;
    final List<TierStyle> styles;

    ConfigLoader(FileConfiguration config, YamlConfiguration tiersYaml) {
        GameConfig d = GameConfig.defaults();
        List<Tier> tiers = new ArrayList<>();
        List<TierStyle> st = new ArrayList<>();
        for (Map<?, ?> m : tiersYaml.getMapList("tiers")) {
            int id = ((Number) m.get("id")).intValue();
            String name = String.valueOf(m.get("name"));
            Material mat = Material.matchMaterial(String.valueOf(m.get("block")));
            if (mat == null) {
                throw new IllegalArgumentException("tiers.yml: unknown block " + m.get("block"));
            }
            String color = m.get("color") == null ? "#ffffff" : String.valueOf(m.get("color"));
            tiers.add(new Tier(id, name, ((Number) m.get("price")).longValue(), ((Number) m.get("sell")).longValue()));
            st.add(new TierStyle(id, name, mat, color));
        }
        for (int i = 0; i < tiers.size(); i++) {
            if (tiers.get(i).id() != i + 1) {
                throw new IllegalArgumentException("tiers.yml: ids must run 1..N in order");
            }
        }
        if (tiers.isEmpty()) {
            throw new IllegalArgumentException("tiers.yml: no tiers defined");
        }
        ConfigurationSection g = config.getConfigurationSection("game");
        if (g == null) {
            g = config.createSection("game");
        }
        this.game = new GameConfig(
                tiers,
                g.getDouble("upgrade-growth", d.upgradeGrowth()),
                g.getDouble("upgrade-base-factor", d.upgradeBaseFactor()),
                g.getInt("max-level", d.maxLevel()),
                d.baseItemsPerSecond(),
                g.getDouble("output-per-level", d.outputPerLevel()),
                g.getDouble("buffer-cap", d.bufferCap()),
                g.getDouble("prestige-step", d.prestigeStep()),
                g.getLong("min-prestige-earned", d.minPrestigeEarned()),
                g.getInt("base-gen-cap", d.baseGenCap()),
                g.getInt("gen-cap-per-prestige", d.genCapPerPrestige()),
                g.getInt("max-gen-cap", d.maxGenCap()),
                g.getLong("start-balance", d.startBalance()),
                g.getLong("max-offline-seconds", d.maxOfflineSeconds()));
        this.styles = List.copyOf(st);
    }
}
