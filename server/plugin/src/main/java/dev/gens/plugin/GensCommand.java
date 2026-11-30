package dev.gens.plugin;

import dev.gens.core.Leaderboard;
import dev.gens.core.Money;
import dev.gens.core.PlayerState;
import dev.gens.core.PrestigePreview;
import dev.gens.core.SellResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** /gens, /sell, /prestige, /baltop, /prestigetop. Game rules are all in core. */
final class GensCommand implements CommandExecutor, TabCompleter {
    private final GensPlugin plugin;

    GensCommand(GensPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Messages m = plugin.messages();
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "gens" -> {
                if (args.length > 0) {
                    admin(sender, args);
                    return true;
                }
                Player p = playerOnly(sender);
                if (p != null) {
                    plugin.gui().openShop(p);
                }
            }
            case "sell" -> {
                Player p = playerOnly(sender);
                if (p == null) {
                    return true;
                }
                PlayerState s = plugin.repo().get(p.getUniqueId());
                if (s == null) {
                    return true;
                }
                SellResult r = plugin.economy().sell(s);
                if (r.ok()) {
                    m.send(p, "sold", Messages.p("amount", Money.full(r.amount())), Messages.p("count", r.gensSold()),
                            Messages.p("mult", Messages.mult(r.multiplier())));
                } else {
                    m.send(p, "nothing-to-sell");
                }
            }
            case "prestige" -> {
                Player p = playerOnly(sender);
                if (p == null) {
                    return true;
                }
                PlayerState s = plugin.repo().get(p.getUniqueId());
                if (s == null) {
                    return true;
                }
                PrestigePreview pv = plugin.economy().previewPrestige(s);
                if (!pv.available()) {
                    m.send(p, "prestige-not-ready",
                            Messages.p("needed", Money.full(plugin.gameConfig().minPrestigeEarned())),
                            Messages.p("have", Money.full(s.runEarned())));
                } else {
                    plugin.gui().openPrestige(p);
                }
            }
            case "baltop" -> top(sender, true);
            case "prestigetop" -> top(sender, false);
            default -> { return false; }
        }
        return true;
    }

    private void top(CommandSender sender, boolean balance) {
        Messages m = plugin.messages();
        int n = plugin.getConfig().getInt("leaderboard-size", 10);
        var rows = balance
                ? Leaderboard.topBalance(plugin.repo().all(), n)
                : Leaderboard.topPrestige(plugin.repo().all(), n);
        sender.sendMessage(m.raw(balance ? "baltop-header" : "prestigetop-header"));
        if (rows.isEmpty()) {
            sender.sendMessage(m.raw("top-empty"));
            return;
        }
        int rank = 1;
        for (Leaderboard.Entry e : rows) {
            sender.sendMessage(m.raw(balance ? "baltop-line" : "prestigetop-line",
                    Messages.p("rank", rank++), Messages.p("name", e.name()),
                    Messages.p("value", balance ? Money.full(e.value()) : Long.toString(e.value()))));
        }
    }

    private void admin(CommandSender sender, String[] args) {
        Messages m = plugin.messages();
        if (!sender.hasPermission("gens.admin")) {
            m.send(sender, "no-permission");
            return;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> {
                try {
                    plugin.loadSettings();
                    plugin.messages().send(sender, "admin-reloaded");
                } catch (RuntimeException ex) {
                    sender.sendMessage(Messages.mm("<red>Reload failed: " + ex.getMessage()));
                }
            }
            case "give" -> {
                if (args.length < 3) {
                    m.send(sender, "usage-admin");
                    return;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    m.send(sender, "unknown-player", Messages.p("name", args[1]));
                    return;
                }
                int tier;
                int level = 0;
                try {
                    tier = Integer.parseInt(args[2]);
                    if (args.length > 3) {
                        level = Integer.parseInt(args[3]);
                    }
                } catch (NumberFormatException ex) {
                    m.send(sender, "bad-number", Messages.p("value", args[2]));
                    return;
                }
                if (plugin.gameConfig().tier(tier) == null) {
                    m.send(sender, "bad-tier", Messages.p("value", args[2]));
                    return;
                }
                level = Math.max(0, Math.min(plugin.gameConfig().maxLevel(), level));
                PlayerState ts = plugin.repo().get(target.getUniqueId());
                if (ts == null) {
                    m.send(sender, "unknown-player", Messages.p("name", args[1]));
                    return;
                }
                target.getInventory().addItem(plugin.items().create(tier, level, ts.uuid(), ts.prestigeCount()));
                m.send(sender, "admin-gave", Messages.c("name", plugin.items().displayName(tier, level)),
                        Messages.p("player", target.getName()));
            }
            case "setbal" -> {
                if (args.length < 3) {
                    m.send(sender, "usage-admin");
                    return;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                PlayerState s = target == null ? null : plugin.repo().get(target.getUniqueId());
                if (s == null) {
                    m.send(sender, "unknown-player", Messages.p("name", args[1]));
                    return;
                }
                long amount;
                try {
                    amount = Math.max(0, Math.min(Money.MAX, Long.parseLong(args[2])));
                } catch (NumberFormatException ex) {
                    m.send(sender, "bad-number", Messages.p("value", args[2]));
                    return;
                }
                s.setBalance(amount);
                m.send(sender, "admin-setbal", Messages.p("player", target.getName()),
                        Messages.p("amount", Money.full(amount)));
            }
            default -> m.send(sender, "usage-admin");
        }
    }

    private Player playerOnly(CommandSender sender) {
        if (sender instanceof Player p) {
            return p;
        }
        plugin.messages().send(sender, "players-only");
        return null;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!command.getName().equalsIgnoreCase("gens") || !sender.hasPermission("gens.admin")) {
            return out;
        }
        if (args.length == 1) {
            for (String s : List.of("give", "reload", "setbal")) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    out.add(s);
                }
            }
        } else if (args.length == 2 && !args[0].equalsIgnoreCase("reload")) {
            Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            for (int i = 1; i <= plugin.tierCount(); i++) {
                out.add(Integer.toString(i));
            }
        }
        return out;
    }
}
