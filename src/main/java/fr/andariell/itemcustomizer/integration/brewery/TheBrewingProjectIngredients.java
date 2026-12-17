package fr.andariell.itemcustomizer.integration.brewery;

import dev.jsinco.brewery.bukkit.api.TheBrewingProjectApi;
import dev.jsinco.brewery.bukkit.api.integration.IntegrationTypes;
import dev.jsinco.brewery.bukkit.api.integration.ItemIntegration;
import fr.andariell.itemcustomizer.integration.BrewingIngredients;
import fr.andariell.itemcustomizer.integration.ItemOrigins;
import fr.andariell.itemcustomizer.library.ItemLibrary;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Déclare les items de la bibliothèque à TheBrewingProject, qui les accepte alors dans ses recettes sous le nom
 * {@code itemcustomizer:identifiant}, comme il le fait pour ItemsAdder ou Nexo.
 */
public final class TheBrewingProjectIngredients implements ItemIntegration {

    private final BrewingIngredients source;

    private TheBrewingProjectIngredients(BrewingIngredients source) {
        this.source = source;
    }

    /**
     * À appeler pendant le chargement des plugins (onLoad) : TheBrewingProject enregistre son API au sien, puis lit
     * ses recettes à son démarrage. Plus tard, les recettes qui citent nos items auraient déjà été refusées.
     */
    public static void register(BrewingIngredients source) {
        TheBrewingProjectApi api = Bukkit.getServicesManager().load(TheBrewingProjectApi.class);
        if (api == null) throw new IllegalStateException("API de TheBrewingProject absente");
        api.getIntegrationManager().register(IntegrationTypes.ITEM, new TheBrewingProjectIngredients(source));
    }

    @Override
    public String getId() {
        return ItemOrigins.OWN;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    /**
     * Vrai pour tout identifiant bien formé, même absent de la bibliothèque. Un « non » rendrait la recette invalide,
     * et au démarrage TheBrewingProject 3.3.3 ne charge aucune des recettes qui suivent une recette invalide :
     * supprimer un item de la bibliothèque ferait disparaître des boissons sans rapport. La recette reste donc
     * chargée, simplement irréalisable, et Integrations le signale en console.
     */
    @Override
    public boolean isIngredient(String id) {
        return ItemLibrary.ID.matcher(id).matches();
    }

    @Override
    public Optional<ItemStack> createItem(String id) {
        return Optional.ofNullable(source.create(id));
    }

    @Override
    public Component displayName(String id) {
        return source.displayName(id);
    }

    @Override
    public String getItemId(ItemStack item) {
        return source.idOf(item);
    }

    /** Rien à attendre : {@link #isIngredient} ne dépend pas de la bibliothèque, chargée plus tard. */
    @Override
    public CompletableFuture<Void> initialized() {
        return CompletableFuture.completedFuture(null);
    }
}
