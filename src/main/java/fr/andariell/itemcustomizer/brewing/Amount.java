package fr.andariell.itemcustomizer.brewing;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ingrédient et sa quantité, écrits « sugar/2 ». La clé est gardée telle qu'elle est dans le fichier ; {@link #id}
 * donne sa forme comparable (« Sugar_Cane » et « minecraft:sugar_cane » sont le même ingrédient).
 */
public record Amount(String key, int amount) {

    public static final int MAX = 999;

    private static final Pattern WITH_AMOUNT = Pattern.compile("(.+)/([^/]+)");

    /** Null si la quantité n'est pas un nombre. */
    public static Amount read(String raw) {
        Matcher m = WITH_AMOUNT.matcher(raw);
        if (!m.matches()) return new Amount(raw, 1);
        try {
            return new Amount(m.group(1), Integer.parseInt(m.group(2)));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public String raw() {
        return key + "/" + amount;
    }

    public String id() {
        return id(key);
    }

    public static String id(String key) {
        // Les identifiants MythicMobs distinguent les majuscules, les autres non.
        String k = key.regionMatches(true, 0, "mythic:", 0, 7) ? "mythic:" + key.substring(7)
                : key.toLowerCase(java.util.Locale.ROOT);
        return k.startsWith("minecraft:") ? k.substring("minecraft:".length()) : k;
    }
}
