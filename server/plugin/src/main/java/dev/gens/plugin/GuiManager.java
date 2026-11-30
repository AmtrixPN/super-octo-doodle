package dev.gens.plugin;

import dev.gens.core.BlockPos;
import dev.gens.core.Economy;
import dev.gens.core.Formulas;
import dev.gens.core.GameConfig;
import dev.gens.core.Generator;
import dev.gens.core.Money;
import dev.gens.core.PlayerState;
import dev.gens.core.PrestigePreview;
import dev.gens.core.PrestigeResult;
import dev.gens.core.RemoveResult;
import dev.gens.core.Result;
import dev.gens.core.SellResult;
import dev.gens.core.Status;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Shop (27), upgrade (27) and prestige confirm (9) GUIs. All clicks are cancelled and routed to core. */
final class GuiManager implements Listener {
    private static final int[] SHOP_SLOTS = {10, 11, 12, 13, 14, 15};
    private static final int SHOP_PRESTIGE = 22;
    private static final int SHOP_CLOSE = 26;
    private static final int UP_GEN = 4;
    private static final int UP_SELL = 11;
    private static final int UP_UPGRADE = 13;
    private static final int UP_PICK = 15;
    private static final int UP_CLOSE = 22;
    private static final int PR_CANCEL = 2;
    private static final int PR_INFO = 4;
    private static final int PR_CONFIRM = 6;

    enum Kind { SHOP, UPGRADE, PRESTIGE }

    /** Marks an inventory as ours and carries the generator position for the upgrade GUI. */
    static final class Holder implements InventoryHolder {
        final Kind kind;
        final BlockPos pos;
        private Inventory inv;

        Holder(Kind kind, BlockPos pos) {
            this.kind = kind;
            this.pos = pos;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private final GensPlugin plugin;

    GuiManager(GensPlugin plugin) {
        this.plugin = plugin;
    }

    // ---- opening -------------------------------------------------------------------------------

    void openShop(Player player) {
        Holder h = new Holder(Kind.SHOP, null);
        Inventory inv = Bukkit.createInventory(h, 27, plugin.messages().raw("gui-shop-title"));
        h.inv = inv;
        renderShop(player, inv);
        player.openInventory(inv);
    }

    void openUpgrade(Player player, BlockPos pos) {
        Holder h = new Holder(Kind.UPGRADE, pos);
        Inventory inv = Bukkit.createInventory(h, 27, plugin.messages().raw("gui-upgrade-title"));
        h.inv = inv;
        if (!renderUpgrade(player, inv, pos)) {
            return;
        }
        player.openInventory(inv);
    }

    void openPrestige(Player player) {
        Holder h = new Holder(Kind.PRESTIGE, null);
        Inventory inv = Bukkit.createInventory(h, 9, plugin.messages().raw("gui-prestige-title"));
        h.inv = inv;
        renderPrestige(player, inv);
        player.openInventory(inv);
    }

    // ---- rendering -----------------------------------------------------------------------------

    private void renderShop(Player player, Inventory inv) {
        inv.clear();
        PlayerState s = plugin.repo().get(player.getUniqueId());
        GameConfig c = plugin.gameConfig();
        for (int i = 0; i < plugin.tierCount() && i < SHOP_SLOTS.length; i++) {
            var t = c.tiers().get(i);
            TierStyle st = plugin.style(t.id());
            boolean affordable = s != null && s.balance() >= t.price();
            List<Component> lore = new ArrayList<>();
            lore.add(line("<gray>Output: <white>" + fmt(Formulas.itemsPerSecond(c, 0)) + "/s"));
            lore.add(line("<gray>Sell value: <#55ff55>$" + Money.full(t.sellValue()) + "<gray> per item"));
            lore.add(line((affordable ? "<#55ff55>" : "<#ff5555>") + "Price: $" + Money.full(t.price())));
            lore.add(line(affordable ? "<yellow>Click to buy" : "<#ff5555>Not enough money"));
            inv.setItem(SHOP_SLOTS[i], icon(st.block(), "<" + st.color() + ">" + st.name() + " Generator", lore));
        }
        PrestigePreview pv = s == null ? null : plugin.economy().previewPrestige(s);
        List<Component> pl = new ArrayList<>();
        pl.add(line("<gray>Balance: <#55ff55>$" + Money.full(s == null ? 0 : s.balance())));
        pl.add(line("<gray>Earned this run: <#55ff55>$" + Money.full(s == null ? 0 : s.runEarned())));
        pl.add(line("<gray>Earn <#55ff55>$" + Money.full(c.minPrestigeEarned()) + "<gray> this run to prestige"));
        if (pv != null && pv.available()) {
            pl.add(line("<#d17bff>Prestige available: +" + pv.gain() + " points"));
        }
        inv.setItem(SHOP_PRESTIGE, icon(Material.NETHER_STAR, "<#d17bff>Prestige", pl));
        inv.setItem(SHOP_CLOSE, icon(Material.BARRIER, "<#ff5555>Close", List.of()));
    }

    private boolean renderUpgrade(Player player, Inventory inv, BlockPos pos) {
        inv.clear();
        PlayerState s = plugin.repo().get(player.getUniqueId());
        Generator g = s == null ? null : Economy.find(s, pos);
        if (g == null) {
            player.closeInventory();
            return false;
        }
        GameConfig c = plugin.gameConfig();
        var t = c.tier(g.tier());
        TierStyle st = plugin.style(g.tier());
        double ips = Formulas.itemsPerSecond(c, g.level());
        double mult = Formulas.prestigeMultiplier(c, s.prestigePoints());
        List<Component> gl = new ArrayList<>();
        gl.add(line("<gray>Level: <white>" + g.level() + "/" + c.maxLevel()));
        gl.add(line("<gray>Output: <white>" + fmt(ips) + "/s"));
        gl.add(line("<gray>Buffer: <white>" + (long) Math.floor(g.buffer()) + "/" + (long) c.bufferCap()));
        gl.add(line("<gray>Income: <#55ff55>$" + Money.shortForm((long) Math.floor(ips * t.sellValue() * mult)) + "/s"));
        inv.setItem(UP_GEN, icon(st.block(), "<" + st.color() + ">" + st.name() + " Generator", gl));

        long sellable = (long) Math.floor(Math.floor(g.buffer()) * t.sellValue() * mult);
        inv.setItem(UP_SELL, icon(Material.GOLD_INGOT, "<#55ff55>Sell buffer",
                List.of(line("<gray>Worth: <#55ff55>$" + Money.full(sellable)))));

        if (g.level() >= c.maxLevel()) {
            inv.setItem(UP_UPGRADE, icon(Material.EMERALD_BLOCK, "<#ffd24a>MAX LEVEL", List.of()));
        } else {
            long cost = Formulas.upgradeCost(c, t, g.level());
            boolean ok = s.balance() >= cost;
            inv.setItem(UP_UPGRADE, icon(ok ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
                    (ok ? "<#55ff55>" : "<#ff5555>") + "Upgrade to Lv " + (g.level() + 1),
                    List.of(line("<gray>Cost: " + (ok ? "<#55ff55>" : "<#ff5555>") + "$" + Money.full(cost)),
                            line("<gray>New output: <white>" + fmt(Formulas.itemsPerSecond(c, g.level() + 1)) + "/s"))));
        }
        inv.setItem(UP_PICK, icon(Material.HOPPER, "<yellow>Pick up",
                List.of(line("<gray>Sells the buffer and returns the item"), line("<gray>with its level."))));
        inv.setItem(UP_CLOSE, icon(Material.BARRIER, "<#ff5555>Close", List.of()));
        return true;
    }

    private void renderPrestige(Player player, Inventory inv) {
        inv.clear();
        PlayerState s = plugin.repo().get(player.getUniqueId());
        PrestigePreview pv = s == null ? null : plugin.economy().previewPrestige(s);
        inv.setItem(PR_CANCEL, icon(Material.RED_CONCRETE, "<#ff5555>Cancel", List.of()));
        List<Component> lore = new ArrayList<>();
        if (pv != null && pv.available()) {
            lore.add(line("<gray>Gain <#d17bff>+" + pv.gain() + " points"));
            lore.add(line("<gray>Multiplier <#d17bff>x" + Messages.mult(pv.oldMultiplier()) + " <gray>-> <#d17bff>x"
                    + Messages.mult(pv.newMultiplier())));
            lore.add(line("<gray>Resets balance and generators"));
        } else {
            lore.add(line("<#ff5555>Not available yet"));
        }
        inv.setItem(PR_INFO, icon(Material.NETHER_STAR, "<#d17bff>Prestige", lore));
        inv.setItem(PR_CONFIRM, icon(Material.LIME_CONCRETE, "<#55ff55>Confirm", List.of()));
    }

    // ---- clicks --------------------------------------------------------------------------------

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Holder) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder h)) {
            return;
        }
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (e.getRawSlot() < 0 || e.getRawSlot() >= e.getInventory().getSize()) {
            return; // click in the player's own inventory: cancelled, nothing else
        }
        int slot = e.getRawSlot();
        switch (h.kind) {
            case SHOP -> clickShop(player, h, slot);
            case UPGRADE -> clickUpgrade(player, h, slot);
            case PRESTIGE -> clickPrestige(player, slot);
        }
    }

    private void clickShop(Player player, Holder h, int slot) {
        if (slot == SHOP_CLOSE) {
            player.closeInventory();
            return;
        }
        if (slot == SHOP_PRESTIGE) {
            openPrestige(player);
            return;
        }
        PlayerState s = plugin.repo().get(player.getUniqueId());
        if (s == null) {
            return;
        }
        for (int i = 0; i < SHOP_SLOTS.length && i < plugin.tierCount(); i++) {
            if (SHOP_SLOTS[i] != slot) {
                continue;
            }
            int tier = i + 1;
            var t = plugin.gameConfig().tier(tier);
            Result r = plugin.economy().buy(s, tier);
            Component name = plugin.items().plainName(tier);
            if (r.ok()) {
                var left = player.getInventory().addItem(plugin.items().create(tier, 0, s.uuid(), s.prestigeCount()));
                left.values().forEach(it -> player.getWorld().dropItemNaturally(player.getLocation(), it));
                plugin.messages().send(player, "bought", Messages.c("name", name),
                        Messages.p("price", Money.full(t.price())));
            } else {
                plugin.messages().send(player, "need-money", Messages.c("name", name),
                        Messages.p("price", Money.full(t.price())));
            }
            renderShop(player, h.getInventory());
            return;
        }
    }

    private void clickUpgrade(Player player, Holder h, int slot) {
        PlayerState s = plugin.repo().get(player.getUniqueId());
        if (s == null) {
            return;
        }
        if (slot == UP_CLOSE) {
            player.closeInventory();
            return;
        }
        Generator g = Economy.find(s, h.pos);
        if (g == null) {
            player.closeInventory();
            return;
        }
        Component name = plugin.items().plainName(g.tier());
        if (slot == UP_SELL) {
            SellResult r = plugin.economy().sellOne(s, h.pos);
            if (r.ok()) {
                plugin.messages().send(player, "sold-one", Messages.p("amount", Money.full(r.amount())));
            } else {
                plugin.messages().send(player, "nothing-to-sell");
            }
        } else if (slot == UP_UPGRADE) {
            Result r = plugin.economy().upgrade(s, h.pos);
            switch (r.status()) {
                case OK -> plugin.messages().send(player, "upgraded", Messages.c("name", name),
                        Messages.p("level", g.level()), Messages.p("price", Money.full(r.amount())));
                case MAX_LEVEL -> plugin.messages().send(player, "max-level");
                case INSUFFICIENT_FUNDS -> plugin.messages().send(player, "upgrade-need",
                        Messages.p("price", Money.full(r.amount())));
                default -> { }
            }
        } else if (slot == UP_PICK) {
            RemoveResult r = plugin.economy().remove(s, h.pos);
            if (r.ok()) {
                plugin.repo().indexRemove(h.pos);
                removeBlock(h.pos);
                var left = player.getInventory().addItem(plugin.items().create(r.generator().tier(), r.generator().level(), s.uuid(), s.prestigeCount()));
                left.values().forEach(it -> player.getWorld().dropItemNaturally(player.getLocation(), it));
                plugin.messages().send(player, "picked-up", Messages.c("name", name),
                        Messages.p("amount", Money.full(r.credited())));
            }
            player.closeInventory();
            return;
        } else {
            return;
        }
        renderUpgrade(player, h.getInventory(), h.pos);
    }

    private void clickPrestige(Player player, int slot) {
        if (slot == PR_CANCEL) {
            player.closeInventory();
            return;
        }
        if (slot != PR_CONFIRM) {
            return;
        }
        PlayerState s = plugin.repo().get(player.getUniqueId());
        if (s == null) {
            return;
        }
        List<BlockPos> blocks = new ArrayList<>();
        s.gens().forEach(g -> blocks.add(g.pos()));
        plugin.economy().sell(s); // do not silently discard unsold buffers (counts towards this run)
        PrestigeResult r = plugin.economy().prestige(s);
        if (r.ok()) {
            plugin.items().purgeStale(player, s.prestigeCount());
            blocks.forEach(b -> {
                plugin.repo().indexRemove(b);
                removeBlock(b);
            });
            plugin.messages().send(player, "prestige-done", Messages.p("points", r.pointsGained()),
                    Messages.p("mult", Messages.mult(r.newMultiplier())));
        } else if (r.status() == Status.PRESTIGE_NOT_READY) {
            plugin.messages().send(player, "prestige-not-ready",
                    Messages.p("needed", Money.full(plugin.gameConfig().minPrestigeEarned())),
                    Messages.p("have", Money.full(s.runEarned())));
        }
        player.closeInventory();
    }

    /** Removes the physical block of a generator that left the account (pick up / prestige reset). */
    private void removeBlock(BlockPos pos) {
        var w = plugin.getServer().getWorld(pos.world());
        if (w != null) {
            Block b = w.getBlockAt(new Location(w, pos.x(), pos.y(), pos.z()));
            b.setType(Material.AIR);
        }
    }

    // ---- helpers -------------------------------------------------------------------------------

    private static Component line(String mm) {
        return Messages.mm(mm).decoration(TextDecoration.ITALIC, false);
    }

    private static String fmt(double d) {
        return String.format(Locale.ROOT, "%.2f", d);
    }

    private static ItemStack icon(Material m, String nameMm, List<Component> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(line(nameMm));
        meta.lore(lore);
        it.setItemMeta(meta);
        return it;
    }
}
