package dev.gens.core;

/** Outcome codes for {@link Economy} operations. The plugin maps these to messages.yml keys. */
public enum Status {
    OK,
    INVALID_TIER,
    INVALID_LEVEL,
    INSUFFICIENT_FUNDS,
    CAP_REACHED,
    OCCUPIED,
    NOT_FOUND,
    MAX_LEVEL,
    NOTHING_TO_SELL,
    PRESTIGE_NOT_READY,
    /** Generator item belongs to another player. */
    FOREIGN_ITEM,
    /** Generator item was issued before the owner's latest prestige. */
    STALE_ITEM
}
