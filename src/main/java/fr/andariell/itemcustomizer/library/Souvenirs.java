package fr.andariell.itemcustomizer.library;

import fr.andariell.itemcustomizer.action.ActionSigner;
import fr.andariell.itemcustomizer.action.ActionStore;
import fr.andariell.itemcustomizer.action.ItemBehavior;
import fr.andariell.itemcustomizer.action.ItemBehavior.Protection;
import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import fr.andariell.itemcustomizer.text.TextSource;
import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Bouteille souvenir : une boisson-récompense bue laisse une bouteille vide à son nom au lieu d'une bouteille
 * ordinaire. Elle garde les lignes de description ajoutées avec ItemCustomizer (« Cuvée de Noël 2026 — n°3/10 »), dit
 * qui l'a bue et quand, reprend le certificat (toujours vérifiable avec /ic info) et les protections de la boisson,
 * plus « Pas un ingrédient » et « Pas d'enclume ». Elle ne se remplit pas : remplie d'eau, elle deviendrait une fiole
 * ordinaire et le souvenir serait perdu.
 * <p>
 * Marche pour toute potion, boissons de TheBrewingProject comprises : il écoute en dernier et reprend tel quel le
 * remplacement posé ici. Le réglage est une simple marque sur la boisson : une marque fabriquée en créatif ne donne
 * qu'une bouteille à un nom, jamais un certificat (il n'est repris que s'il est valide).
 */
public final class Souvenirs implements Listener {

    /** Réglage posé sur la boisson. */
    static final NamespacedKey ENABLED = NamespacedKey.fromString("itemcustomizer:souvenir");
    /** Sur la bouteille : qui l'a bue et quand (date ISO). */
    static final NamespacedKey DRUNK_BY = NamespacedKey.fromString("itemcustomizer:souvenir_buveur");
    static final NamespacedKey DRUNK_ON = NamespacedKey.fromString("itemcustomizer:souvenir_date");
    /** Blocs qui rempliraient la bouteille d'un clic droit (eau, miel). */
    private static final Set<Material> FILLING_BLOCKS = Set.of(Material.WATER_CAULDRON, Material.BEEHIVE,
            Material.BEE_NEST);

    /** Qui a bu la boisson de cette bouteille, et quand. */
    public record Drunk(String player, String date) {
    }

    private final ActionStore store;
    private final ActionSigner signer;
    private final Supplier<DateTimeFormatter> dateFormat;

    public Souvenirs(ActionStore store, ActionSigner signer, Supplier<DateTimeFormatter> dateFormat) {
        this.store = store;
        this.signer = signer;
        this.dateFormat = dateFormat;
    }

    /** Le réglage a-t-il un sens pour cet item ? Une potion (boissons de TheBrewingProject comprises), qui ne s'empile pas. */
    public static boolean applies(ItemStack item) {
        return item != null && item.getType() == Material.POTION;
    }

    public static boolean enabled(ItemStack item) {
        return item != null && !item.isEmpty() && item.getPersistentDataContainer().has(ENABLED);
    }

    /** Active ou retire le réglage. */
    public static void set(ItemMeta meta, boolean on) {
        if (on) meta.getPersistentDataContainer().set(ENABLED, PersistentDataType.BOOLEAN, true);
        else meta.getPersistentDataContainer().remove(ENABLED);
    }

    /** Buveur et date si l'item est une bouteille souvenir, sinon null. */
    public static Drunk drunk(ItemStack item) {
        if (item == null || item.isEmpty()) return null;
        var pdc = item.getPersistentDataContainer();
        String by = pdc.get(DRUNK_BY, PersistentDataType.STRING);
        String on = pdc.get(DRUNK_ON, PersistentDataType.STRING);
        return by == null || on == null ? null : new Drunk(by, on);
    }

    /**
     * La boisson part, la bouteille souvenir la remplace. Seulement pour une boisson seule dans sa case : avec une
     * pile, la bouteille irait ailleurs, et si la consommation était annulée plus loin, un souvenir (certifié) serait
     * sorti pour rien.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrink(PlayerItemConsumeEvent e) {
        ItemStack drink = e.getItem();
        if (!applies(drink) || !enabled(drink) || drink.getAmount() != 1) return;
        e.setReplacement(souvenir(drink, e.getPlayer()));
    }

    ItemStack souvenir(ItemStack drink, Player player) {
        ItemStack bottle = new ItemStack(Material.GLASS_BOTTLE);
        LocalDate today = LocalDate.now();
        Certificate.Read cert = Certificate.read(drink, signer);
        bottle.editMeta(meta -> {
            meta.displayName(Component.text("Bouteille vide : ", NamedTextColor.GRAY).append(drink.effectiveName())
                    .decoration(TextDecoration.ITALIC, false));
            List<Component> lore = new ArrayList<>(ownLore(drink));
            if (!lore.isEmpty()) lore.add(Component.empty());
            lore.add(Msg.item("<gray>Bue par <white><p></white> le <white><d></white>.", Msg.ph("p", player.getName()),
                    Msg.ph("d", dateFormat.get().format(LocalDateTime.now()))));
            if (cert.status() == Certificate.Status.VALID) lore.add(Msg.item("<dark_gray>Authenticité vérifiable par le staff"));
            meta.lore(lore);
            var pdc = meta.getPersistentDataContainer();
            pdc.set(DRUNK_BY, PersistentDataType.STRING, player.getName());
            pdc.set(DRUNK_ON, PersistentDataType.STRING, today.toString());
        });
        bottle.setData(DataComponentTypes.MAX_STACK_SIZE, 1); // chaque souvenir reste à part
        // Le certificat signe la récompense (id, joueur, date, numéro), pas l'item : il reste valide sur la bouteille.
        if (cert.status() == Certificate.Status.VALID) {
            var from = drink.getPersistentDataContainer();
            String payload = from.get(Certificate.PAYLOAD, PersistentDataType.STRING);
            String signature = from.get(Certificate.SIGNATURE, PersistentDataType.STRING);
            bottle.editPersistentDataContainer(pdc -> {
                pdc.set(Certificate.PAYLOAD, PersistentDataType.STRING, payload);
                pdc.set(Certificate.SIGNATURE, PersistentDataType.STRING, signature);
            });
        }
        if (store.available()) {
            ItemBehavior b = store.behavior(drink);
            Set<Protection> protections = EnumSet.of(Protection.INGREDIENT, Protection.ENCLUME);
            if (b != null) protections.addAll(b.protections());
            store.write(bottle, ItemBehavior.empty().withProtections(protections));
        }
        return bottle;
    }

    /**
     * Lignes de description écrites avec ItemCustomizer (elles ont leur texte source) : le souvenir garde la
     * dédicace, pas les lignes techniques d'un autre plugin (étapes de brassage...).
     */
    private static List<Component> ownLore(ItemStack drink) {
        ItemMeta meta = drink.getItemMeta();
        List<Component> lore = ItemText.lore(meta);
        List<String> sources = TextSource.lore(meta, lore.size());
        List<Component> out = new ArrayList<>();
        for (int i = 0; i < lore.size(); i++) if (!sources.get(i).isEmpty()) out.add(lore.get(i));
        return out;
    }

    private static boolean isSouvenir(ItemStack item) {
        return item != null && item.getType() == Material.GLASS_BOTTLE && drunk(item) != null;
    }

    /** Pas de remplissage d'un clic droit : eau (source, chaudron), miel, souffle du dragon. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!isSouvenir(e.getItem())) return;
        e.setUseItemInHand(Event.Result.DENY);
        if (e.getClickedBlock() != null && FILLING_BLOCKS.contains(e.getClickedBlock().getType())) {
            e.setUseInteractedBlock(Event.Result.DENY);
        }
    }

    /** Ni par un distributeur tourné vers de l'eau. */
    @EventHandler(ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent e) {
        if (isSouvenir(e.getItem())) e.setCancelled(true);
    }
}
