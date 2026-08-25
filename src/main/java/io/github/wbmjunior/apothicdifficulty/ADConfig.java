package io.github.wbmjunior.apothicdifficulty;

import java.util.List;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Server config. Every rule this mod applies is text in here.
 *
 * <p>Two extension points matter:
 * <ul>
 *   <li>{@code [attributes] bindings} maps player attributes to expression variables.
 *   <li>{@code [mob_scaling] scaling} maps mob attributes to scaling expressions.
 * </ul>
 * Both resolve attribute ids against the registry at runtime, so supporting a new stat —
 * a magic damage attribute, a dedicated defense stat, anything a future mod adds — is a
 * config line rather than a code change.
 */
public final class ADConfig {

    public static final ModConfigSpec SPEC;

    // general
    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.DoubleValue SEARCH_RADIUS;
    public static final ModConfigSpec.IntValue REFRESH_TICKS;
    public static final ModConfigSpec.BooleanValue SCALE_PEACEFUL;
    public static final ModConfigSpec.BooleanValue LOG_EVALUATIONS;
    public static final ModConfigSpec.IntValue SCALING_GENERATION;
    public static final ModConfigSpec.DoubleValue REFERENCE_HIT;
    public static final ModConfigSpec.DoubleValue EXPECTED_HIT_FRACTION;
    public static final ModConfigSpec.IntValue MITIGATION_ITERATIONS;

    // attributes -> variables
    public static final ModConfigSpec.ConfigValue<List<? extends String>> BINDINGS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> IGNORED_MODIFIERS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> CURSE_ADJUSTMENTS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> IGNORE_NEGATIVES_ON;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> DIFFICULTY_MULTIPLIERS;

    // expressions
    public static final ModConfigSpec.ConfigValue<String> OFFENSE_EXPRESSION;
    public static final ModConfigSpec.ConfigValue<String> DEFENSE_EXPRESSION;
    public static final ModConfigSpec.ConfigValue<String> POWER_EXPRESSION;
    public static final ModConfigSpec.ConfigValue<String> PLAYER_DIFFICULTY_EXPRESSION;
    public static final ModConfigSpec.ConfigValue<String> LOCAL_DIFFICULTY_EXPRESSION;

    // per-player accumulator
    public static final ModConfigSpec.ConfigValue<String> ACCRUAL_EXPRESSION;
    public static final ModConfigSpec.DoubleValue ACCRUAL_MIN;
    public static final ModConfigSpec.DoubleValue ACCRUAL_MAX;

    // permanent player refinements
    public static final ModConfigSpec.BooleanValue REFINEMENTS_ENABLED;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> REFINEMENTS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> SHARD_DROPS;
    public static final ModConfigSpec.BooleanValue SHARD_DROPS_NEED_PLAYER_KILL;

    // mob scaling
    public static final ModConfigSpec.ConfigValue<List<? extends String>> MOB_SCALING;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> SCALING_LIMITS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> TIER_THRESHOLDS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> TIER_OVERRIDES;
    public static final ModConfigSpec.ConfigValue<String> PROMOTION_CHANCE;
    public static final ModConfigSpec.DoubleValue MIN_DIFFICULTY;
    public static final ModConfigSpec.DoubleValue MAX_DIFFICULTY;

    private static final List<String> DEFAULT_BINDINGS = List.of(
            // vanilla offense
            "attack_damage = minecraft:generic.attack_damage = 1.0",
            "attack_speed = minecraft:generic.attack_speed = 4.0",
            // vanilla defense
            "armor = minecraft:generic.armor = 0.0",
            "armor_toughness = minecraft:generic.armor_toughness = 0.0",
            "max_health = minecraft:generic.max_health = 20.0",
            "knockback_resistance = minecraft:generic.knockback_resistance = 0.0",
            "movement_speed = minecraft:generic.movement_speed = 0.1",
            // apothic offense
            "crit_chance = apothic_attributes:crit_chance = 0.0",
            "crit_damage = apothic_attributes:crit_damage = 1.0",
            "armor_pierce = apothic_attributes:armor_pierce = 0.0",
            "armor_shred = apothic_attributes:armor_shred = 0.0",
            "prot_pierce = apothic_attributes:prot_pierce = 0.0",
            "prot_shred = apothic_attributes:prot_shred = 0.0",
            "life_steal = apothic_attributes:life_steal = 0.0",
            "current_hp_damage = apothic_attributes:current_hp_damage = 0.0",
            "fire_damage = apothic_attributes:fire_damage = 0.0",
            "cold_damage = apothic_attributes:cold_damage = 0.0",
            "projectile_damage = apothic_attributes:projectile_damage = 1.0",
            "arrow_damage = apothic_attributes:arrow_damage = 1.0",
            "arrow_velocity = apothic_attributes:arrow_velocity = 1.0",
            "draw_speed = apothic_attributes:draw_speed = 1.0",
            // apothic defense / sustain
            "dodge_chance = apothic_attributes:dodge_chance = 0.0",
            "ghost_health = apothic_attributes:ghost_health = 0.0",
            "overheal = apothic_attributes:overheal = 0.0",
            "healing_received = apothic_attributes:healing_received = 1.0"
    );

    /**
     * Left empty by default: exclusions are pack-specific, and guessing at ids nobody has
     * would be worse than leaving it to the diagnostic command to reveal the real ones.
     */
    private static final List<String> DEFAULT_IGNORED_MODIFIERS = List.of();

    /** Likewise empty; see {@code /apothicdifficulty modifiers}. */
    private static final List<String> DEFAULT_CURSE_ADJUSTMENTS = List.of();

    /**
     * Attributes on which negative modifiers are disregarded when measuring a player.
     *
     * <p>This is the general form of the curse problem, and it needs no list of ids. An item
     * that reduces your armour is almost always charging you for power granted elsewhere, and
     * a power-based system reading that reduction at face value would answer a deliberate
     * handicap with gentler mobs.
     *
     * <p>Scoped to the core survival and damage stats on purpose. Genuine trade-off gear does
     * exist — heavier armour that costs movement speed — and those trades belong in the
     * score; it is specifically the stats a curse targets that should not be believed. The
     * failure direction is deliberate too: disregarding a real drawback makes a player read
     * slightly stronger and the world slightly harder, which is the safer way to be wrong.
     */
    private static final List<String> DEFAULT_IGNORE_NEGATIVES_ON = List.of(
            "minecraft:generic.armor",
            "minecraft:generic.armor_toughness",
            "minecraft:generic.max_health",
            "minecraft:generic.attack_damage"
    );

    /**
     * How much the world's own difficulty setting counts.
     *
     * <p>Scaling that ignores the vanilla setting leaves the most obvious lever in the game
     * doing nothing, which is worth avoiding on principle and doubly so here: a server whose
     * mobs would not calm down when set to easy is what prompted this mod in the first place.
     *
     * <p>Peaceful is zero because hostile mobs do not persist there at all.
     */
    private static final List<String> DEFAULT_DIFFICULTY_MULTIPLIERS = List.of(
            "peaceful = 0.0",
            "easy = 0.6",
            "normal = 1.0",
            "hard = 1.35"
    );

    private static final String DEFAULT_OFFENSE =
            "(attack_damage + fire_damage + cold_damage) "
            + "* (1 + MIN(crit_chance, 1) * MAX(crit_damage - 1, 0)) "
            + "* CLAMP(attack_speed / 4, 0.5, 2.5) "
            + "+ 6 * (armor_pierce / 4 + armor_shred + prot_pierce / 4 + prot_shred) "
            + "+ 8 * life_steal + 40 * current_hp_damage "
            + "+ 2 * (projectile_damage - 1) + 2 * (arrow_damage - 1)";

    /**
     * Applied defence: real effective health, from the game's own mitigation maths, rather
     * than a guess built out of the raw armour number. {@code effective_health} already folds
     * in armour, toughness, protection enchantments, resistance and absorption.
     */
    private static final String DEFAULT_DEFENSE =
            "SOFTCAP(effective_health + ghost_health, 120, 0.4) / 20 "
            + "* (1 + MIN(dodge_chance, 0.75)) "
            + "* (1 + knockback_resistance / 4) "
            + "* (1 + MAX(healing_received - 1, 0) / 4 + overheal / 40)";

    private static final String DEFAULT_POWER = "SQRT(MAX(offense, 0.1) * MAX(defense, 0.1))";

    /** Per-player difficulty: mostly gear power, with a small floor from the accumulator. */
    /**
     * Logarithmic rather than linear. Power in a large pack spans orders of magnitude —
     * stacked gems and accessories put several hundred within reach — and any curve that
     * flattens leaves the whole top of that range indistinguishable. A log mapping keeps
     * differentiating forever while compressing the extremes, so it needs no ceiling of its
     * own; the per-tier limits below do the bounding instead.
     */
    private static final String DEFAULT_PLAYER_DIFFICULTY =
            "MAX(0, 38 * LOG(MAX(power, 1)) + accrued + 6)";

    /** What a mob at this spot is worth. Geography still matters, just far less than power. */
    private static final String DEFAULT_LOCAL_DIFFICULTY =
            "MAX(0, difficulty_multiplier * (player_difficulty "
            + "+ MIN(0.001 * distance_from_spawn, 12) "
            + "+ MIN(0.15 * depth_below_64, 20) "
            + "+ 3 * (local_players - 1)))";

    /**
     * A deliberately small drift so a long-lived world creeps up a little, capped hard by
     * {@code [accrual] max}. It is combat-agnostic on purpose: time spent building or
     * farming counts the same as time spent fighting, which is only fair if the total it
     * can ever contribute stays modest next to what gear does.
     */
    private static final String DEFAULT_ACCRUAL = "accrued + 0.0005";

    /**
     * The permanent track: what each heart is worth, as
     * {@code item_id = attribute_id = OPERATION = expression}.
     *
     * <p>The expression is in {@code count} - how many of that heart the player has taken -
     * and gives the <em>total</em> bonus rather than the step. That is what puts the shape of
     * the reward in the pack's hands: linear here, but {@code 20 * (1 - POW(0.97, count))}
     * would approach twenty and never arrive, and a {@code MIN} caps it outright.
     *
     * <p>Warding is capped because vanilla stops reading armour above 30 and a bonus that
     * silently does nothing is worse than one that visibly stops. The other three have no
     * ceiling but the attribute's own, which is where the slow, endless part of progression
     * lives: health runs to 1024, attack damage to 2048.
     */
    private static final List<String> DEFAULT_REFINEMENTS = List.of(
            "heart_of_vitality = minecraft:generic.max_health = ADD_VALUE = 2 * count",
            "heart_of_might = minecraft:generic.attack_damage = ADD_VALUE = 0.5 * count",
            "heart_of_warding = minecraft:generic.armor = ADD_VALUE = 0.5 * MIN(count, 20)",
            "heart_of_vampirism = apothic_attributes:life_steal = ADD_VALUE = 0.01 * count"
    );

    /**
     * Shard drops per tier, as {@code tier = chance = count}.
     *
     * <p>Deliberately thin at the bottom. A heart costs five shards, so at these rates the
     * first one is several hundred common kills away and every one after it is bought at the
     * same price - which is the point of an endless track. Elites and above are where the
     * grind actually turns over, so the reward follows the risk rather than the clock.
     */
    private static final List<String> DEFAULT_SHARD_DROPS = List.of(
            "common = 0.012 = 1",
            "elite = 0.08 = 1",
            "miniboss = 0.30 = 2",
            "boss = 1.0 = 4"
    );

    /**
     * Scaling is quadratic in level rather than linear, so the early and middle game stay
     * close to vanilla and the threat concentrates at the top of the curve, where the
     * ceilings in {@code [mob_scaling] limits} then stop it. With the defaults a zombie
     * runs from 20 HP / 3 damage at level 0 to its ceiling of 80 HP / 39 damage at 120.
     */
    /**
     * Rules are {@code tier = attribute_id = OPERATION = expression}.
     *
     * <p>Commons scale on the difficulty number alone and are meant to be outgrown: quadratic
     * so the early game stays near vanilla, then stopped by their ceilings. Elites and bosses
     * instead scale against the player directly — {@code player_effective_health} and
     * {@code player_offense} are in scope — so they stay proportionate at any power level and
     * never become either trivial or absurd.
     */
    private static final List<String> DEFAULT_MOB_SCALING = List.of(
            // commons: absolute, capped, outgrown by design
            "common = minecraft:generic.max_health = ADD_VALUE = 0.0069 * level + 0.00063 * level^2",
            "common = minecraft:generic.attack_damage = ADD_VALUE = 0.0052 * level + 0.00047 * level^2",
            "common = minecraft:generic.armor = ADD_VALUE = 0.004 * level + 0.00025 * level^2",
            "common = minecraft:generic.movement_speed = ADD_MULTIPLIED_BASE = MIN(0.0012 * level, 0.15)",
            "common = minecraft:generic.knockback_resistance = ADD_VALUE = MIN(0.002 * level, 0.3)",
            // elites: a real fight, sized against the player rather than the clock
            "elite = minecraft:generic.max_health = ADD_VALUE = MAX(0, 10 * player_offense - base_health)",
            "elite = minecraft:generic.attack_damage = ADD_VALUE = MAX(0, 0.055 * player_effective_health - base_damage)",
            "elite = minecraft:generic.armor = ADD_VALUE = MIN(0.01 * level, 10)",
            "elite = minecraft:generic.knockback_resistance = ADD_VALUE = MIN(0.004 * level, 0.6)",
            // minibosses: the same shape, weightier
            "miniboss = minecraft:generic.max_health = ADD_VALUE = MAX(0, 20 * player_offense - base_health)",
            "miniboss = minecraft:generic.attack_damage = ADD_VALUE = MAX(0, 0.075 * player_effective_health - base_damage)",
            "miniboss = minecraft:generic.armor = ADD_VALUE = MIN(0.02 * level, 14)",
            "miniboss = minecraft:generic.knockback_resistance = ADD_VALUE = MIN(0.006 * level, 0.8)",
            // bosses: keep pace indefinitely
            "boss = minecraft:generic.max_health = ADD_VALUE = MAX(0, 35 * player_offense - base_health)",
            "boss = minecraft:generic.attack_damage = ADD_VALUE = MAX(0, 0.105 * player_effective_health - base_damage)",
            "boss = minecraft:generic.armor = ADD_VALUE = MIN(0.03 * level, 18)"
    );

    /**
     * Ceilings, as 'attribute_id = maxAddedAsMultipleOfBase = maxAddedAbsolute'.
     *
     * <p>Health: a zombie's base 20 plus at most 3x that lands at 80. Damage: base 3 plus
     * at most 12x lands at 39. Mobs that start out large are held by the absolute column
     * instead, so a warden does not inherit a warden-sized multiple.
     */
    private static final List<String> DEFAULT_LIMITS = List.of(
            // commons stop here; past this point players simply outclass them
            "common = minecraft:generic.max_health = 3.0 = 200",
            "common = minecraft:generic.attack_damage = 12.0 = 40",
            "common = minecraft:generic.armor = 2.0 = 10",
            "common = minecraft:generic.movement_speed = 0.25 = 0.1",
            "common = minecraft:generic.knockback_resistance = 1.0 = 0.4",
            // elites and above are given far more room, since they track the player
            "elite = minecraft:generic.max_health = 12.0 = 1200",
            "elite = minecraft:generic.attack_damage = 10.0 = 90",
            "elite = minecraft:generic.armor = 3.0 = 14",
            "miniboss = minecraft:generic.max_health = 15.0 = 4000",
            "miniboss = minecraft:generic.attack_damage = 8.0 = 140",
            "miniboss = minecraft:generic.armor = 3.0 = 18",
            "boss = minecraft:generic.max_health = 20.0 = 12000",
            "boss = minecraft:generic.attack_damage = 6.0 = 220",
            "boss = minecraft:generic.armor = 3.0 = 22"
    );

    /**
     * Tiers are inferred from a mob's own base stats: a mod that ships a 400-health monster
     * has already declared what it is. The highest tier a mob qualifies for wins.
     */
    private static final List<String> DEFAULT_TIER_THRESHOLDS = List.of(
            "common = 0 = 0",
            "elite = 60 = 8",
            "miniboss = 150 = 16",
            "boss = 400 = 26"
    );

    /** Explicit classification for mobs whose stat line does not match their role. */
    private static final List<String> DEFAULT_TIER_OVERRIDES = List.of(
            "boss = #apothicdifficulty:bosses",
            "miniboss = #apothicdifficulty:minibosses",
            "elite = #apothicdifficulty:elites",
            "common = #apothicdifficulty:commons"
    );

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment("Apothic Difficulty — mob scaling driven by what players actually wear and wield.",
                  "Difficulty is computed from live attributes, so every gear mod that applies",
                  "attribute modifiers is accounted for automatically.")
                .push("general");
        ENABLED = b.comment("Master switch.").define("enabled", true);
        SEARCH_RADIUS = b
                .comment("Blocks to search for players when deciding a spawning mob's difficulty.")
                .defineInRange("playerSearchRadius", 96.0, 8.0, 512.0);
        REFRESH_TICKS = b
                .comment("Ticks between recomputing a player's power. Cached in between; mob spawns",
                         "read the cache, so this is the only place attributes are actually walked.")
                .defineInRange("refreshTicks", 40, 1, 1200);
        SCALE_PEACEFUL = b
                .comment("Also scale non-hostile mobs.")
                .define("scalePeacefulMobs", false);
        LOG_EVALUATIONS = b.comment("Debug logging. Very noisy.").define("logEvaluations", false);
        SCALING_GENERATION = b
                .comment("Bump this to re-scale mobs that already exist.",
                         "Mobs are scaled once and then left alone, so a tuning change otherwise",
                         "reaches new spawns only and the existing population keeps whatever it was",
                         "given - which after a fix means the old, wrong numbers persist in every",
                         "chunk already generated. Raising this number marks that population stale;",
                         "each mob is re-scaled the next time it ticks into range.")
                .defineInRange("scalingGeneration", 1, 0, 1000000);
        REFERENCE_HIT = b
                .comment("The hit size used to measure applied defence. Armour sheds a smaller",
                         "share of a big hit than a small one, so mitigation is only meaningful",
                         "against a stated damage value; 20 is roughly a heavy modded blow.")
                .defineInRange("referenceHit", 20.0, 1.0, 1000.0);
        EXPECTED_HIT_FRACTION = b
                .comment("The share of a player's effective health that one incoming hit is",
                         "assumed to represent. Mitigation is measured at the resulting hit size",
                         "rather than at a fixed reference, because armour sheds far less of a big",
                         "hit than a small one - and measuring small would overstate effective",
                         "health, which the scaling rules would then answer with bigger hits.",
                         "Roughly the midpoint of the elite and boss damage coefficients.")
                .defineInRange("expectedHitFraction", 0.10, 0.001, 1.0);
        MITIGATION_ITERATIONS = b
                .comment("Damped iterations used to settle on that hit size. Converges in three")
                .defineInRange("mitigationIterations", 4, 1, 20);
        b.pop();

        b.comment("Player attribute bindings: 'variable = attribute_id [= fallback]'.",
                  "Attributes that are not registered fall back, so entries for mods you do not",
                  "have are harmless. Add magic damage types or defense stats here as they appear.")
                .push("attributes");
        BINDINGS = b.defineList("bindings", DEFAULT_BINDINGS, o -> o instanceof String s && s.contains("="));
        IGNORED_MODIFIERS = b
                .comment("", "Attribute modifiers to leave out when measuring a player, as id",
                         "patterns ('*' wildcards allowed). Use this for items that exist to make",
                         "the game harder: they usually work by applying negative modifiers, which",
                         "a power-based system would read as weakness and answer with easier mobs -",
                         "turning the drawback into a discount.",
                         "Run '/apothicdifficulty modifiers <player>' to see the ids actually present.")
                .defineList("ignoredModifiers", DEFAULT_IGNORED_MODIFIERS, o -> o instanceof String);
        IGNORE_NEGATIVES_ON = b
                .comment("", "Attributes whose negative modifiers are disregarded when measuring a",
                         "player. Catches hardship items automatically, without naming any of them:",
                         "a curse that debuffs armour no longer reads as weakness and no longer earns",
                         "easier mobs. Leave empty to take every modifier at face value.")
                .defineList("ignoreNegativeModifiersOn", DEFAULT_IGNORE_NEGATIVES_ON,
                        o -> o instanceof String);
        DIFFICULTY_MULTIPLIERS = b
                .comment("", "Multiplier applied to local difficulty per vanilla difficulty setting.",
                         "Referenced by expressions as 'difficulty_multiplier'; the raw setting is",
                         "also available as 'vanilla_difficulty' (0 peaceful to 3 hard).")
                .defineList("difficultyMultipliers", DEFAULT_DIFFICULTY_MULTIPLIERS,
                        o -> o instanceof String s && s.contains("="));
        CURSE_ADJUSTMENTS = b
                .comment("", "Difficulty added when a modifier id is present: 'id_pattern = amount'.",
                         "The counterpart to the list above: having excluded a hardship item from the",
                         "power maths, this is where you make it raise difficulty as intended.")
                .defineList("curseAdjustments", DEFAULT_CURSE_ADJUSTMENTS,
                        o -> o instanceof String s && s.contains("="));
        b.pop();

        b.comment("Expressions.",
                  "Functions: MIN MAX CLAMP IF FLOOR CEIL ROUND ABS SQRT POW LOG EXP SIGN",
                  "           SOFTCAP(value, softCap, rateAfter)",
                  "Operators: + - * / % ^ < <= > >= == != && ||")
                .push("expressions");
        OFFENSE_EXPRESSION = b
                .comment("Offensive power. Variables: all [attributes] bindings.")
                .define("offense", DEFAULT_OFFENSE);
        DEFENSE_EXPRESSION = b
                .comment("Defensive power. Variables: all [attributes] bindings, plus applied",
                         "defence: armor_value, armor_mitigation, protection_mitigation,",
                         "resistance_mitigation, total_mitigation, absorption, effective_health,",
                         "damage_taken, reference_hit.")
                .define("defense", DEFAULT_DEFENSE);
        POWER_EXPRESSION = b
                .comment("Combined score; ~1.0 for an unequipped player.",
                         "Adds: offense, defense.")
                .define("power", DEFAULT_POWER);
        PLAYER_DIFFICULTY_EXPRESSION = b
                .comment("One player's difficulty. Adds: power, offense, defense, accrued,",
                         "                              health, y, distance_from_spawn, depth_below_64.")
                .define("playerDifficulty", DEFAULT_PLAYER_DIFFICULTY);
        LOCAL_DIFFICULTY_EXPRESSION = b
                .comment("Difficulty for a mob at a position. Adds: player_difficulty (weighted mean",
                         "of nearby players), power, local_players, distance_from_spawn,",
                         "depth_below_64, y, moon_phase, day_time, world_day,",
                         "vanilla_difficulty (0-3) and difficulty_multiplier.")
                .define("localDifficulty", DEFAULT_LOCAL_DIFFICULTY);
        b.pop();

        b.comment("The per-player accumulator: a stored number updated once per second.",
                  "Referenced by expressions as 'accrued'. Set to just 'accrued' to freeze it.")
                .push("accrual");
        ACCRUAL_EXPRESSION = b
                .comment("Variables: accrued, power, offense, defense, health, y.")
                .define("perSecond", DEFAULT_ACCRUAL);
        ACCRUAL_MIN = b.defineInRange("min", 0.0, -10000.0, 10000.0);
        ACCRUAL_MAX = b.comment("Ceiling on the playtime contribution. Kept small on purpose.")
                .defineInRange("max", 20.0, -10000.0, 10000.0);
        b.pop();

        b.comment("Permanent stat gains a player buys with heart shards, and keeps.",
                  "Everything else this mod measures can be taken off again; this is the one",
                  "track that only goes up. The bonuses are ordinary attribute modifiers, so a",
                  "refined player reads as a stronger player and the world scales to match.",
                  "To stop them counting toward difficulty, add 'apothicdifficulty:refinement/*'",
                  "to [attributes] ignoredModifiers.")
                .push("refinements");
        REFINEMENTS_ENABLED = b
                .comment("Master switch for hearts, shards and their drops.")
                .define("enabled", true);
        REFINEMENTS = b
                .comment("", "'item_id = attribute_id = OPERATION = expression'.",
                         "The expression is in 'count', the number of that heart the player has",
                         "consumed, and yields the total bonus rather than the step - so the shape",
                         "of the reward is yours: '2 * count' is linear, '0.5 * MIN(count, 20)' caps,",
                         "and '20 * (1 - POW(0.97, count))' approaches twenty without reaching it.",
                         "A heart whose next step would add nothing is refused rather than eaten.",
                         "item_id is the path of one of this mod's heart items; lines naming",
                         "anything else are ignored, as are lines for attributes you do not have.")
                .defineList("refinements", DEFAULT_REFINEMENTS,
                        o -> o instanceof String s2 && s2.contains("="));
        SHARD_DROPS = b
                .comment("", "Heart shard drops, as 'tier = chance = count'. Chance is 0 to 1.",
                         "Tiers are the same ones mob scaling uses, so reclassifying a mob moves",
                         "its drop rate with it and a pack full of new monsters is already covered.",
                         "Only hostile mobs drop shards.")
                .defineList("shardDrops", DEFAULT_SHARD_DROPS,
                        o -> o instanceof String s2 && s2.contains("="));
        SHARD_DROPS_NEED_PLAYER_KILL = b
                .comment("", "Require a player to have landed the killing blow. Off means mob farms",
                         "and environmental deaths pay out too.")
                .define("shardsRequirePlayerKill", true);
        b.pop();

        b.comment("Mob scaling: 'attribute_id = OPERATION = expression'.",
                  "OPERATION is ADD_VALUE, ADD_MULTIPLIED_BASE or ADD_MULTIPLIED_TOTAL.",
                  "Expression variables: level (the local difficulty) and base_value.",
                  "Unregistered attributes are skipped, so lines for absent mods are harmless.")
                .push("mob_scaling");
        MOB_SCALING = b.defineList("scaling", DEFAULT_MOB_SCALING, o -> o instanceof String s && s.contains("="));
        SCALING_LIMITS = b
                .comment("", "Ceilings on how far each attribute may be pushed:",
                         "  'attribute_id = maxAddedAsMultipleOfBase = maxAddedAbsolute'",
                         "The lower of the two bounds wins. This is what stops a common mob from",
                         "becoming a boss: it grows to its ceiling and stops, and player progression",
                         "outpaces it from there. Attributes with no entry are uncapped.")
                .defineList("limits", DEFAULT_LIMITS, o -> o instanceof String s && s.contains("="));
        TIER_THRESHOLDS = b
                .comment("", "Automatic tier detection: 'tier = minBaseHealth = minBaseDamage'.",
                         "A mob takes the highest tier it qualifies for. Because this reads the mob's",
                         "own base stats it covers every mod without anyone maintaining a list.")
                .defineList("tierThresholds", DEFAULT_TIER_THRESHOLDS,
                        o -> o instanceof String s && s.contains("="));
        TIER_OVERRIDES = b
                .comment("", "Explicit tiers: 'tier = entity_id' or 'tier = #entity_tag'.",
                         "Checked before the thresholds, for mobs whose stat line misrepresents them.")
                .defineList("tierOverrides", DEFAULT_TIER_OVERRIDES,
                        o -> o instanceof String s && s.contains("="));
        PROMOTION_CHANCE = b
                .comment("", "Chance for a mob to spawn one tier above its classification, as an",
                         "expression in 'level'. This is the composition lever: at high difficulty the",
                         "occasional ordinary mob arrives as something that actually deserves attention,",
                         "which keeps a dangerous world without inflating every stat block.",
                         "Set to '0' to disable.")
                .define("promotionChance", "MIN(0.00035 * level, 0.05)");
        MIN_DIFFICULTY = b.comment("Hard floor for local difficulty.")
                .defineInRange("minDifficulty", 0.0, -10000.0, 10000.0);
        MAX_DIFFICULTY = b
                .comment("Hard ceiling for local difficulty. Deliberately high: the per-tier limits",
                         "are what bound mob stats, so difficulty itself is free to keep rising and",
                         "stay meaningful at the top of the power range.")
                .defineInRange("maxDifficulty", 1000.0, -10000.0, 10000.0);
        b.pop();

        SPEC = b.build();
    }

    private ADConfig() {}
}
