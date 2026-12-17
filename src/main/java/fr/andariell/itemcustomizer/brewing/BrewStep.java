package fr.andariell.itemcustomizer.brewing;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Étape d'une recette : une vue sur la table du fichier. Seuls les champs réglés changent, les autres sont gardés.
 */
public final class BrewStep {

    public enum Kind {
        COOK("Cuire", "cook-time", "time", "cook-time"),
        MIX("Mélanger", "mix-time", "mix-time", "time"),
        DISTILL("Distiller", null),
        AGE("Vieillir", "age-years", "age-years", "time");

        public final String label;
        /** Champ où l'on écrit la durée (null : étape sans durée). */
        private final String timeKey;
        /** Champs où TheBrewingProject la cherche, dans son ordre. */
        private final List<String> readKeys;

        Kind(String label, String timeKey, String... readKeys) {
            this.label = label;
            this.timeKey = timeKey;
            this.readKeys = List.of(readKeys);
        }

        /** Se fait dans un chaudron, avec des ingrédients. */
        public boolean cauldron() {
            return this == COOK || this == MIX;
        }
    }

    public static final int MAX_RUNS = 100, MAX_TIME = 1000;

    private final Map<String, Object> map;

    BrewStep(Map<String, Object> map) {
        this.map = map;
    }

    /** Null si le type est absent ou inconnu. */
    public Kind kind() {
        try {
            return Kind.valueOf(String.valueOf(map.get("type")).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Durée en minutes de cuisson ou en années de vieillissement ; null si absente ou illisible. */
    public Double time(BrewTime.Units units) {
        Kind k = kind();
        if (k == null || k.timeKey == null) return null;
        long unit = k == Kind.AGE ? units.agingYear() : units.cookingMinute();
        for (String key : k.readKeys) {
            if (map.containsKey(key)) return BrewTime.read(map.get(key), unit, units);
        }
        return null;
    }

    public void time(double value) {
        Kind k = kind();
        if (k == null || k.timeKey == null) return;
        for (String key : k.readKeys) if (!key.equals(k.timeKey)) map.remove(key);
        map.put(k.timeKey, BrewRecipe.number(value));
    }

    /** Passages dans l'alambic ; 0 si la valeur du fichier n'est pas un entier positif. */
    public int runs() {
        return map.get("runs") instanceof Integer i && i > 0 ? i : 0;
    }

    public void runs(int n) {
        map.put("runs", n);
    }

    /** Contenu du chaudron (water, lava, snow, brew), ou null si la recette n'en demande pas un précis. */
    public String cauldron() {
        return text("cauldron-type");
    }

    public void cauldron(String type) {
        put("cauldron-type", type);
    }

    /** Bois du tonneau ; null si absent. */
    public String barrel() {
        return text("barrel-type");
    }

    public void barrel(String type) {
        put("barrel-type", type);
    }

    private String text(String key) {
        Object v = map.get(key);
        return v == null ? null : v.toString().toLowerCase(Locale.ROOT);
    }

    private void put(String key, Object value) {
        if (value == null) map.remove(key);
        else map.put(key, value);
    }

    /** Ingrédients lisibles ; {@link #unreadable} compte les autres. */
    public List<Amount> ingredients() {
        List<Amount> out = new ArrayList<>();
        for (Object o : list()) {
            Amount a = o instanceof String s ? Amount.read(s) : null;
            if (a != null) out.add(a);
        }
        return out;
    }

    /** Lignes d'ingrédient que TheBrewingProject ne saura pas lire (quantité qui n'est pas un nombre...). */
    public long unreadable() {
        return list().size() - ingredients().size();
    }

    private List<?> list() {
        return map.get("ingredients") instanceof List<?> l ? l : List.of();
    }

    private void ingredients(List<Amount> next) {
        List<Object> raw = new ArrayList<>();
        for (Amount a : next) raw.add(a.raw());
        map.put("ingredients", raw);
    }

    /** Quantité demandée de cet ingrédient (0 : aucun). */
    public int amount(String key) {
        String id = Amount.id(key);
        return ingredients().stream().filter(a -> a.id().equals(id)).mapToInt(Amount::amount).sum();
    }

    /** Règle la quantité d'un ingrédient, en l'ajoutant au besoin ; 0 le retire. */
    public void amount(String key, int amount) {
        String id = Amount.id(key);
        List<Amount> next = new ArrayList<>();
        boolean found = false;
        for (Amount a : ingredients()) {
            if (!a.id().equals(id)) {
                next.add(a);
            } else if (!found) { // en double dans le fichier : TheBrewingProject additionne, on n'en garde qu'une ligne
                found = true;
                if (amount > 0) next.add(new Amount(a.key(), Math.min(amount, Amount.MAX)));
            }
        }
        if (!found && amount > 0) next.add(new Amount(key, Math.min(amount, Amount.MAX)));
        ingredients(next);
    }

    /** Change le type en gardant ce qui a encore un sens (les ingrédients entre cuire et mélanger). */
    void become(Kind next) {
        Kind old = kind();
        if (old == next) return;
        List<?> ingredients = list();
        String cauldron = cauldron();
        map.clear();
        map.put("type", next.name().toLowerCase(Locale.ROOT));
        switch (next) {
            case COOK, MIX -> {
                map.put(next.timeKey, next == Kind.COOK ? 3 : 1);
                map.put("cauldron-type", old != null && old.cauldron() && cauldron != null ? cauldron : "water");
                map.put("ingredients", new ArrayList<>(ingredients));
            }
            case DISTILL -> map.put("runs", 1);
            case AGE -> {
                map.put(next.timeKey, 2);
                map.put("barrel-type", "any");
            }
        }
    }
}
