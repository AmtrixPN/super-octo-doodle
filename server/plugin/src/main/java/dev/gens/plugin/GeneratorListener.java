package dev.gens.plugin;

import dev.gens.core.BlockPos;
import dev.gens.core.PlayerState;
import dev.gens.core.RemoveResult;
import dev.gens.core.Result;
import dev.gens.core.Status;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Translates block/interact events into core Economy calls. */
final class GeneratorListener implements Listener {
    private final GensPlugin plugin;

    GeneratorListener(GensPlugin plugin) {
        this.plugin = plugin;
    }

    static BlockPos posOf(Block b) {
        return new BlockPos(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        ItemStack item = e.getItemInHand();
        int tier = plugin.items().tierOf(item);
        if (tier < 1) {
            return;
        }
        Player player = e.getPlayer();
        PlayerState s = plugin.repo().get(player.getUniqueId());
        if (s == null || plugin.gameConfig().tier(tier) == null) {
            e.setCancelled(true);
            return;
        }
        int level = plugin.items().levelOf(item);
        BlockPos pos = posOf(e.getBlockPlaced());
        Result r = plugin.economy().place(s, tier, level, pos);
        if (!r.ok()) {
            e.setCancelled(true);
            String key = r.status() == Status.CAP_REACHED ? "cap-reached" : "occupied";
            plugin.messages().send(player, key,
                    Messages.p("count", s.gens().size()),
                    Messages.p("cap", dev.gens.core.Formulas.genCap(plugin.gameConfig(), s.prestigeCount())));
            return;
        }
        plugin.repo().indexAdd(pos, s.uuid());
        plugin.messages().send(player, "placed",
                Messages.c("name", plugin.items().plainName(tier)),
                Messages.p("count", s.gens().size()),
                Messages.p("cap", dev.gens.core.Formulas.genCap(plugin.gameConfig(), s.prestigeCount())));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        BlockPos pos = posOf(e.getBlock());
        UUID owner = plugin.repo().ownerAt(pos);
        if (owner == null) {
            return;
        }
        Player player = e.getPlayer();
        if (!owner.equals(player.getUniqueId())) {
            e.setCancelled(true);
            plugin.messages().send(player, "not-yours");
            return;
        }
        PlayerState s = plugin.repo().get(owner);
        RemoveResult r = plugin.economy().remove(s, pos);
        e.setDropItems(false);
        e.setExpToDrop(0);
        plugin.repo().indexRemove(pos);
        if (r.ok()) {
            ItemStack back = plugin.items().create(r.generator().tier(), r.generator().level());
            var leftover = player.getInventory().addItem(back);
            Location loc = e.getBlock().getLocation().add(0.5, 0.5, 0.5);
            leftover.values().forEach(it -> loc.getWorld().dropItemNaturally(loc, it));
            plugin.messages().send(player, "picked-up",
                    Messages.c("name", plugin.items().plainName(r.generator().tier())),
                    Messages.p("amount", dev.gens.core.Money.full(r.credited())));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND || e.getClickedBlock() == null) {
            return;
        }
        BlockPos pos = posOf(e.getClickedBlock());
        UUID owner = plugin.repo().ownerAt(pos);
        if (owner == null) {
            return;
        }
        Player player = e.getPlayer();
        if (player.isSneaking() && e.getItem() != null) {
            return; // allow sneak-placing blocks against a generator
        }
        e.setUseInteractedBlock(Event.Result.DENY);
        e.setUseItemInHand(Event.Result.DENY);
        if (!owner.equals(player.getUniqueId())) {
            plugin.messages().send(player, "not-yours");
            return;
        }
        plugin.gui().openUpgrade(player, pos);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> plugin.repo().ownerAt(posOf(b)) != null);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> plugin.repo().ownerAt(posOf(b)) != null);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        if (e.getBlocks().stream().anyMatch(b -> plugin.repo().ownerAt(posOf(b)) != null)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        if (e.getBlocks().stream().anyMatch(b -> plugin.repo().ownerAt(posOf(b)) != null)) {
            e.setCancelled(true);
        }
    }
}
