package dev.gens.plugin;

import dev.gens.core.BlockPos;
import dev.gens.core.PlayerState;
import dev.gens.core.RemoveResult;
import dev.gens.core.Result;
import dev.gens.core.Status;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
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

    private boolean owned(Block b) {
        return plugin.repo().ownerAt(posOf(b)) != null;
    }

    /**
     * Phase 1 (HIGH): validate only, no state change. Cancels on any rule violation so the player keeps the
     * item. Other plugins (protection) may still cancel afterwards; nothing is registered yet, so no ghost.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlaceCheck(BlockPlaceEvent e) {
        ItemStack item = e.getItemInHand();
        int tier = plugin.items().tierOf(item);
        if (tier < 1) {
            return;
        }
        Player player = e.getPlayer();
        if (player.getGameMode() != GameMode.SURVIVAL) {
            e.setCancelled(true);
            plugin.messages().send(player, "survival-only");
            return;
        }
        PlayerState s = plugin.repo().get(player.getUniqueId());
        if (s == null) {
            e.setCancelled(true);
            return;
        }
        Status st = plugin.economy().canPlace(s, tier, plugin.items().levelOf(item), posOf(e.getBlockPlaced()),
                plugin.items().ownerOf(item), plugin.items().epochOf(item));
        if (st != Status.OK) {
            e.setCancelled(true);
            denyPlace(player, s, st);
        }
    }

    private void denyPlace(Player player, PlayerState s, Status st) {
        switch (st) {
            case CAP_REACHED -> plugin.messages().send(player, "cap-reached",
                    Messages.p("count", s.gens().size()),
                    Messages.p("cap", dev.gens.core.Formulas.genCap(plugin.gameConfig(), s.prestigeCount())));
            case OCCUPIED -> plugin.messages().send(player, "occupied");
            case FOREIGN_ITEM -> plugin.messages().send(player, "item-foreign");
            case STALE_ITEM -> plugin.messages().send(player, "item-stale");
            default -> plugin.messages().send(player, "item-invalid");
        }
    }

    /**
     * Phase 2 (MONITOR, ignoreCancelled): the event is final and not cancelled, so the block really is placed.
     * Only now is the generator registered in core. If core refuses (state changed in the same tick), the block
     * is reverted and the item returned, so a block can never exist without a record or vice versa.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlaceCommit(BlockPlaceEvent e) {
        ItemStack item = e.getItemInHand();
        int tier = plugin.items().tierOf(item);
        if (tier < 1) {
            return;
        }
        Player player = e.getPlayer();
        PlayerState s = plugin.repo().get(player.getUniqueId());
        int level = plugin.items().levelOf(item);
        BlockPos pos = posOf(e.getBlockPlaced());
        Result r = s == null ? new Result(Status.NOT_FOUND, 0)
                : plugin.economy().place(s, tier, level, pos, plugin.items().ownerOf(item), plugin.items().epochOf(item));
        if (!r.ok()) {
            e.getBlockReplacedState().update(true, false);
            if (s != null) {
                player.getInventory().addItem(plugin.items().create(tier, level, s.uuid(), s.prestigeCount()));
                denyPlace(player, s, r.status());
            }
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
        dev.gens.core.Generator g = s == null ? null : dev.gens.core.Economy.find(s, pos);
        if (g != null && e.getBlock().getType() != plugin.style(g.tier()).block()) {
            // Ghost record (block was replaced by something else): drop the record, never mint an item from it.
            plugin.economy().remove(s, pos);
            plugin.repo().indexRemove(pos);
            return;
        }
        RemoveResult r = s == null ? null : plugin.economy().remove(s, pos);
        e.setDropItems(false);
        e.setExpToDrop(0);
        plugin.repo().indexRemove(pos);
        if (r != null && r.ok()) {
            ItemStack back = plugin.items().create(r.generator().tier(), r.generator().level(), s.uuid(), s.prestigeCount());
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

    /** Wither, enderman, falling block, sheep etc. changing a block. Cancel for generator positions. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent e) {
        if (owned(e.getBlock())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBurn(BlockBurnEvent e) {
        if (owned(e.getBlock())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockFade(BlockFadeEvent e) {
        if (owned(e.getBlock())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockForm(BlockFormEvent e) {
        if (owned(e.getBlock())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFluidFlow(BlockFromToEvent e) {
        if (owned(e.getToBlock())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> plugin.repo().ownerAt(posOf(b)) != null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> plugin.repo().ownerAt(posOf(b)) != null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        if (e.getBlocks().stream().anyMatch(b -> plugin.repo().ownerAt(posOf(b)) != null)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        if (e.getBlocks().stream().anyMatch(b -> plugin.repo().ownerAt(posOf(b)) != null)) {
            e.setCancelled(true);
        }
    }
}
