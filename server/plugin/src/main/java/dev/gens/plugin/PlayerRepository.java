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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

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
    /** Single writer thread: snapshots are encoded on the main thread and written strictly in submit order. */
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Gens-Saver");
        t.setDaemon(false);
        return t;
    });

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
                String fn = f.getFileName().toString();
                try {
                    // The identity is the file name; a missing or different uuid inside the file means corruption.
                    UUID expected = UUID.fromString(fn.substring(0, fn.length() - ".dat".length()));
                    PlayerState s = PlayerCodec.decode(Files.readString(f, StandardCharsets.UTF_8), plugin.gameConfig(), expected);
                    all.put(s.uuid(), s);
                    index(s);
                } catch (IOException | CodecException | IllegalArgumentException e) {
                    plugin.getLogger().log(Level.WARNING, "quarantining corrupt player file " + fn, e);
                    quarantine(f);
                }
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "cannot list players dir", e);
        }
    }

    /** Keeps the bad file for inspection (it would otherwise be overwritten by a fresh default record). */
    private void quarantine(Path f) {
        try {
            Files.move(f, f.resolveSibling(f.getFileName() + ".corrupt-" + System.currentTimeMillis()),
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "could not quarantine " + f.getFileName(), e);
        }
    }

    /** After a config reload: drop generators whose tier no longer exists and fix the block index. */
    void dropUnknownTiers() {
        for (PlayerState s : all.values()) {
            if (s.gens().removeIf(g -> plugin.gameConfig().tier(g.tier()) == null)) {
                reindex(s);
            }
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

    /** Encode on the calling (main) thread, write on the single saver thread (FIFO, so never out of order). */
    void saveAsync(PlayerState s) {
        String data = PlayerCodec.encode(s);
        UUID id = s.uuid();
        try {
            writer.execute(() -> write(id, data));
        } catch (RejectedExecutionException e) {
            write(id, data); // shutting down: write inline
        }
    }

    /** Synchronous save; only call after {@link #shutdown()} or when no async save for this player can be queued. */
    void saveNow(PlayerState s) {
        write(s.uuid(), PlayerCodec.encode(s));
    }

    /** Drains queued async saves (so a later synchronous save is always the newest). */
    void shutdown() {
        writer.shutdown();
        try {
            if (!writer.awaitTermination(30, TimeUnit.SECONDS)) {
                plugin.getLogger().warning("saver did not finish in 30s");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private synchronized void write(UUID id, String data) {
        Path target = dir.resolve(id + ".dat");
        Path tmp = dir.resolve(id + ".dat.tmp");
        try {
            // Write + fsync the temp file, then atomically replace: after a crash or power loss the target is
            // either the complete old file or the complete new one.
            try (java.nio.channels.FileChannel ch = java.nio.channels.FileChannel.open(tmp,
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.WRITE,
                    java.nio.file.StandardOpenOption.TRUNCATE_EXISTING)) {
                ch.write(java.nio.ByteBuffer.wrap(data.getBytes(StandardCharsets.UTF_8)));
                ch.force(true);
            }
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "failed to save " + id, e);
        }
    }
}
