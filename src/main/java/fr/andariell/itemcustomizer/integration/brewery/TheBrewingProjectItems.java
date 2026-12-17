package fr.andariell.itemcustomizer.integration.brewery;

import dev.jsinco.brewery.api.brew.Brew;
import dev.jsinco.brewery.api.brew.BrewManager;
import dev.jsinco.brewery.api.brew.BrewQuality;
import dev.jsinco.brewery.api.brew.BrewingStep;
import dev.jsinco.brewery.api.ingredient.BaseIngredient;
import dev.jsinco.brewery.api.ingredient.Ingredient;
import dev.jsinco.brewery.api.ingredient.IngredientGroup;
import dev.jsinco.brewery.api.ingredient.IngredientMeta;
import dev.jsinco.brewery.api.ingredient.IngredientWithMeta;
import dev.jsinco.brewery.api.recipe.Recipe;
import dev.jsinco.brewery.bukkit.api.TheBrewingProjectApi;
import fr.andariell.itemcustomizer.integration.ItemOrigins;
import fr.andariell.itemcustomizer.integration.ItemProvider;
import fr.andariell.itemcustomizer.text.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Connecteur TheBrewingProject : ses recettes sont proposées dans « Créer un objet », et chaque boisson est fabriquée
 * par TheBrewingProject lui-même, comme avec /tbp replicate : elle garde sa recette, sa qualité et ses effets (ivresse
 * comprise). Seule l'API publique est utilisée (paquets {@code api}), la seule qui ne change pas sans prévenir.
 * <p>
 * Seule classe d'ItemCustomizer qui nomme des types de TheBrewingProject : elle n'est chargée que si ce plugin est
 * installé (voir Integrations).
 */
public final class TheBrewingProjectItems implements ItemProvider {

    private static final List<Variant> QUALITIES = List.of(new Variant("EXCELLENT", "Excellente"),
            new Variant("GOOD", "Bonne"), new Variant("BAD", "Ratée"));

    private final ReservedRecipes reserved;

    TheBrewingProjectItems(ReservedRecipes reserved) {
        this.reserved = reserved;
        // Vérifie dès le démarrage que l'API attendue est là : sinon l'erreur est levée ici, où Integrations l'attend.
        for (Variant v : QUALITIES) BrewQuality.valueOf(v.key());
    }

    /** API enregistrée par TheBrewingProject à son démarrage ; null s'il est désactivé. */
    private static TheBrewingProjectApi api() {
        return Bukkit.getServicesManager().load(TheBrewingProjectApi.class);
    }

    @Override
    public String plugin() {
        return "TheBrewingProject";
    }

    @Override
    public String title() {
        return "Boissons (TheBrewingProject)";
    }

    @Override
    public Material icon() {
        return Material.BARREL;
    }

    @Override
    public boolean available() {
        Plugin p = Bukkit.getPluginManager().getPlugin(plugin());
        return p != null && p.isEnabled() && api() != null;
    }

    /** Noms des recettes ouvertes aux joueurs (relus à chaque fois : /tbp reload a pu les changer). */
    @Override
    public List<String> ids() {
        TheBrewingProjectApi api = api();
        if (api == null) return List.of();
        return api.getRecipeRegistry().getRecipes().stream().map(Recipe::getRecipeName)
                .sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    @Override
    public List<Variant> variants() {
        return QUALITIES;
    }

    @Override
    public String variantTitle() {
        return "Qualité";
    }

    /**
     * Recette, qualité et score (de 0 à 1, affiché en pourcentage) d'une boisson. Une boisson scellée ne garde pas ses
     * étapes : {@code fromItem} ne la reconnaît plus, il reste son nom et son score.
     */
    @Override
    public List<Component> describe(ItemStack item) {
        TheBrewingProjectApi api = api();
        if (api == null || item == null || item.isEmpty()) return List.of();
        BrewManager<ItemStack> brews = api.getBrewManager();
        Component name = brews.brewDisplayName(item).orElse(null);
        if (name == null && brews.fromItem(item).isEmpty()) return List.of();
        List<Component> lines = new ArrayList<>();
        lines.add(name == null ? Msg.item("<gray>Boisson inachevée (pas encore une recette)")
                : Msg.item("<gray>Boisson : <white><n>", Msg.ph("n", name)));
        brews.brewQuality(item).ifPresent(q -> {
            String score = brews.brewScore(item).map(s -> " <dark_gray>(score " + Math.round(s * 100) + " %)").orElse("");
            lines.add(Msg.item("<gray>Qualité : " + label(q) + score));
        });
        return lines;
    }

    @Override
    public List<String> editNotes() {
        return List.of("<gold>Tonneau et alambic : <gray>une fois",
                "<gray>personnalisée, la boisson y est refusée",
                "<gray>(ils la referaient sans ta personnalisation).");
    }

    @Override
    public Map<String, List<String>> libraryIngredients() {
        TheBrewingProjectApi api = api();
        if (api == null) return Map.of();
        Map<String, List<String>> out = new TreeMap<>();
        for (Recipe<ItemStack> recipe : reserved.all()) {
            for (BrewingStep step : recipe.getSteps()) {
                if (!(step instanceof BrewingStep.IngredientsStep s)) continue;
                for (Ingredient i : s.ingredients().keySet()) collect(i, recipe.getRecipeName(), out);
            }
        }
        return out;
    }

    /** Ajoute l'ingrédient s'il vient de la bibliothèque, en ouvrant les groupes et les ingrédients notés. */
    private static void collect(Ingredient ingredient, String recipe, Map<String, List<String>> out) {
        if (ingredient instanceof IngredientGroup group) {
            for (Ingredient i : group.alternatives()) collect(i, recipe, out);
        } else if (ingredient.key().namespace().equals(ItemOrigins.OWN)) {
            List<String> recipes = out.computeIfAbsent(ingredient.key().key(), k -> new ArrayList<>());
            if (!recipes.contains(recipe)) recipes.add(recipe);
        }
    }

    private static String label(BrewQuality q) {
        return switch (q) {
            case EXCELLENT -> "<green>Excellente";
            case GOOD -> "<yellow>Bonne";
            case BAD -> "<red>Ratée";
        };
    }

    /**
     * Boisson terminée de la recette {@code id}, dans la qualité demandée : on refait exactement les étapes de la
     * recette, puis TheBrewingProject fabrique l'item (nom, description, couleur, données de la boisson).
     */
    @Override
    public ItemStack create(String id, String variant) {
        return create(id, variant, null);
    }

    @Override
    public boolean sealable() {
        return true;
    }

    /** Scellée (comme /tbp seal) : ne montre plus que le type des étapes, la qualité et l'étiquette. */
    @Override
    public ItemStack create(String id, String variant, String seal) {
        TheBrewingProjectApi api = api();
        // Le staff peut prendre une boisson en test ; elle n'est pas pour autant dans la liste de ids().
        return api == null ? null : reserved.withAll(() -> create(api, id, variant, seal));
    }

    private static ItemStack create(TheBrewingProjectApi api, String id, String variant, String seal) {
        Recipe<ItemStack> recipe = api.getRecipeRegistry().getRecipe(id).orElse(null);
        if (recipe == null) return null;
        BrewQuality quality = QUALITIES.stream().anyMatch(v -> v.key().equals(variant))
                ? BrewQuality.valueOf(variant) : BrewQuality.EXCELLENT;
        BrewManager<ItemStack> brews = api.getBrewManager();
        Brew brew = brews.createBrew(concrete(recipe.getSteps()));
        Brew.State state = seal == null ? new Brew.State.Other() : new Brew.State.Seal(seal.isBlank() ? null : seal);
        return brews.matcher().matchAgainstOnly(recipe).build().match(brew).toItem(state, quality);
    }

    /**
     * Étapes réelles d'une recette : une recette peut accepter un groupe d'ingrédients (« n'importe quelle pousse »),
     * une boisson contient des ingrédients précis. On prend l'alternative la mieux notée, comme /tbp replicate.
     */
    private static List<BrewingStep> concrete(List<BrewingStep> steps) {
        return steps.stream().map(TheBrewingProjectItems::concrete).toList();
    }

    private static BrewingStep concrete(BrewingStep step) {
        return switch (step) {
            case BrewingStep.Mix mix -> mix.withIngredients(concrete(mix.ingredients()));
            case BrewingStep.Cook cook -> cook.withIngredients(concrete(cook.ingredients()));
            default -> step;
        };
    }

    private static Map<BaseIngredient, Integer> concrete(Map<? extends Ingredient, Integer> ingredients) {
        Map<BaseIngredient, Integer> out = new HashMap<>();
        for (Map.Entry<? extends Ingredient, Integer> e : ingredients.entrySet()) {
            Ingredient i = e.getKey();
            if (i instanceof IngredientGroup group) {
                i = group.alternatives().stream().max(Comparator.comparing(TheBrewingProjectItems::score)).orElse(null);
            }
            if (i != null) out.put(i.toBaseIngredient(), e.getValue());
        }
        return out;
    }

    /** Note d'un ingrédient dans un groupe (1 par défaut). */
    private static double score(Ingredient i) {
        if (i instanceof IngredientWithMeta meta) {
            Double s = meta.get(IngredientMeta.SCORE);
            if (s != null) return s;
        }
        return 1;
    }
}
