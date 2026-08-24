package io.github.wbmjunior.apothicdifficulty.tier;

/**
 * How much of the difficulty budget a mob is allowed to absorb.
 *
 * <p>Tiers exist because a single ceiling cannot serve both ends of the curve. A common mob
 * should reach a modest cap and then be visibly outgrown; something billed as a boss should
 * keep pace with the player indefinitely. Splitting them lets ordinary mobs become scenery
 * for a well-geared player without the world losing its teeth.
 */
public enum MobTier {
    COMMON("common"),
    ELITE("elite"),
    MINIBOSS("miniboss"),
    BOSS("boss");

    private final String id;

    MobTier(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static MobTier byId(String raw) {
        String needle = raw.trim().toLowerCase(java.util.Locale.ROOT);
        for (MobTier tier : values()) {
            if (tier.id.equals(needle)) return tier;
        }
        return null;
    }

    /** The next tier up, used when a mob is promoted. Bosses do not promote. */
    public MobTier promoted() {
        return switch (this) {
            case COMMON -> ELITE;
            case ELITE -> MINIBOSS;
            case MINIBOSS, BOSS -> BOSS;
        };
    }
}
