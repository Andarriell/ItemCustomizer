package fr.andariell.itemcustomizer.integration.brewery;

import dev.jsinco.brewery.api.breweries.BarrelType;
import dev.jsinco.brewery.api.config.Configuration;
import dev.jsinco.brewery.api.effect.modifier.DrunkenModifier;
import dev.jsinco.brewery.api.ingredient.ResolvedIngredientManager;
import dev.jsinco.brewery.api.recipe.Recipe;
import dev.jsinco.brewery.api.util.BreweryKey;
import dev.jsinco.brewery.api.util.BreweryRegistry;
import dev.jsinco.brewery.bukkit.api.TheBrewingProjectApi;
import fr.andariell.itemcustomizer.brewing.BrewTime;
import fr.andariell.itemcustomizer.brewing.Brewery;
import fr.andariell.itemcustomizer.brewing.Grade;
import fr.andariell.itemcustomizer.integration.ItemProvider;
import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Ce que l'éditeur de recettes lit dans TheBrewingProject (les recettes s'écrivent dans son fichier, pas ici). */
public final class TheBrewingProjectRecipes implements Brewery {

    private final ReservedRecipes reserved = new ReservedRecipes();
    private final TheBrewingProjectItems items = new TheBrewingProjectItems(reserved);

    /** Catalogue des boissons : il partage les recettes mises de côté ici. */
    public ItemProvider items() {
        return items;
    }

    private static TheBrewingProjectApi api() {
        TheBrewingProjectApi api = Bukkit.getServicesManager().load(TheBrewingProjectApi.class);
        if (api == null) throw new IllegalStateException("API de TheBrewingProject absente");
        return api;
    }

    /** Null tant que les plugins d'items dont il dépend (ItemsAdder...) n'ont pas fini de charger les leurs. */
    private static ResolvedIngredientManager<ItemStack> ingredients() {
        return api().getResolvedIngredientManager().getNow(null);
    }

    @Override
    public Path folder() {
        Plugin p = Bukkit.getPluginManager().getPlugin("TheBrewingProject");
        return p == null || !p.isEnabled() ? null : p.getDataFolder().toPath();
    }

    @Override
    public BrewTime.Units units() {
        Configuration c = api().getConfiguration();
        return new BrewTime.Units(c.cauldrons().cookingMinuteTicks(), c.barrels().agingYearTicks());
    }

    @Override
    public List<String> barrels() {
        return BreweryRegistry.BARREL_TYPE.values().stream().map(BarrelType::name)
                .map(n -> n.toLowerCase(Locale.ROOT)).toList();
    }

    @Override
    public List<String> modifiers() {
        return api().getModifierManager().allModifiers().stream().map(DrunkenModifier::name).toList();
    }

    @Override
    public Set<String> recipes() {
        Set<String> out = new LinkedHashSet<>();
        for (Recipe<ItemStack> r : reserved.all()) out.add(r.getRecipeName());
        return out;
    }

    @Override
    public boolean reserve(Set<String> ids, boolean reloaded) {
        reserved.reserve(ids, reloaded);
        return true;
    }

    @Override
    public void testing(boolean on) {
        if (on) reserved.show();
        else reserved.hide();
    }

    @Override
    public String ingredient(ItemStack item) {
        ResolvedIngredientManager<ItemStack> manager = ingredients();
        if (manager == null) return null;
        BreweryKey key = manager.getIngredient(item).toBaseIngredient().key();
        return key.minimalized("minecraft");
    }

    @Override
    public boolean knows(String ingredient) {
        ResolvedIngredientManager<ItemStack> manager = ingredients();
        // Une boisson en test est un ingrédient comme un autre pour celui qui règle les recettes.
        return manager != null && reserved.withAll(() -> manager.getIngredient(ingredient).isPresent());
    }

    @Override
    public ItemStack drink(String recipe, Grade quality) {
        return items.create(recipe, quality.name()); // mêmes noms que les qualités de TheBrewingProject
    }

    @Override
    public ItemStack icon(String ingredient) {
        ResolvedIngredientManager<ItemStack> manager = ingredients();
        return manager == null ? null
                : reserved.withAll(() -> manager.getIngredient(ingredient).flatMap(manager::toItem).orElse(null));
    }
}
