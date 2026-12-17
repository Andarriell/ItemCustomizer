package fr.andariell.itemcustomizer.brewing;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Effet de potion d'une recette : « speed/0-1/30-60 » (amplificateur puis durée en secondes, chacun fixe ou tiré au
 * hasard entre deux bornes). L'amplificateur est celui du jeu : 0 = niveau I.
 *
 * @param type identifiant de l'effet, sans « minecraft: »
 */
public record BrewEffect(String type, int minAmplifier, int maxAmplifier, int minSeconds, int maxSeconds) {

    private static final Pattern RANGE = Pattern.compile("(\\d{1,6})(?:[-;](\\d{1,6}))?");
    /** Effets immédiats : leur seconde valeur est un amplificateur, pas une durée. */
    private static final java.util.Set<String> INSTANT = java.util.Set.of("instant_health", "instant_damage", "heal",
            "harm", "saturation");

    /** Null si la ligne est illisible ou {@linkplain #reversed à l'envers}. Une durée absente (effet immédiat) vaut 0. */
    public static BrewEffect read(String raw) {
        BrewEffect e = parse(raw);
        return e == null || e.isReversed() ? null : e;
    }

    /**
     * Pour un effet aux bornes inversées (« poison/1-0/20-0 »), le même remis à l'endroit ; null sinon.
     * TheBrewingProject charge ces effets sans rien dire, mais son tirage au hasard plante quand on boit la boisson.
     */
    public static BrewEffect reversed(String raw) {
        BrewEffect e = parse(raw);
        return e == null || !e.isReversed() ? null : new BrewEffect(e.type,
                Math.min(e.minAmplifier, e.maxAmplifier), Math.max(e.minAmplifier, e.maxAmplifier),
                Math.min(e.minSeconds, e.maxSeconds), Math.max(e.minSeconds, e.maxSeconds));
    }

    private boolean isReversed() {
        return minAmplifier > maxAmplifier || minSeconds > maxSeconds;
    }

    private static BrewEffect parse(String raw) {
        String[] parts = raw.strip().split("/");
        String type = parts[0].toLowerCase(Locale.ROOT);
        if (type.isEmpty() || parts.length > 3) return null;
        int[] first = parts.length > 1 ? range(parts[1]) : new int[]{0, 0};
        int[] second = parts.length > 2 ? range(parts[2]) : null;
        if (first == null || parts.length > 2 && second == null) return null;
        if (second != null) return new BrewEffect(type, first[0], first[1], second[0], second[1]);
        if (parts.length == 1 || isInstant(type)) return new BrewEffect(type, first[0], first[1], 0, 0);
        return new BrewEffect(type, 0, 0, first[0], first[1]);
    }

    private static int[] range(String s) {
        Matcher m = RANGE.matcher(s);
        if (!m.matches()) return null;
        int min = Integer.parseInt(m.group(1));
        return new int[]{min, m.group(2) == null ? min : Integer.parseInt(m.group(2))};
    }

    public static boolean isInstant(String type) {
        return INSTANT.contains(type);
    }

    public String raw() {
        String amplifier = minAmplifier == maxAmplifier ? String.valueOf(minAmplifier) : minAmplifier + "-" + maxAmplifier;
        if (isInstant(type)) return type + "/" + amplifier;
        return type + "/" + amplifier + "/" + (minSeconds == maxSeconds ? String.valueOf(minSeconds)
                : minSeconds + "-" + maxSeconds);
    }
}
