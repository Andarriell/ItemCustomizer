package fr.andariell.itemcustomizer.integration.brewery;

import dev.jsinco.brewery.api.recipe.Recipe;
import dev.jsinco.brewery.api.recipe.RecipeRegistry;
import dev.jsinco.brewery.bukkit.api.TheBrewingProjectApi;
import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Recettes en test, retirées du registre de TheBrewingProject : pour les joueurs, les trémies et les autres plugins
 * (BreweryRecipes, qui met des papiers de recettes dans les coffres), elles n'existent pas. Elles y reviennent
 * seulement le temps de l'action d'un testeur ({@link #show} puis {@link #hide}). Un cas oublié ici laisse donc la
 * recette fermée, jamais ouverte.
 * <p>
 * Les recettes sont chargées par un autre thread que celui du jeu, d'où les méthodes synchronisées.
 */
final class ReservedRecipes {

    private final Map<String, Recipe<ItemStack>> hidden = new LinkedHashMap<>();
    /** Remises dans le registre en ce moment ; ce sont exactement celles-là que {@link #hide} retire. */
    private List<Recipe<ItemStack>> shown = List.of();

    private static RecipeRegistry<ItemStack> registry() {
        TheBrewingProjectApi api = Bukkit.getServicesManager().load(TheBrewingProjectApi.class);
        if (api == null) throw new IllegalStateException("API de TheBrewingProject absente");
        return api.getRecipeRegistry();
    }

    /**
     * Réserve ces recettes et elles seules. {@code reloaded} : le registre vient d'être rempli à neuf, les recettes
     * mises de côté avant sont donc périmées.
     */
    synchronized void reserve(Set<String> ids, boolean reloaded) {
        hide();
        if (reloaded) hidden.clear();
        RecipeRegistry<ItemStack> registry = registry();
        for (Iterator<Recipe<ItemStack>> it = hidden.values().iterator(); it.hasNext(); ) {
            Recipe<ItemStack> r = it.next();
            if (ids.contains(r.getRecipeName())) continue;
            registry.registerRecipe(r);
            it.remove();
        }
        for (Recipe<ItemStack> r : new ArrayList<>(registry.getRecipes())) {
            if (!ids.contains(r.getRecipeName())) continue;
            registry.unRegisterRecipe(r);
            hidden.put(r.getRecipeName(), r);
        }
    }

    synchronized void show() {
        if (!shown.isEmpty() || hidden.isEmpty()) return;
        shown = List.copyOf(hidden.values());
        shown.forEach(registry()::registerRecipe);
    }

    synchronized void hide() {
        if (shown.isEmpty()) return;
        RecipeRegistry<ItemStack> registry = registry();
        shown.forEach(registry::unRegisterRecipe);
        shown = List.of();
    }

    /** Fait l'action avec toutes les recettes, celles en test comprises. */
    synchronized <T> T withAll(Supplier<T> action) {
        boolean already = !shown.isEmpty();
        show();
        try {
            return action.get();
        } finally {
            if (!already) hide();
        }
    }

    /** Toutes les recettes chargées, celles en test comprises. */
    synchronized Collection<Recipe<ItemStack>> all() {
        Map<String, Recipe<ItemStack>> out = new LinkedHashMap<>();
        // Copie d'un bloc : le registre peut être rempli par un autre thread pendant un rechargement.
        for (Recipe<ItemStack> r : new ArrayList<>(registry().getRecipes())) out.put(r.getRecipeName(), r);
        hidden.forEach(out::putIfAbsent);
        return out.values();
    }
}
