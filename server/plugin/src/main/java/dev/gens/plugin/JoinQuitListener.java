package dev.gens.plugin;

import dev.gens.core.PlayerState;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

final class JoinQuitListener implements Listener {
    private final GensPlugin plugin;

    JoinQuitListener(GensPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player player = e.getPlayer();
        PlayerRepository repo = plugin.repo();
        boolean fresh = repo.get(player.getUniqueId()) == null;
        PlayerState s = repo.getOrCreate(player.getUniqueId(), player.getName());
        s.setName(player.getName());

        int dropped = plugin.validateGens(s); // loaded chunks only: never force-loads on join
        if (dropped > 0) {
            plugin.messages().send(player, "gens-dropped", Messages.p("count", dropped));
        }

        long now = System.currentTimeMillis() / 1000L;
        long offline = plugin.production().catchUp(s, now);
        if (fresh) {
            plugin.messages().send(player, "welcome-new", Messages.p("balance", s.balance()));
        } else if (offline > 60 && !s.gens().isEmpty()) {
            plugin.messages().send(player, "welcome-back", Messages.p("time", formatDuration(offline)));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        PlayerState s = plugin.repo().get(e.getPlayer().getUniqueId());
        if (s != null) {
            s.setLastSeenEpochSec(System.currentTimeMillis() / 1000L);
            plugin.repo().saveAsync(s); // state stays in memory for leaderboards and block protection
        }
    }

    private static String formatDuration(long seconds) {
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        return h > 0 ? h + "h " + m + "m" : m + "m";
    }
}
