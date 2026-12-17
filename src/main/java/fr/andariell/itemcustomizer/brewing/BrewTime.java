package fr.andariell.itemcustomizer.brewing;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Durées des recettes : un nombre (de minutes de cuisson ou d'années de vieillissement selon l'étape), ou une durée
 * composée comme « 5min 30s ». Même lecture que TheBrewingProject (TimeUtil, 3.3.3).
 */
public final class BrewTime {

    /** Durée réelle, en ticks, d'une minute de cuisson et d'une année de vieillissement (config de TheBrewingProject). */
    public record Units(long cookingMinute, long agingYear) {
        public static final Units DEFAULT = new Units(1200, 24000);

        public Units {
            if (cookingMinute <= 0 || agingYear <= 0) throw new IllegalArgumentException("unité de temps invalide");
        }
    }

    private static final Pattern NUMBER = Pattern.compile("\\d+(|\\.\\d+)");
    private static final Pattern COMPOUND = Pattern.compile("^((\\d+t)|(\\d+s)|(\\d+min)|(\\d+h)|(\\d+d)|(\\d+w)|(\\d+y)"
            + "|\\d+cmin|\\d+ay| )+$");

    private record Part(Pattern pattern, long ticks) {
        Part(String suffix, long ticks) {
            this(Pattern.compile("(\\d+)" + suffix), ticks);
        }
    }

    private static final long DAY = 20L * 3600 * 24;
    private static final List<Part> PARTS = List.of(new Part("t", 1), new Part("s", 20), new Part("min", 1200),
            new Part("h", 72_000), new Part("d", DAY), new Part("w", 7 * DAY), new Part("y", 365 * DAY));

    private BrewTime() {
    }

    /** Durée exprimée en {@code unit} ticks (une minute de cuisson, une année), ou null si elle est illisible. */
    public static Double read(Object raw, long unit, Units units) {
        if (raw == null) return null;
        String s = raw.toString();
        if (NUMBER.matcher(s).matches()) return Double.parseDouble(s);
        if (!COMPOUND.matcher(s).matches()) return null;
        try {
            long ticks = amount("(\\d+)cmin", s) * units.cookingMinute() + amount("(\\d+)ay", s) * units.agingYear();
            for (Part p : PARTS) ticks += amount(p.pattern(), s) * p.ticks();
            return (double) ticks / unit;
        } catch (NumberFormatException e) {
            return null; // nombre démesuré
        }
    }

    private static long amount(String regex, String s) {
        return amount(Pattern.compile(regex), s);
    }

    private static long amount(Pattern p, String s) {
        Matcher m = p.matcher(s);
        return m.find() ? Long.parseLong(m.group(1)) : 0;
    }
}
