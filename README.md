# Apothic Difficulty

Mob difficulty that scales from **what players actually wear and wield**, not from how long
they have been logged in or how far they have walked.

Difficulty is computed from a player's *live attributes*. Because essentially every gear mod
applies its bonuses as attribute modifiers, this automatically accounts for Apotheosis
affixes and gems, curios, jewellery, relics and spellbooks — without knowing anything about
the mods that added them.

## Why

Playtime is a poor proxy for power: a player who spends their evenings building a base is not
better equipped than one who spent it raiding a dungeon, but time-based scaling punishes them
identically. Distance is worse still — walking 20,000 blocks does not make anyone stronger.

## How it works

1. Each player's attributes are read into an **offense** and a **defense** score, combined
   into a single **power** value (~1.0 for an unequipped player).
2. Power becomes that player's **difficulty**, on a softcapped curve.
3. A mob spawning near players gets a **local difficulty** from the weighted mean of theirs,
   plus optional contributions from distance, depth, and group size.
4. Configured **scaling rules** turn that number into attribute modifiers on the mob.
5. **Ceilings** cap every attribute, as the lower of a multiple of the mob's own base value
   and a flat maximum.

That last step is what keeps a common mob a common mob. A zombie grows from 20 HP / 3 damage
to a ceiling of 80 HP / 39 damage and stops there; past that point player progression
outpaces it by design. Scaling is quadratic in difficulty, so the early and middle game stay
close to vanilla and the threat concentrates at the top of the curve.

## Refinement

Everything above measures gear, and gear can be taken off again. **Refinement** is the other
half: a slow, additive track that only ever goes up, and never ends.

Hostile mobs drop **Heart Shards** at a rate set by the same tier they were scaled as — thin
from commons, reliable from bosses. Four shards and a gold ingot make a **Dormant Heart**,
which does nothing at all until a **smithing table** refines it. What it becomes depends on
the block you spend:

| Material | Heart | Grants |
| --- | --- | --- |
| Iron Block | Heart of Vitality | +2 max health |
| Diamond Block | Heart of Might | +0.5 attack damage |
| Emerald Block | Heart of Warding | +0.5 armour, to a cap of +10 |
| Gold Block | Heart of Vampirism | +1% life steal |

A shard goes in the template slot, the dormant heart in the middle, the block on the right.
Eat the result and the bonus is yours permanently: it survives death, it cannot be stolen
with your inventory, and there is no limit but the attribute's own — health runs to 1024 and
attack damage to 2048, which is thousands of hearts away.

Warding is the exception, and deliberately so: vanilla stops reading armour past 30, so a
bonus beyond that would silently do nothing. A heart whose next step would add nothing is
refused rather than eaten.

The bonuses are ordinary attribute modifiers, which means **the world notices**. A player who
has refined forty hearts reads as a stronger player and gets a harder world, exactly as if
they had found better armour — the reward is real, but it is not free. A pack that would
rather it were free can exclude the whole track from the power maths with
`ignoredModifiers = ["apothicdifficulty:refinement/*"]`.

What each heart grants is config, not code:

```toml
[refinements]
refinements = [
    "heart_of_vitality = minecraft:generic.max_health = ADD_VALUE = 2 * count",
]
```

The expression is in `count` — how many of that heart the player has taken — and gives the
*total*, not the step, so the shape of the reward is yours. `2 * count` is linear,
`0.5 * MIN(count, 20)` caps, and `20 * (1 - POW(0.97, count))` climbs toward twenty forever
without ever arriving.

Counts are stored per player and the modifiers are rebuilt from them on every login and every
respawn, so editing the config retunes hearts players have already eaten.

## Configuration

Everything lives in `config/apothicdifficulty-server.toml`, and everything is text:

- `[attributes] bindings` — `variable = attribute_id [= fallback]`. Names the variables that
  expressions can use. Attributes belonging to mods you do not have fall back harmlessly, so
  the list is safe to extend with any attribute from any mod.
- `[expressions]` — `offense`, `defense`, `power`, `playerDifficulty`, `localDifficulty`.
- `[mob_scaling] scaling` — `attribute_id = OPERATION = expression`, with `level` and
  `base_value` in scope.
- `[mob_scaling] limits` — `attribute_id = maxAddedAsMultipleOfBase = maxAddedAbsolute`.
- `[refinements] refinements` — `item_id = attribute_id = OPERATION = expression`, with
  `count` in scope.
- `[refinements] shardDrops` — `tier = chance = count`.

Expression functions: `MIN MAX CLAMP IF FLOOR CEIL ROUND ABS SQRT POW LOG EXP SIGN` and
`SOFTCAP(value, softCap, rateAfter)` for diminishing returns.
Operators: `+ - * / % ^ < <= > >= == != && ||`.

## Commands

- `/apothicdifficulty here` — local difficulty at your position
- `/apothicdifficulty player <name>` — that player's offense, defense, power and difficulty
- `/apothicdifficulty reload` — recompile expressions after editing the config

The player readout also lists the hearts that player has refined.

Requires [Apothic Attributes](https://modrinth.com/mod/apothic-attributes). Because refinement
adds registered items, clients need this mod installed too.

## License

LGPL-3.0-only. See [LICENSE.md](LICENSE.md) and [COPYING](COPYING). By Wesley and Claude.
