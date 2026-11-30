package dev.gens.plugin;

import dev.gens.core.BlockPos;
import dev.gens.core.CodecException;
import dev.gens.core.Generator;
import dev.gens.core.PlayerCodec;
import dev.gens.core.PlayerState;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Bukkit;

/**
 * Holds every known player (loaded from plugins/Gens/players/*.dat at startup) so leaderboards include
 * offline players and placed blocks of offline owners stay protected. Files are written atomically
 * (temp file + ATOMIC_MOVE).
 */
final class PlayerRepository {
    private final GensPlugin plugin;
    private final Path dir;
    private final Map<UUID, PlayerState> all = new ConcurrentHashMap<>();
    private final Map<BlockPos, UUID> blockOwners = new ConcurrentHashMap<>();

    PlayerRepository(GensPlugin plugin, Path dir) {
        this.plugin = plugin;
        this.dir = dir;
    }

    void loadAll() {
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "cannot create players dir", e);
            return;
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.dat")) {
            for (Path f : ds) {
                try {
                    PlayerState s = PlayerCodec.decode(Files.readString(f, StandardCharsets.UTF_8), plugin.gameConfig());
                    all.put(s.uuid(), s);
                    index(s);
                } catch (IOException | CodecException e) {
                    plugin.getLogger().log(Level.WARNING, "skipping corrupt player file " + f.getFileName(), e);
                }
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "cannot list players dir", e);
        }
    }

    PlayerState get(UUID id) {
        return all.get(id);
    }

    PlayerState getOrCreate(UUID id, String name) {
        return all.computeIfAbsent(id, k -> PlayerState.create(k, name, plugin.gameConfig()));
    }

    Collection<PlayerState> all() {
        return all.values();
    }

    UUID ownerAt(BlockPos pos) {
        return blockOwners.get(pos);
    }

    void index(PlayerState s) {
        for (Generator g : s.gens()) {
            blockOwners.put(g.pos(), s.uuid());
        }
    }

    void indexAdd(BlockPos pos, UUID owner) {
        blockOwners.put(pos, owner);
    }

    void indexRemove(BlockPos pos) {
        blockOwners.remove(pos);
    }

    /** Rebuild index entries for one player (after prestige clears gens or validation drops some). */
    void reindex(PlayerState s) {
        blockOwners.values().removeIf(u -> u.equals(s.uuid()));
        index(s);
    }

    /** Encode on the calling (main) thread, write on an async thread. */
    void saveAsync(PlayerState s) {
        String data = PlayerCodec.encode(s);
        UUID id = s.uuid();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> write(id, data));
    }

    void saveNow(PlayerState s) {
        write(s.uuid(), PlayerCodec.encode(s));
    }

    private synchronized void write(UUID id, String data) {
        Path target = dir.resolve(id + ".dat");
        Path tmp = dir.resolve(id + ".dat.tmp");
        try {
            Files.writeString(tmp, data, StandardCharsets.UTF_8);
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "failed to save " + id, e);
        }
    }
}
