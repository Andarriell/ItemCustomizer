package fr.andariell.itemcustomizer.action;

import com.destroystokyo.paper.event.inventory.PrepareResultEvent;
import fr.andariell.itemcustomizer.action.ItemBehavior.Protection;
import fr.andariell.itemcustomizer.text.Msg;
import io.papermc.paper.event.player.PlayerChangeBeaconEffectEvent;
import io.papermc.paper.event.player.PlayerTradeEvent;
import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.block.Crafter;
import org.bukkit.entity.Allay;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockCookEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.enchantment.PrepareItemEnchantEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.BrewEvent;
import org.bukkit.event.inventory.BrewingStandFuelEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.BeaconInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantInventory;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Applique les protections des items de récompense (voir {@link Protection}). Chaque protection est vérifiée là où
 * l'item serait consommé, transformé ou transmis ; seules les protections d'un comportement signé comptent.
 * <p>
 * Les résultats d'atelier (craft, enclume...) sont retirés plutôt que les clics annulés : le joueur voit simplement
 * qu'il n'y a pas de résultat, et rien n'est perdu.
 */
public final class ProtectionListener implements Listener {

    /** Message d'explication au plus toutes les 2 secondes par joueur (les événements de craft se répètent). */
    private static final long NOTICE_MS = 2000;
    /** Inventaires qui restent ceux du joueur : un item lié peut y circuler. */
    private static final Set<InventoryType> OWN = Set.of(InventoryType.CRAFTING, InventoryType.CREATIVE,
            InventoryType.PLAYER, InventoryType.ENDER_CHEST);
    /** Blocs qui détruisent ou cuisent l'item qu'on y met d'un clic droit. */
    private static final Set<Material> CONSUMING_BLOCKS = Set.of(Material.COMPOSTER, Material.CAMPFIRE,
            Material.SOUL_CAMPFIRE);
    /** Blocs qui gardent l'item qu'on y met d'un clic droit (il quitte alors l'inventaire). */
    private static final Set<Material> HOLDING_BLOCKS = Set.of(Material.DECORATED_POT, Material.CHISELED_BOOKSHELF,
            Material.LECTERN, Material.JUKEBOX, Material.FLOWER_POT, Material.COMPOSTER, Material.CAMPFIRE,
            Material.SOUL_CAMPFIRE);
    private static final Set<InventoryAction> CURSOR_INTO_BUNDLE = Set.of(InventoryAction.PLACE_ALL_INTO_BUNDLE,
            InventoryAction.PLACE_SOME_INTO_BUNDLE);
    private static final Set<InventoryAction> SLOT_INTO_BUNDLE = Set.of(InventoryAction.PICKUP_ALL_INTO_BUNDLE,
            InventoryAction.PICKUP_SOME_INTO_BUNDLE);

    private final ActionStore store;
    private final Map<UUID, Long> lastNotice = new HashMap<>();

    public ProtectionListener(ActionStore store) {
        this.store = store;
    }

    private boolean has(ItemStack item, Protection p) {
        if (item == null || item.isEmpty()) return false;
        ItemBehavior b = store.behavior(item);
        return b != null && b.protects(p);
    }

    private boolean any(Protection p, ItemStack... items) {
        for (ItemStack it : items) if (has(it, p)) return true;
        return false;
    }

    private void notice(HumanEntity who, String text) {
        if (!(who instanceof Player p)) return;
        long now = System.currentTimeMillis();
        Long last = lastNotice.get(p.getUniqueId());
        if (last != null && now - last < NOTICE_MS) return;
        lastNotice.put(p.getUniqueId(), now);
        p.sendActionBar(Msg.parse("<red>" + text));
    }

    // ------------------------------------------------------------------ ingrédient

    @EventHandler(priority = EventPriority.HIGH)
    public void onCraft(PrepareItemCraftEvent e) {
        if (e.getInventory().getResult() == null || !any(Protection.INGREDIENT, e.getInventory().getMatrix())) return;
        e.getInventory().setResult(null);
        notice(e.getView().getPlayer(), "Un item de récompense ne sert pas d'ingrédient.");
    }

    /** Crafter automatique (redstone) : il prendrait l'item sans qu'aucun joueur ne voie la grille. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCrafter(CrafterCraftEvent e) {
        BlockState state = e.getBlock().getState(false);
        if (state instanceof Crafter crafter && any(Protection.INGREDIENT, crafter.getInventory().getContents())) {
            e.setCancelled(true);
        }
    }

    /** Four, fumoir, haut fourneau, feu de camp : l'item reste en place au lieu d'être cuit. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCook(BlockCookEvent e) {
        if (has(e.getSource(), Protection.INGREDIENT)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFuel(FurnaceBurnEvent e) {
        if (has(e.getFuel(), Protection.INGREDIENT)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBrew(BrewEvent e) {
        if (any(Protection.INGREDIENT, e.getContents().getContents())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBrewFuel(BrewingStandFuelEvent e) {
        if (has(e.getFuel(), Protection.INGREDIENT)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTrade(PlayerTradeEvent e) {
        if (e.getPlayer().getOpenInventory().getTopInventory() instanceof MerchantInventory m
                && any(Protection.INGREDIENT, m.getItem(0), m.getItem(1))) {
            e.setCancelled(true);
            notice(e.getPlayer(), "Un item de récompense ne s'échange pas avec les villageois.");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBeacon(PlayerChangeBeaconEffectEvent e) {
        if (e.getPlayer().getOpenInventory().getTopInventory() instanceof BeaconInventory b
                && has(b.getItem(), Protection.INGREDIENT)) {
            e.setCancelled(true);
            notice(e.getPlayer(), "Un item de récompense ne sert pas à payer une balise.");
        }
    }

    // ------------------------------------------------------------------ ateliers (un seul événement pour tous)

    /**
     * Enclume, meule, table de forge, tailleur de pierre, métier à tisser, table de cartographie : Paper envoie le même
     * événement de base (PrepareAnvilEvent et les autres en héritent et partagent sa liste d'écoute).
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onWorkstation(PrepareResultEvent e) {
        if (e.getResult() == null) return;
        Inventory inv = e.getInventory();
        String refused = switch (inv.getType()) {
            case ANVIL -> has(inv.getItem(0), Protection.ENCLUME)
                    || any(Protection.ENCLUME, inv.getItem(1)) || any(Protection.INGREDIENT, inv.getItem(1))
                    ? "Cet item ne passe pas à l'enclume." : null;
            case GRINDSTONE -> any(Protection.MEULE, inv.getItem(0), inv.getItem(1))
                    ? "Cet item ne passe pas à la meule." : null;
            // 0 : gabarit, 1 : item amélioré, 2 : matériau.
            case SMITHING -> has(inv.getItem(1), Protection.FORGE) ? "Cet item ne passe pas à la table de forge."
                    : any(Protection.INGREDIENT, inv.getItem(0), inv.getItem(2))
                    ? "Un item de récompense ne sert pas d'ingrédient." : null;
            case STONECUTTER, LOOM, CARTOGRAPHY -> any(Protection.INGREDIENT, inv.getContents())
                    ? "Un item de récompense ne sert pas d'ingrédient." : null;
            default -> null;
        };
        if (refused == null) return;
        e.setResult(null);
        notice(e.getView().getPlayer(), refused);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPrepareEnchant(PrepareItemEnchantEvent e) {
        if (has(e.getItem(), Protection.ENCHANTEMENT)) {
            e.setCancelled(true);
            notice(e.getEnchanter(), "Cet item ne s'enchante pas.");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent e) {
        if (has(e.getItem(), Protection.ENCHANTEMENT)) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ poser, mort

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (has(e.getItemInHand(), Protection.POSER)) {
            e.setCancelled(true);
            notice(e.getPlayer(), "Cet item ne se pose pas : posé, il perdrait sa description.");
        }
    }

    /**
     * LOW : avant les plugins de tombe ou de coffre de mort (priorités plus hautes), qui ramasseraient sinon l'item.
     * Les items gardés restent dans l'inventaire (liste « à garder » de Paper).
     */
    @EventHandler(priority = EventPriority.LOW)
    public void onDeath(PlayerDeathEvent e) {
        if (e.getKeepInventory()) return;
        List<ItemStack> keep = e.getItemsToKeep();
        for (Iterator<ItemStack> it = e.getDrops().iterator(); it.hasNext(); ) {
            ItemStack drop = it.next();
            if (has(drop, Protection.GARDER)) {
                it.remove();
                keep.add(drop);
            }
        }
    }

    /** Clic droit sur un bloc qui prendrait l'item : composteur et feu de camp (ingrédient), pot, lutrin... (lié). */
    @EventHandler(priority = EventPriority.HIGH)
    public void onUseOnBlock(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null) return;
        Material block = e.getClickedBlock().getType();
        if (!HOLDING_BLOCKS.contains(block)) return;
        ItemStack item = e.getItem();
        boolean refuse = has(item, Protection.LIE) || CONSUMING_BLOCKS.contains(block) && has(item, Protection.INGREDIENT);
        if (!refuse) return;
        e.setUseInteractedBlock(Event.Result.DENY);
        e.setUseItemInHand(Event.Result.DENY);
        notice(e.getPlayer(), "Cet item de récompense ne peut pas aller là.");
    }

    // ------------------------------------------------------------------ lié au joueur

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (has(e.getItemDrop().getItemStack(), Protection.LIE)) {
            e.setCancelled(true);
            notice(e.getPlayer(), "Cet item est lié à toi : il ne peut pas quitter ton inventaire.");
        }
    }

    /**
     * Un item lié ne va pas dans un inventaire étranger (coffre, four, cheval...) : clic avec l'item au curseur,
     * Maj + clic depuis son inventaire, touche numérique ou touche « main secondaire » sur une case du coffre. Il ne
     * va pas non plus dans un bundle, qui pourrait ensuite être donné.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        ItemStack cursor = e.getCursor();
        ItemStack current = e.getCurrentItem();
        boolean refuse = CURSOR_INTO_BUNDLE.contains(e.getAction()) && has(cursor, Protection.LIE)
                || SLOT_INTO_BUNDLE.contains(e.getAction()) && has(current, Protection.LIE);
        Inventory top = e.getView().getTopInventory();
        if (!refuse && !OWN.contains(top.getType())) {
            int raw = e.getRawSlot();
            if (raw >= 0 && raw < top.getSize()) {
                refuse = has(cursor, Protection.LIE)
                        || e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0
                        && has(p.getInventory().getItem(e.getHotbarButton()), Protection.LIE)
                        || e.getClick() == ClickType.SWAP_OFFHAND
                        && has(p.getInventory().getItemInOffHand(), Protection.LIE);
            } else if (e.isShiftClick()) {
                refuse = has(current, Protection.LIE);
            }
        }
        if (refuse) {
            e.setCancelled(true);
            notice(p, "Cet item est lié à toi : il ne peut pas quitter ton inventaire.");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (OWN.contains(top.getType()) || !has(e.getOldCursor(), Protection.LIE)) return;
        for (int raw : e.getRawSlots()) {
            if (raw < top.getSize()) {
                e.setCancelled(true);
                notice(e.getWhoClicked(), "Cet item est lié à toi : il ne peut pas quitter ton inventaire.");
                return;
            }
        }
    }

    /** Cadre (l'item y serait exposé puis récupérable par n'importe qui) et allay (il le garde et le distribue). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntity(PlayerInteractEntityEvent e) {
        if (!(e.getRightClicked() instanceof ItemFrame) && !(e.getRightClicked() instanceof Allay)) return;
        if (has(e.getPlayer().getInventory().getItem(e.getHand()), Protection.LIE)) {
            e.setCancelled(true);
            notice(e.getPlayer(), "Cet item est lié à toi : il ne peut pas quitter ton inventaire.");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        if (has(e.getPlayerItem(), Protection.LIE)) {
            e.setCancelled(true);
            notice(e.getPlayer(), "Cet item est lié à toi : il ne peut pas quitter ton inventaire.");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastNotice.remove(e.getPlayer().getUniqueId());
    }
}
