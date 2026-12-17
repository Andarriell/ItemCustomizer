package fr.andariell.itemcustomizer.brewing;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Texte « ratée/bonne/excellente » des recettes de TheBrewingProject. La lecture suit exactement ses règles
 * (QualityData, 3.3.3) : « / » sépare les qualités sauf dans une balise fermante, et un antislash protège le caractère
 * suivant. Un texte écrit ici est donc relu à l'identique là-bas, même s'il contient un « / » (« 50/50 »).
 */
public final class QualityText {

    private static final Pattern CLOSING_TAG = Pattern.compile("^[!?#]?[a-z0-9_-]*>|^[!?#]?[a-z0-9_-]*:.*>");

    private QualityText() {
    }

    /** Valeur de chaque qualité, ou null si le texte n'en a ni une ni trois (TheBrewingProject le refuserait). */
    public static Quality<String> read(String raw) {
        if (raw == null) return null;
        List<String> parts = split(raw);
        return switch (parts.size()) {
            case 1 -> Quality.same(parts.getFirst());
            case 3 -> new Quality<>(parts.get(0), parts.get(1), parts.get(2));
            default -> null;
        };
    }

    public static String write(Quality<String> q) {
        if (q.uniform()) return escape(q.bad());
        return escape(q.bad()) + "/" + escape(q.good()) + "/" + escape(q.excellent());
    }

    private static List<String> split(String s) {
        List<String> out = new ArrayList<>();
        StringBuilder part = new StringBuilder();
        boolean escaping = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (escaping) {
                escaping = false;
                part.append(c);
            } else if (c == '\\') {
                escaping = true;
            } else if (c != '/' || i > 0 && i < s.length() - 1 && closesTag(s, i)) {
                part.append(c);
            } else {
                out.add(part.toString());
                part.setLength(0);
            }
        }
        out.add(part.toString());
        return out;
    }

    private static boolean closesTag(String s, int slash) {
        return slash > 0 && s.charAt(slash - 1) == '<' && CLOSING_TAG.matcher(s.substring(slash + 1)).find();
    }

    private static String escape(String s) {
        StringBuilder out = new StringBuilder(s.length() + 4);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' || c == '/' && !closesTag(s, i)) out.append('\\');
            out.append(c);
        }
        // Un « < » final suivi du séparateur serait pris pour le début d'une balise fermante.
        if (s.endsWith("<")) out.append(' ');
        return out.toString();
    }
}
