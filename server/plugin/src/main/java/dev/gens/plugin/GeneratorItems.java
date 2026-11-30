package dev.gens.plugin;

import dev.gens.core.Formulas;
import dev.gens.core.GameConfig;
import dev.gens.core.Money;
import dev.gens.core.Tier;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/** Creates and reads generator items (PDC keys gens:tier and gens:level). */
final class GeneratorItems {
    private final GensPlugin plugin;
    final NamespacedKey tierKey;
    final NamespacedKey levelKey;

    GeneratorItems(GensPlugin plugin) {
        this.plugin = plugin;
        this.tierKey = new NamespacedKey(plugin, "tier");
        this.levelKey = new NamespacedKey(plugin, "level");
    }

    Component displayName(int tierId, int level) {
        TierStyle s = plugin.style(tierId);
        return Messages.mm("<" + s.color() + ">" + s.name() + " Generator <gray>[Lv " + level + "]")
                .decoration(TextDecoration.ITALIC, false);
    }

    Component plainName(int tierId) {
        TierStyle s = plugin.style(tierId);
        return Messages.mm("<" + s.color() + ">" + s.name() + " Generator");
    }

    List<Component> lore(int tierId, int level) {
        GameConfig c = plugin.gameConfig();
        Tier t = c.tier(tierId);
        double ips = Formulas.itemsPerSecond(c, level);
        return List.of(
                line("<gray>Output: <white>" + String.format(java.util.Locale.ROOT, "%.2f", ips) + "/s"),
                line("<gray>Sell value: <#55ff55>$" + Money.full(t.sellValue()) + "<gray> per item"),
                line("<gray>Level: <white>" + level + "/" + c.maxLevel()),
                line("<dark_gray>Place it, right-click to upgrade."));
    }

    private static Component line(String mm) {
        return Messages.mm(mm).decoration(TextDecoration.ITALIC, false);
    }

    ItemStack create(int tierId, int level) {
        TierStyle s = plugin.style(tierId);
        ItemStack item = new ItemStack(s.block());
        ItemMeta meta = item.getItemMeta();
        meta.displayName(displayName(tierId, level));
        meta.lore(lore(tierId, level));
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(tierKey, PersistentDataType.INTEGER, tierId);
        pdc.set(levelKey, PersistentDataType.INTEGER, level);
        item.setItemMeta(meta);
        return item;
    }

    /** Tier id stored on the item, or -1 if it is not a generator item. */
    int tierOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return -1;
        }
        Integer v = item.getItemMeta().getPersistentDataContainer().get(tierKey, PersistentDataType.INTEGER);
        return v == null ? -1 : v;
    }

    int levelOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return 0;
        }
        Integer v = item.getItemMeta().getPersistentDataContainer().get(levelKey, PersistentDataType.INTEGER);
        return v == null ? 0 : v;
    }
}
