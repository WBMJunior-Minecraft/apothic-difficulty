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

## Configuration

Everything lives in `config/apothicdifficulty-server.toml`, and everything is text:

- `[attributes] bindings` — `variable = attribute_id [= fallback]`. Names the variables that
  expressions can use. Attributes belonging to mods you do not have fall back harmlessly, so
  the list is safe to extend with any attribute from any mod.
- `[expressions]` — `offense`, `defense`, `power`, `playerDifficulty`, `localDifficulty`.
- `[mob_scaling] scaling` — `attribute_id = OPERATION = expression`, with `level` and
  `base_value` in scope.
- `[mob_scaling] limits` — `attribute_id = maxAddedAsMultipleOfBase = maxAddedAbsolute`.

Expression functions: `MIN MAX CLAMP IF FLOOR CEIL ROUND ABS SQRT POW LOG EXP SIGN` and
`SOFTCAP(value, softCap, rateAfter)` for diminishing returns.
Operators: `+ - * / % ^ < <= > >= == != && ||`.

## Commands

- `/apothicdifficulty here` — local difficulty at your position
- `/apothicdifficulty player <name>` — that player's offense, defense, power and difficulty
- `/apothicdifficulty reload` — recompile expressions after editing the config

Requires [Apothic Attributes](https://modrinth.com/mod/apothic-attributes). MIT licensed.
