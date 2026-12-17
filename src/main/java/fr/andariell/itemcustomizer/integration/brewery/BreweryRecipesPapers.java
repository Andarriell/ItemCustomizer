package fr.andariell.itemcustomizer.integration.brewery;

import fr.andariell.itemcustomizer.brewing.RecipePapers;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Connecteur vers BreweryRecipes (vérifié avec la 2.1.0). Ce plugin n'a pas d'API publiée : on passe par les classes que
 * sa propre commande utilise, par réflexion. Tout est cherché dès la création : une autre version qui les aurait changées
 * est signalée au démarrage, pas au milieu d'un clic.
 */
public final class BreweryRecipesPapers implements RecipePapers {

    private static final String PACKAGE = "dev.jsinco.recipes.";
    /** rollView(recette, type, force, hasard) : « hasard » (4e paramètre) garde sa valeur par défaut. */
    private static final int DEFAULT_RANDOM = 1 << 3;

    private final Plugin plugin;
    /** Objets uniques de Kotlin (« companion » et « object »). */
    private final Object main, items, books;
    private final Method reload, integration, config;
    private final Method getRecipe, complete, roll, createItem, sealed, sealedDamaged, createBook;
    private final Method itemsConfig, enabled, rightClick;
    private final Class<?> damageType;

    public BreweryRecipesPapers(Plugin plugin) {
        this.plugin = plugin;
        try {
            Class<?> mainClass = plugin.getClass();
            main = mainClass.getField("Companion").get(null);
            reload = mainClass.getMethod("reload");
            integration = main.getClass().getMethod("getBrewingIntegration");
            config = main.getClass().getMethod("getRecipesConfig");
            getRecipe = integration.getReturnType().getMethod("getRecipe", String.class);

            Class<?> recipe = find("recipe.BreweryRecipe"), view = find("recipe.RecipeView");
            damageType = find("recipe.flaws.creation.RecipeViewCreator$Type");
            for (Damage d : Damage.values()) if (d != Damage.NONE) type(d);
            complete = recipe.getMethod("generateCompletedView");
            sealed = recipe.getMethod("lootItem", ItemStack.class);
            sealedDamaged = recipe.getMethod("lootItem", ItemStack.class, damageType);

            Class<?> itemUtil = find("util.RecipeItemUtil"), bookUtil = find("util.BookUtil");
            items = itemUtil.getField("INSTANCE").get(null);
            roll = itemUtil.getMethod("rollView$default", itemUtil, recipe, damageType, Double.class,
                    plugin.getClass().getClassLoader().loadClass("kotlin.random.Random"), int.class, Object.class);
            createItem = itemUtil.getMethod("createRecipeItem", view, find("configuration.ConfigItem"));
            books = bookUtil.getField("INSTANCE").get(null);
            createBook = bookUtil.getMethod("createBook");

            itemsConfig = config.getReturnType().getMethod("getRecipeItems");
            enabled = itemsConfig.getReturnType().getMethod("getEnabled");
            rightClick = itemsConfig.getReturnType().getMethod("getRedeemOnRightClick");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("BreweryRecipes " + plugin.getPluginMeta().getVersion()
                    + " n'est pas organisé comme la version 2.1.0", e);
        }
    }

    private Class<?> find(String name) throws ClassNotFoundException {
        return plugin.getClass().getClassLoader().loadClass(PACKAGE + name);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Object type(Damage damage) {
        return Enum.valueOf((Class) damageType, damage.name());
    }

    private static Object call(Method m, Object target, Object... args) {
        try {
            return m.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("BreweryRecipes a refusé " + m.getName(), e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private Object recipe(String id) {
        return call(getRecipe, call(integration, main), id);
    }

    @Override
    public boolean knows(String recipe) {
        return plugin.isEnabled() && recipe(recipe) != null;
    }

    @Override
    public ItemStack readable(String recipe, Damage damage, int percent) {
        Object r = recipe(recipe);
        if (r == null) return null;
        Object view = damage == Damage.NONE ? call(complete, r)
                : call(roll, null, items, r, type(damage), (double) percent, null, DEFAULT_RANDOM, null);
        return (ItemStack) call(createItem, items, view, null);
    }

    @Override
    public ItemStack sealed(String recipe, Damage damage) {
        Object r = recipe(recipe);
        if (r == null) return null;
        ItemStack paper = new ItemStack(Material.PAPER);
        return (ItemStack) (damage == Damage.NONE ? call(sealed, r, paper) : call(sealedDamaged, r, paper, type(damage)));
    }

    @Override
    public ItemStack book() {
        return (ItemStack) call(createBook, books);
    }

    @Override
    public boolean redeemOnRightClick() {
        Object settings = call(itemsConfig, call(config, main));
        return (boolean) call(enabled, settings) && (boolean) call(rightClick, settings);
    }

    @Override
    public boolean reload() {
        if (!plugin.isEnabled()) return false;
        call(reload, plugin);
        return true;
    }
}
