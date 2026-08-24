package io.github.wbmjunior.apothicdifficulty.scaling;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.github.wbmjunior.apothicdifficulty.ApothicDifficulty;
import net.minecraft.resources.ResourceLocation;

/**
 * A ceiling on how far one attribute may be scaled.
 *
 * <p>The cap is the smaller of two bounds:
 * <ul>
 *   <li>a multiple of the mob's own base value, which keeps scaling proportionate — a
 *       zombie and a warden are both allowed to grow, but not to the same absolute place;
 *   <li>a flat maximum, which stops mobs that already start out huge from running away.
 * </ul>
 *
 * <p>This is what keeps a common mob a common mob: it grows to a defined ceiling and no
 * further, so player progression eventually outpaces it by design rather than by accident.
 */
public final class ScalingLimit {

    private final double multipleOfBase;
    private final double absolute;

    private ScalingLimit(double multipleOfBase, double absolute) {
        this.multipleOfBase = multipleOfBase;
        this.absolute = absolute;
    }

    /** Parses {@code attribute_id = multipleOfBase = absoluteMax}. */
    public static Optional<Map.Entry<ResourceLocation, ScalingLimit>> parse(String line) {
        String[] parts = line.split("=");
        if (parts.length < 3) {
            ApothicDifficulty.LOGGER.warn("Ignoring malformed scaling limit: '{}'", line);
            return Optional.empty();
        }
        ResourceLocation id = ResourceLocation.tryParse(parts[0].trim());
        if (id == null) {
            ApothicDifficulty.LOGGER.warn("Bad attribute id in scaling limit: '{}'", line);
            return Optional.empty();
        }
        try {
            double mult = Double.parseDouble(parts[1].trim());
            double abs = Double.parseDouble(parts[2].trim());
            return Optional.of(Map.entry(id, new ScalingLimit(mult, abs)));
        } catch (NumberFormatException e) {
            ApothicDifficulty.LOGGER.warn("Bad number in scaling limit '{}'", line);
            return Optional.empty();
        }
    }

    public static Map<ResourceLocation, ScalingLimit> parseAll(List<? extends String> lines) {
        Map<ResourceLocation, ScalingLimit> out = new HashMap<>();
        for (String line : lines) {
            parse(line).ifPresent(e -> out.put(e.getKey(), e.getValue()));
        }
        return out;
    }

    /** Clamps an added amount against both bounds, preserving sign. */
    public double clamp(double amount, double baseValue) {
        double byBase = Math.abs(baseValue) * multipleOfBase;
        double ceiling = Math.min(byBase, absolute);
        if (amount >= 0) {
            return Math.min(amount, ceiling);
        }
        return Math.max(amount, -ceiling);
    }

    public double multipleOfBase() {
        return multipleOfBase;
    }

    public double absolute() {
        return absolute;
    }
}
