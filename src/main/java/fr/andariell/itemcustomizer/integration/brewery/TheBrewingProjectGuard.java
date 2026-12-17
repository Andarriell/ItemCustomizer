package fr.andariell.itemcustomizer.integration.brewery;

import dev.jsinco.brewery.api.breweries.BrewInventory;
import dev.jsinco.brewery.api.util.CancelState;
import dev.jsinco.brewery.bukkit.api.event.AsyncRecipesLoadedEvent;
import dev.jsinco.brewery.bukkit.api.event.PermissibleBreweryEvent;
import dev.jsinco.brewery.bukkit.api.event.transaction.BarrelInsertEvent;
import dev.jsinco.brewery.bukkit.api.event.transaction.CauldronInsertEvent;
import dev.jsinco.brewery.bukkit.api.event.transaction.DistilleryInsertEvent;
import fr.andariell.itemcustomizer.Perms;
import fr.andariell.itemcustomizer.action.ActionStore;
import fr.andariell.itemcustomizer.action.ItemBehavior;
import fr.andariell.itemcustomizer.action.ItemBehavior.Protection;
import fr.andariell.itemcustomizer.integration.BrewingIngredients;
import fr.andariell.itemcustomizer.integration.ItemOrigins;
import fr.andariell.itemcustomizer.text.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.function.Consumer;

/**
 * Ouvre les recettes en test aux testeurs, le temps de leur clic, et protège les items personnalisés des étapes de TheBrewingProject qui les détruiraient :
 * <ul>
 *   <li>un tonneau ou un alambic ne garde que les données de la boisson et refabrique l'item à la sortie : une boisson
 *   personnalisée ici (nom, pouvoirs, certificat, bibliothèque) y perdrait tout, elle y est donc toujours refusée ;</li>
 *   <li>l'établi scelle la boisson tenue (accroupi, papier en main gauche), donc la refabrique aussi : même refus ;</li>
 *   <li>un chaudron consomme l'item comme ingrédient : refusé pour un item « Pas un ingrédient » ou « Lié au joueur »,
 *   sauf s'il est marqué « ingrédient de brassage » dans la bibliothèque, ce qui est un choix du staff.</li>
 * </ul>
 * Les événements de TheBrewingProject couvrent les clics, le glisser et les trémies. TheBrewingProject affiche lui-même le message de refus
 * au joueur (aucun pour une trémie).
 */
public final class TheBrewingProjectGuard implements Listener {

    private static final Component PERSONALIZED = Msg.parse("<red>Cette boisson a été personnalisée : un tonneau ou un "
            + "alambic la referait et elle perdrait ce qui a été réglé (nom, pouvoirs, certificat, souvenir...).");
    private static final Component NOT_AN_INGREDIENT = Msg.parse("<red>Cet item de récompense ne peut pas servir "
            + "d'ingrédient.");
    private static final Component NOT_SEALABLE = Msg.parse("<red>Cette boisson a été personnalisée : la sceller la "
            + "referait et elle perdrait ce qui a été réglé (nom, pouvoirs, certificat, souvenir...).");

    private final ActionStore store;
    private final BrewingIngredients ingredients;
    private final Consumer<Boolean> testing;
    private final Runnable onRecipes;

    /**
     * {@code testing} : montre (true) ou recache (false) les recettes en test. {@code onRecipes} : appelé à chaque (re)chargement des recettes, depuis un autre thread que celui du jeu.
     */
    public TheBrewingProjectGuard(ActionStore store, BrewingIngredients ingredients, Consumer<Boolean> testing,
                                  Runnable onRecipes) {
        this.store = store;
        this.ingredients = ingredients;
        this.testing = testing;
        this.onRecipes = onRecipes;
    }

    /** LOWEST : les autres plugins qui écoutent cet événement ne voient déjà plus les recettes en test. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onRecipesLoaded(AsyncRecipesLoadedEvent e) {
        onRecipes.run();
    }

    // ------------------------------------------------------------------ recettes en test

    // TheBrewingProject reconnaît une boisson pendant le clic qui la sort (ou qui ajoute un ingrédient) : les recettes
    // en test existent donc entre LOWEST et MONITOR, si le clic est celui d'un testeur. Un clic de n'importe qui
    // d'autre les cache, et la fin de tout clic aussi.

    @EventHandler(priority = EventPriority.LOWEST)
    public void beforeUse(PlayerInteractEvent e) {
        testing.accept(e.getAction() == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null
                && Tag.CAULDRONS.isTagged(e.getClickedBlock().getType()) && e.getPlayer().hasPermission(Perms.STAFF));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void afterUse(PlayerInteractEvent e) {
        testing.accept(false);
    }

    /** Tonneau et alambic : seule une boisson prise dans leur inventaire (celui du haut) est reconnue à ce moment. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void beforeTake(InventoryClickEvent e) {
        Inventory clicked = e.getClickedInventory();
        testing.accept(clicked != null && clicked == e.getInventory() && clicked.getHolder(false) instanceof BrewInventory
                && e.getWhoClicked().hasPermission(Perms.STAFF));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void afterTake(InventoryClickEvent e) {
        testing.accept(false);
    }

    // ------------------------------------------------------------------ items personnalisés

    /** LOW : avant TheBrewingProject (NORMAL), qui ne scelle plus rien si l'usage de l'item est déjà refusé. */
    @EventHandler(priority = EventPriority.LOW)
    public void onSeal(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || !e.getPlayer().isSneaking() || e.getClickedBlock() == null
                || e.getClickedBlock().getType() != Material.CRAFTING_TABLE) return;
        var inv = e.getPlayer().getInventory();
        if (inv.getItemInOffHand().getType() != Material.PAPER) return;
        ItemStack held = inv.getItemInMainHand();
        if (!ItemOrigins.isBrew(held) || !ItemOrigins.touchedByItemCustomizer(held)) return;
        e.setUseItemInHand(Event.Result.DENY);
        // Un clic déclenche l'événement pour chaque main : un seul message.
        if (e.getHand() == EquipmentSlot.HAND) e.getPlayer().sendMessage(NOT_SEALABLE);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBarrelInsert(BarrelInsertEvent e) {
        refusePersonalized(e, e.getTransactionSession().getTransaction().itemStack());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDistilleryInsert(DistilleryInsertEvent e) {
        refusePersonalized(e, e.getTransactionSession().getTransaction().itemStack());
    }

    private static void refusePersonalized(PermissibleBreweryEvent e, ItemStack item) {
        if (ItemOrigins.touchedByItemCustomizer(item)) e.setCancelState(new CancelState.PermissionDenied(PERSONALIZED));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCauldronInsert(CauldronInsertEvent e) {
        ItemStack item = e.getItemSource().itemStack();
        if (item == null || item.isEmpty() || ingredients.idOf(item) != null) return;
        ItemBehavior b = store.behavior(item);
        if (b != null && (b.protects(Protection.INGREDIENT) || b.protects(Protection.LIE))) {
            e.setCancelState(new CancelState.PermissionDenied(NOT_AN_INGREDIENT));
        }
    }
}
