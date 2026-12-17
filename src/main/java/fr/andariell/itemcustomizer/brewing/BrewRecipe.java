package fr.andariell.itemcustomizer.brewing;

import org.bukkit.NamespacedKey;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Recette de TheBrewingProject en cours d'édition. Elle garde la table du fichier et n'en change que ce qui est réglé :
 * un champ que l'éditeur ne connaît pas (événements, modèle, item de remplacement...) est réécrit tel quel.
 */
public final class BrewRecipe {

    public static final String NAME = "potion-attributes.name", COLOR = "potion-attributes.color",
            LORE = "potion-attributes.lore", GLINT = "potion-attributes.glint",
            BREW_INFO = "potion-attributes.append-brew-info-lore", EFFECTS = "effects", DIFFICULTY = "brew-difficulty";
    public static final int MAX_STEPS = 9, MAX_EFFECTS = 18;
    public static final double MAX_DIFFICULTY = 100, MAX_MODIFIER = 100;

    /** Champs que les menus savent régler ; les autres sont signalés comme « gardés tels quels ». */
    private static final Set<String> EDITED = Set.of(NAME, COLOR, LORE, GLINT, BREW_INFO, EFFECTS, DIFFICULTY,
            "messages.action-bar", "messages.title", "messages.message", "steps");

    private final String id;
    private final Map<String, Object> data;

    public BrewRecipe(String id, Map<String, Object> data) {
        this.id = id;
        this.data = nested(RecipeFile.copy(data));
    }

    /** Recette neuve : une cuisson de trois minutes dans l'eau, sans ingrédient pour l'instant. */
    public static BrewRecipe blank(String id, String name) {
        BrewRecipe r = new BrewRecipe(id, Map.of());
        r.difficulty(1);
        r.text(COLOR, Quality.same(BrewColor.write(0xFFA500)));
        r.text(NAME, Quality.same(name));
        r.addStep(BrewStep.Kind.COOK);
        return r;
    }

    /** « modifiers.alcohol: 3 » vaut « modifiers: {alcohol: 3} » pour TheBrewingProject : une seule forme ici. */
    private static Map<String, Object> nested(Map<String, Object> flat) {
        Map<String, Object> out = new LinkedHashMap<>();
        flat.forEach((k, v) -> {
            if (k.indexOf('.') > 0) put(out, k, v);
            else out.put(k, v);
        });
        return out;
    }

    public String id() {
        return id;
    }

    /** Copie du contenu, à écrire dans le fichier. */
    public Map<String, Object> data() {
        return RecipeFile.copy(data);
    }

    // ------------------------------------------------------------------ accès par chemin

    private Object get(String path) {
        Object v = data;
        for (String part : path.split("\\.")) {
            if (!(v instanceof Map<?, ?> m)) return null;
            v = m.get(part);
        }
        return v;
    }

    /** {@code value} null retire le champ, et la table qui le contenait si elle devient vide. */
    @SuppressWarnings("unchecked") // toutes les tables viennent de RecipeFile.copy ou d'ici : clés en texte
    private static void put(Map<String, Object> map, String path, Object value) {
        int dot = path.indexOf('.');
        if (dot < 0) {
            if (value == null) map.remove(path);
            else map.put(path, value);
            return;
        }
        String head = path.substring(0, dot);
        Object child = map.get(head);
        if (!(child instanceof Map)) {
            if (value == null) return;
            child = new LinkedHashMap<String, Object>();
            map.put(head, child);
        }
        put((Map<String, Object>) child, path.substring(dot + 1), value);
        if (((Map<?, ?>) child).isEmpty()) map.remove(head);
    }

    /** Nombre écrit sans « .0 » inutile. */
    static Object number(double v) {
        return v == Math.rint(v) && Math.abs(v) < 1e9 ? (Object) (int) v : (Object) v;
    }

    // ------------------------------------------------------------------ valeurs par qualité

    public boolean has(String path) {
        return get(path) != null;
    }

    /** Textes par qualité, ou null si le champ est absent ou mal formé. */
    public Quality<String> text(String path) {
        Object v = get(path);
        return v == null || v instanceof List || v instanceof Map ? null : QualityText.read(v.toString());
    }

    public void text(String path, Quality<String> value) {
        put(data, path, value == null ? null : QualityText.write(value));
    }

    /** Nombres par qualité, ou null si le champ est absent ou mal formé. */
    public Quality<Double> numbers(String path) {
        Quality<String> t = text(path);
        if (t == null) return null;
        try {
            return t.map(Double::parseDouble);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public void numbers(String path, Quality<Double> v) {
        if (v == null) put(data, path, null);
        else if (v.uniform()) put(data, path, number(v.bad()));
        else put(data, path, QualityText.write(v.map(d -> String.valueOf(number(d)))));
    }

    /** Oui/non par qualité ; {@code fallback} si le champ est absent. */
    public Quality<Boolean> flags(String path, boolean fallback) {
        Quality<String> t = text(path);
        return t == null ? Quality.same(fallback) : t.map(Boolean::parseBoolean);
    }

    /** {@code fallback} : valeur que TheBrewingProject suppose, inutile à écrire. */
    public void flags(String path, Quality<Boolean> v, boolean fallback) {
        if (v.equals(Quality.same(fallback))) put(data, path, null);
        else if (v.uniform()) put(data, path, v.bad());
        else put(data, path, QualityText.write(v.map(String::valueOf)));
    }

    public List<Graded> lines(String path) {
        List<Graded> out = new ArrayList<>();
        if (get(path) instanceof List<?> l) for (Object o : l) out.add(Graded.read(String.valueOf(o)));
        return out;
    }

    public void lines(String path, List<Graded> lines) {
        List<Object> raw = new ArrayList<>();
        for (Graded g : lines) raw.add(g.raw());
        put(data, path, raw.isEmpty() ? null : raw);
    }

    /**
     * Remplace les lignes de cette qualité (null : celles communes à toutes) sans déplacer les autres ; les lignes en
     * plus viennent après la dernière.
     */
    public void lines(String path, Grade grade, List<String> texts) {
        List<Graded> out = new ArrayList<>();
        int next = 0, end = -1;
        for (Graded g : lines(path)) {
            if (g.grade() != grade) {
                out.add(g);
            } else if (next < texts.size()) {
                out.add(new Graded(grade, texts.get(next++)));
                end = out.size();
            }
        }
        if (end < 0) end = out.size();
        while (next < texts.size()) out.add(end++, new Graded(grade, texts.get(next++)));
        lines(path, out);
    }

    public double difficulty() {
        return get(DIFFICULTY) instanceof Number n ? n.doubleValue() : 1;
    }

    public void difficulty(double v) {
        put(data, DIFFICULTY, number(v));
    }

    /** Noms des effets sur l'ivresse réglés par la recette (alcohol, toxins...). */
    public List<String> modifiers() {
        List<String> out = new ArrayList<>();
        if (get("modifiers") instanceof Map<?, ?> m) m.keySet().forEach(k -> out.add(String.valueOf(k)));
        return out;
    }

    // ------------------------------------------------------------------ étapes

    @SuppressWarnings("unchecked")
    private List<Object> rawSteps() {
        if (!(data.get("steps") instanceof List)) data.put("steps", new ArrayList<>());
        return (List<Object>) data.get("steps");
    }

    @SuppressWarnings("unchecked")
    public List<BrewStep> steps() {
        List<BrewStep> out = new ArrayList<>();
        if (data.get("steps") instanceof List<?> l) {
            for (Object o : l) out.add(new BrewStep(o instanceof Map ? (Map<String, Object>) o : new LinkedHashMap<>()));
        }
        return out;
    }

    public void addStep(BrewStep.Kind kind) {
        Map<String, Object> map = new LinkedHashMap<>();
        new BrewStep(map).become(kind);
        rawSteps().add(map);
    }

    public void changeStep(int index, BrewStep.Kind kind) {
        List<Object> raw = rawSteps();
        if (index < 0 || index >= raw.size()) return;
        if (!(raw.get(index) instanceof Map)) raw.set(index, new LinkedHashMap<String, Object>());
        steps().get(index).become(kind);
    }

    public void removeStep(int index) {
        List<Object> raw = rawSteps();
        if (index >= 0 && index < raw.size()) raw.remove(index);
    }

    /** Échange l'étape avec la précédente. */
    public void moveUp(int index) {
        List<Object> raw = rawSteps();
        if (index > 0 && index < raw.size()) raw.add(index - 1, raw.remove(index));
    }

    // ------------------------------------------------------------------ vérifications

    /** Champs que les menus ne règlent pas, gardés tels quels. */
    public List<String> kept() {
        List<String> out = new ArrayList<>();
        data.forEach((k, v) -> {
            if (k.equals("modifiers")) return;
            if (v instanceof Map<?, ?> m) {
                for (Object sub : m.keySet()) if (!EDITED.contains(k + "." + sub)) out.add(k + "." + sub);
            } else if (!EDITED.contains(k)) {
                out.add(k);
            }
        });
        return out;
    }

    /** Ce que le serveur connaît, pour vérifier une recette avant de l'écrire. */
    public record Known(BrewTime.Units units, Set<String> barrels, Set<String> modifiers, Predicate<String> effect,
                        Predicate<String> ingredient) {
    }

    /**
     * Ce qui empêcherait TheBrewingProject de charger la recette, en français ; vide si tout va bien. À vérifier avant
     * d'écrire : au démarrage du serveur, une recette refusée lui fait ignorer toutes celles qui la suivent.
     */
    public List<String> problems(Known known) {
        List<String> out = new ArrayList<>();
        Quality<String> name = text(NAME);
        if (name == null || name.bad().isBlank() || name.good().isBlank() || name.excellent().isBlank()) {
            out.add("Il manque un nom (pour chaque qualité).");
        }
        Quality<String> color = text(COLOR);
        if (color == null || hasNull(color.map(BrewColor::read))) {
            out.add("Il manque une couleur, ou elle est illisible.");
        }
        for (String m : modifiers()) {
            if (!known.modifiers().contains(m)) out.add("Effet sur l'ivresse inconnu : " + m);
            else if (numbers("modifiers." + m) == null) out.add("Valeur illisible : " + m);
        }
        for (String path : List.of(GLINT, BREW_INFO, "messages.action-bar", "messages.title", "messages.message")) {
            if (has(path) && text(path) == null && !(get(path) instanceof List)) out.add("Valeur illisible : " + path);
        }
        Quality<String> model = text("potion-attributes.custom-model-data");
        if (has("potion-attributes.custom-model-data")
                && (model == null || hasNull(model.map(s -> s.matches("-?\\d{1,9}") ? s : null)))) {
            out.add("Valeur illisible : potion-attributes.custom-model-data");
        }
        Quality<String> itemModel = text("potion-attributes.item-model");
        if (itemModel != null && hasNull(itemModel.map(NamespacedKey::fromString))) {
            out.add("Valeur illisible : potion-attributes.item-model");
        }
        for (Graded g : lines(EFFECTS)) {
            BrewEffect fixed = BrewEffect.reversed(g.text());
            if (fixed != null) {
                out.add("Effet à l'envers, la boisson planterait : " + g.text() + " au lieu de " + fixed.raw());
                continue;
            }
            BrewEffect e = BrewEffect.read(g.text());
            if (e == null || !known.effect().test(e.type())) out.add("Effet illisible ou inconnu : " + g.text());
        }
        steps(known, out);
        return out;
    }

    private void steps(Known known, List<String> out) {
        List<BrewStep> steps = steps();
        if (steps.isEmpty()) out.add("Il faut au moins une étape.");
        boolean first = true;
        for (int i = 0; i < steps.size(); i++) {
            BrewStep s = steps.get(i);
            BrewStep.Kind kind = s.kind();
            String at = "Étape " + (i + 1) + " : ";
            if (kind == null) {
                out.add(at + "type inconnu.");
                continue;
            }
            if (i == 0 && !kind.cauldron()) out.add(at + "une boisson commence dans un chaudron (cuire ou mélanger).");
            switch (kind) {
                case COOK, MIX -> {
                    if (s.time(known.units()) == null) out.add(at + "durée absente ou illisible.");
                    if (s.cauldron() != null && !CAULDRONS.contains(s.cauldron())) {
                        out.add(at + "chaudron inconnu (" + s.cauldron() + ").");
                    }
                    if (s.unreadable() > 0) out.add(at + "ingrédient illisible.");
                    if (first && s.ingredients().isEmpty()) out.add(at + "il faut au moins un ingrédient.");
                    for (Amount a : s.ingredients()) {
                        if (a.amount() <= 0) out.add(at + "quantité invalide pour " + a.key() + ".");
                        if (!known.ingredient().test(a.key())) out.add(at + "ingrédient inconnu : " + a.key());
                    }
                    first = false;
                }
                case DISTILL -> {
                    if (s.runs() <= 0) out.add(at + "nombre de passages invalide.");
                }
                case AGE -> {
                    Double years = s.time(known.units());
                    if (years == null || years <= 0.5) out.add(at + "il faut plus d'une demi-année de vieillissement.");
                    if (s.barrel() == null || !known.barrels().contains(s.barrel())) {
                        out.add(at + "tonneau inconnu" + (s.barrel() == null ? "." : " (" + s.barrel() + ")."));
                    }
                }
            }
        }
    }

    /** Contenus de chaudron acceptés par TheBrewingProject. */
    public static final List<String> CAULDRONS = List.of("water", "lava", "snow", "brew");

    private static boolean hasNull(Quality<?> q) {
        return q.bad() == null || q.good() == null || q.excellent() == null;
    }

    /** Identifiant comparé sans majuscules, comme TheBrewingProject quand il cherche une recette. */
    public static boolean sameId(String a, String b) {
        return a.toLowerCase(Locale.ROOT).equals(b.toLowerCase(Locale.ROOT));
    }
}
