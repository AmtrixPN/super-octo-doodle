package dev.gens.core;

import java.util.Iterator;

/** Stateless rules service over a {@link GameConfig}. All state changes to players go through here. */
public final class Economy {
    private final GameConfig config;

    public Economy(GameConfig config) {
        this.config = config;
    }

    public GameConfig config() {
        return config;
    }

    /** Pays the tier price. The plugin hands out the item on OK. */
    public Result buy(PlayerState p, int tierId) {
        Tier t = config.tier(tierId);
        if (t == null) {
            return new Result(Status.INVALID_TIER, 0);
        }
        if (p.balance() < t.price()) {
            return new Result(Status.INSUFFICIENT_FUNDS, t.price());
        }
        p.setBalance(p.balance() - t.price());
        return new Result(Status.OK, t.price());
    }

    /**
     * Checks the stamp carried by a generator item: the item must have been issued to this player (owner) and
     * during their current prestige epoch (prestigeCount). Items from before a prestige are worthless.
     * A null owner (unstamped item) is rejected as foreign.
     */
    public Status checkItemStamp(PlayerState p, java.util.UUID itemOwner, int itemEpoch) {
        if (itemOwner == null || !itemOwner.equals(p.uuid())) {
            return Status.FOREIGN_ITEM;
        }
        if (itemEpoch != p.prestigeCount()) {
            return Status.STALE_ITEM;
        }
        return Status.OK;
    }

    /**
     * Non-mutating pre-check for a stamped placement (used at event priority HIGH so the plugin can cancel
     * before other plugins have the final say; the real {@link #place} runs at MONITOR once not cancelled).
     */
    public Status canPlace(PlayerState p, int tierId, int level, BlockPos pos, java.util.UUID itemOwner, int itemEpoch) {
        Status st = checkItemStamp(p, itemOwner, itemEpoch);
        if (st != Status.OK) {
            return st;
        }
        if (config.tier(tierId) == null) {
            return Status.INVALID_TIER;
        }
        if (level < 0 || level > config.maxLevel()) {
            return Status.INVALID_LEVEL;
        }
        if (p.gens().size() >= Formulas.genCap(config, p.prestigeCount())) {
            return Status.CAP_REACHED;
        }
        if (find(p, pos) != null) {
            return Status.OCCUPIED;
        }
        return Status.OK;
    }

    /** Stamp-checked placement: rejects items of another player or of an earlier prestige epoch. */
    public Result place(PlayerState p, int tierId, int level, BlockPos pos, java.util.UUID itemOwner, int itemEpoch) {
        Status st = canPlace(p, tierId, level, pos, itemOwner, itemEpoch);
        if (st != Status.OK) {
            return new Result(st, 0);
        }
        p.gens().add(new Generator(pos, tierId, level, 0.0));
        return new Result(Status.OK, 0);
    }

    /** Unstamped placement (admin/simulation use). Plugin item placement must use the stamped overload. */
    public Result place(PlayerState p, int tierId, int level, BlockPos pos) {
        if (config.tier(tierId) == null) {
            return new Result(Status.INVALID_TIER, 0);
        }
        if (level < 0 || level > config.maxLevel()) {
            return new Result(Status.INVALID_LEVEL, 0);
        }
        if (p.gens().size() >= Formulas.genCap(config, p.prestigeCount())) {
            return new Result(Status.CAP_REACHED, 0);
        }
        if (find(p, pos) != null) {
            return new Result(Status.OCCUPIED, 0);
        }
        p.gens().add(new Generator(pos, tierId, level, 0.0));
        return new Result(Status.OK, 0);
    }

    /** Removes the generator at pos, auto-selling its buffer. */
    public RemoveResult remove(PlayerState p, BlockPos pos) {
        Generator g = find(p, pos);
        if (g == null) {
            return new RemoveResult(Status.NOT_FOUND, null, 0);
        }
        long credited = sellValue(p, g);
        credit(p, credited);
        for (Iterator<Generator> it = p.gens().iterator(); it.hasNext(); ) {
            if (it.next() == g) {
                it.remove();
                break;
            }
        }
        return new RemoveResult(Status.OK, g, credited);
    }

    public Result upgrade(PlayerState p, BlockPos pos) {
        Generator g = find(p, pos);
        if (g == null) {
            return new Result(Status.NOT_FOUND, 0);
        }
        if (g.level() >= config.maxLevel()) {
            return new Result(Status.MAX_LEVEL, 0);
        }
        long cost = Formulas.upgradeCost(config, config.tier(g.tier()), g.level());
        if (p.balance() < cost) {
            return new Result(Status.INSUFFICIENT_FUNDS, cost);
        }
        p.setBalance(p.balance() - cost);
        g.setLevel(g.level() + 1);
        return new Result(Status.OK, cost);
    }

    /** Sells every buffer. Multiplier applied, floored once at the end. */
    public SellResult sell(PlayerState p) {
        double mult = Formulas.prestigeMultiplier(config, p.prestigePoints());
        double raw = 0;
        int sold = 0;
        for (Generator g : p.gens()) {
            double items = Math.floor(g.buffer());
            if (items >= 1.0) {
                raw += items * config.tier(g.tier()).sellValue();
                sold++;
            }
        }
        long amount = (long) Math.floor(raw * mult);
        if (sold == 0 || amount <= 0) {
            return new SellResult(Status.NOTHING_TO_SELL, 0, 0, mult);
        }
        for (Generator g : p.gens()) {
            g.setBuffer(g.buffer() - Math.floor(g.buffer()));
        }
        credit(p, amount);
        return new SellResult(Status.OK, amount, sold, mult);
    }

    public SellResult sellOne(PlayerState p, BlockPos pos) {
        Generator g = find(p, pos);
        double mult = Formulas.prestigeMultiplier(config, p.prestigePoints());
        if (g == null) {
            return new SellResult(Status.NOT_FOUND, 0, 0, mult);
        }
        long amount = sellValue(p, g);
        if (amount <= 0) {
            return new SellResult(Status.NOTHING_TO_SELL, 0, 0, mult);
        }
        g.setBuffer(g.buffer() - Math.floor(g.buffer()));
        credit(p, amount);
        return new SellResult(Status.OK, amount, 1, mult);
    }

    public PrestigePreview previewPrestige(PlayerState p) {
        int gain = Formulas.prestigeGain(config, p.runEarned());
        double oldM = Formulas.prestigeMultiplier(config, p.prestigePoints());
        double newM = Formulas.prestigeMultiplier(config, p.prestigePoints() + gain);
        return new PrestigePreview(gain, oldM, newM, gain >= 1);
    }

    public PrestigeResult prestige(PlayerState p) {
        PrestigePreview pv = previewPrestige(p);
        if (!pv.available()) {
            return new PrestigeResult(Status.PRESTIGE_NOT_READY, 0, pv.oldMultiplier(), pv.oldMultiplier());
        }
        p.setPrestigePoints(p.prestigePoints() + pv.gain());
        p.setPrestigeCount(p.prestigeCount() + 1);
        p.setBalance(config.startBalance());
        p.setRunEarned(0);
        p.gens().clear();
        return new PrestigeResult(Status.OK, pv.gain(), pv.oldMultiplier(), pv.newMultiplier());
    }

    public static Generator find(PlayerState p, BlockPos pos) {
        for (Generator g : p.gens()) {
            if (g.pos().equals(pos)) {
                return g;
            }
        }
        return null;
    }

    private long sellValue(PlayerState p, Generator g) {
        double mult = Formulas.prestigeMultiplier(config, p.prestigePoints());
        double raw = Math.floor(g.buffer()) * config.tier(g.tier()).sellValue();
        return (long) Math.floor(raw * mult);
    }

    private void credit(PlayerState p, long amount) {
        p.setBalance(Money.add(p.balance(), amount));
        p.setRunEarned(Money.add(p.runEarned(), amount));
        p.setLifetimeEarned(Money.add(p.lifetimeEarned(), amount));
    }
}
