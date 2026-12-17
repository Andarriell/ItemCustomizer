package fr.andariell.itemcustomizer.brewing;

import java.util.Locale;
import java.util.Map;

/** Couleur d'une boisson dans recipes.yml : un nom (RED, BRIGHT_RED...) ou un code « ff8800 ». */
public final class BrewColor {

    /** Noms acceptés par TheBrewingProject 3.3.3 (ColorUtil). */
    private static final Map<String, Integer> NAMES = Map.ofEntries(
            Map.entry("WHITE", 0xFFFFFF), Map.entry("SILVER", 0xC0C0C0), Map.entry("GRAY", 0x808080),
            Map.entry("BLACK", 0x000000), Map.entry("RED", 0xFF0000), Map.entry("MAROON", 0x800000),
            Map.entry("YELLOW", 0xFFFF00), Map.entry("OLIVE", 0x808000), Map.entry("LIME", 0x00FF00),
            Map.entry("GREEN", 0x008000), Map.entry("AQUA", 0x00FFFF), Map.entry("TEAL", 0x008080),
            Map.entry("BLUE", 0x0000FF), Map.entry("NAVY", 0x000080), Map.entry("FUCHSIA", 0xFF00FF),
            Map.entry("PURPLE", 0x800080), Map.entry("ORANGE", 0xFFA500), Map.entry("PINK", 0xFF00FF),
            Map.entry("BRIGHT_GRAY", 0xC0C0C0), Map.entry("BRIGHT_RED", 0xFF0000), Map.entry("DARK_RED", 0x800000));

    private BrewColor() {
    }

    /** Couleur (0xRRGGBB), ou null si TheBrewingProject la refuserait. */
    public static Integer read(String raw) {
        if (raw == null) return null;
        String s = raw.replace("&", "").replace("#", "").toUpperCase(Locale.ROOT);
        Integer named = NAMES.get(s);
        if (named != null) return named;
        if (s.length() < 6) return null;
        s = s.substring(0, 6);
        return s.chars().allMatch(c -> Character.digit(c, 16) >= 0) ? Integer.valueOf(s, 16) : null;
    }

    public static String write(int rgb) {
        return String.format("%06x", rgb & 0xFFFFFF);
    }
}
