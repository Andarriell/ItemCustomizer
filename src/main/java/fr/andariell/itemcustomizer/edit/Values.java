package fr.andariell.itemcustomizer.edit;

import net.kyori.adventure.key.Key;
import org.bukkit.Color;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Lecture des valeurs écrites par le joueur (nombres, identifiants, couleurs). Tout est borné ici : une valeur hors
 * limites ou mal formée donne null, et le menu explique ce qui est attendu.
 */
public final class Values {

    /** Identifiant Minecraft « espace:chemin », comme minecraft:diamond ou monpack:epee_feu. */
    private static final Pattern KEY = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    private Values() {
    }

    public static Integer integer(String raw, int min, int max) {
        try {
            int v = Integer.parseInt(raw.strip());
            return v < min || v > max ? null : v;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Nombre décimal, avec un point ou une virgule (« 1,5 »). NaN et l'infini sont refusés. */
    public static Double decimal(String raw, double min, double max) {
        try {
            double v = Double.parseDouble(raw.strip().replace(',', '.'));
            return !Double.isFinite(v) || v < min || v > max ? null : v;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Identifiant ; sans « espace: », c'est celui de Minecraft (« diamond » = minecraft:diamond). */
    public static Key key(String raw) {
        String s = raw.strip().toLowerCase(Locale.ROOT);
        if (s.startsWith("#")) return null; // un tag, pas un identifiant
        if (s.indexOf(':') < 0) s = "minecraft:" + s;
        if (s.length() > 128 || !KEY.matcher(s).matches()) return null;
        // Valide pour Minecraft, mais aucun modèle légitime n'a de segment vide, « . » ou « .. » : on les refuse pour
        // qu'une valeur saisie ne puisse jamais ressembler à un chemin de fichier si elle est réutilisée ailleurs.
        for (String segment : s.substring(s.indexOf(':') + 1).split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) return null;
        }
        return Key.key(s);
    }

    /** Couleur : « #ff8800 », « ff8800 » ou « 255 136 0 » (espaces, virgules ou points-virgules). */
    public static Color color(String raw) {
        String s = raw.strip();
        if (s.startsWith("#")) s = s.substring(1);
        if (s.length() == 6 && s.chars().allMatch(c -> Character.digit(c, 16) >= 0)) {
            return Color.fromRGB(Integer.parseInt(s, 16));
        }
        String[] parts = s.split("[\\s,;]+");
        if (parts.length != 3) return null;
        Integer r = integer(parts[0], 0, 255), g = integer(parts[1], 0, 255), b = integer(parts[2], 0, 255);
        return r == null || g == null || b == null ? null : Color.fromRGB(r, g, b);
    }

    /** Effet réglé : durée en ticks (-1 = permanent), amplificateur (niveau - 1) et chance de 0 à 1. */
    public record EffectSpec(int ticks, int amplifier, float chance) {
    }

    public static final int MAX_EFFECT_SECONDS = 3600, MAX_EFFECT_LEVEL = 255;

    /** « 30 s », « 1,5 s » ou « infini » pour une durée en ticks (-1 = permanent). */
    public static String duration(int ticks) {
        return ticks < 0 ? "infini" : number(ticks / 20.0) + " s";
    }

    /** Durée lisible : « 0.5 s », « 45 s », « 2 min 30 s », « 1 h 05 min ». */
    public static String time(double seconds) {
        if (seconds < 60) return number(Math.round(seconds * 100) / 100.0) + " s";
        long total = Math.round(seconds);
        long h = total / 3600, m = total % 3600 / 60, s = total % 60;
        StringBuilder b = new StringBuilder();
        if (h > 0) b.append(h).append(" h");
        if (m > 0) b.append(b.isEmpty() ? "" : " ").append(h > 0 && m < 10 ? "0" + m : String.valueOf(m)).append(" min");
        if (s > 0) b.append(b.isEmpty() ? "" : " ").append(s).append(" s");
        return b.toString();
    }

    /** Durée en ticks (20 par seconde), comme {@link #time}. */
    public static String ticks(long ticks) {
        return time(ticks / 20.0);
    }

    public static String hex(Color c) {
        return String.format("#%06x", c.asRGB());
    }

    /** Nombre affiché sans « .0 » inutile : 2 et non 2.0, mais 1.5. */
    public static String number(double v) {
        return v == Math.rint(v) && Math.abs(v) < 1e9 ? String.valueOf((long) v) : String.valueOf(v);
    }
}
