package fr.andariell.itemcustomizer.action;

import fr.andariell.itemcustomizer.Perms;
import fr.andariell.itemcustomizer.action.ItemBehavior.Trigger;
import fr.andariell.itemcustomizer.edit.Values;
import fr.andariell.itemcustomizer.text.Msg;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.KnowledgeBookMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Déclenche les actions d'un item (clic droit ou gauche, coup porté, élimination, consommation), avec temps de
 * recharge et utilisations limitées, communs à tous les déclencheurs de l'item.
 */
public final class ActionListener implements Listener {

    /** Un clic sur un bloc peut produire deux événements (bloc puis air) : on n'en garde qu'un. */
    private static final long DEBOUNCE_MS = 150;
    /** Avertissement « item non reconnu » au plus une fois par minute et par joueur, pour ne pas inonder la console. */
    private static final long WARN_MS = 60_000;

    private final ActionStore store;
    private final ActionRunner runner;
    private final Supplier<AllowedCommands> allowed;
    private final Msg msg;
    private final Logger log;
    /** Dernier déclenchement par joueur et par déclencheur (index = Trigger#ordinal). */
    private final Map<UUID, long[]> lastUse = new HashMap<>();
    private final Map<UUID, Long> lastWarn = new HashMap<>();
    private final Map<UUID, Long> lastRefusal = new HashMap<>();

    public ActionListener(ActionStore store, ActionRunner runner, Supplier<AllowedCommands> allowed, Msg msg, Logger log) {
        this.store = store;
        this.runner = runner;
        this.allowed = allowed;
        this.msg = msg;
        this.log = log;
    }

    /**
     * HIGH : après les plugins de protection (priorité normale), qui peuvent interdire l'usage d'un item dans une
     * zone ; pas ignoreCancelled, car un clic dans le vide arrive déjà « annulé » par Bukkit.
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Trigger trigger = switch (e.getAction()) {
            case RIGHT_CLICK_AIR, RIGHT_CLICK_BLOCK -> Trigger.CLIC_DROIT;
            case LEFT_CLICK_AIR, LEFT_CLICK_BLOCK -> Trigger.CLIC_GAUCHE;
            default -> null;
        };
        EquipmentSlot hand = e.getHand();
        ItemStack item = e.getItem();
        if (trigger == null || hand == null || item == null) return;
        if (e.useItemInHand() == Event.Result.DENY) {
            explainRefusal(e.getPlayer(), item, trigger);
            return;
        }
        if (trigger == Trigger.CLIC_DROIT && vanishesForNothing(item)) e.setUseItemInHand(Event.Result.DENY);
        ItemBehavior b = read(e.getPlayer(), item);
        if (b == null) {
            if (trigger == Trigger.CLIC_DROIT && store.asksToBlockUse(item)) e.setUseItemInHand(Event.Result.DENY);
            return;
        }
        if (trigger == Trigger.CLIC_DROIT && ActionStore.blocksUse(b)) {
            e.setUseItemInHand(Event.Result.DENY);
            e.setUseInteractedBlock(Event.Result.DENY);
        }
        fire(e.getPlayer(), item, hand, b, trigger, null);
    }

    /** Clic refusé avant nous (zone protégée, autre plugin) : le dire à l'équipe, qui croirait l'item cassé. */
    private void explainRefusal(Player p, ItemStack item, Trigger trigger) {
        if (!p.hasPermission(Perms.ANIMATEUR)) return;
        ItemBehavior b = store.behavior(item);
        if (b != null && !b.actions(trigger).isEmpty()) {
            p.sendActionBar(Msg.parse("<red>Clic refusé par la zone ou par un autre plugin."));
        }
    }

    /**
     * Livre de connaissance sans recette : en survie, Minecraft le détruit au clic droit sans rien donner (pas en
     * créatif, où l'on ne s'en aperçoit donc pas en créant un grimoire ou une bible).
     */
    private static boolean vanishesForNothing(ItemStack item) {
        return item.getType() == Material.KNOWLEDGE_BOOK && item.getItemMeta() instanceof KnowledgeBookMeta meta
                && !meta.hasRecipes();
    }

    /** Coup porté au corps à corps (pas les flèches : l'arc n'est plus forcément en main à l'impact). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p) || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        ItemStack item = p.getInventory().getItemInMainHand();
        ItemBehavior b = read(p, item);
        if (b != null) fire(p, item, EquipmentSlot.HAND, b, Trigger.FRAPPE, e.getEntity());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onKill(EntityDeathEvent e) {
        Player p = e.getEntity().getKiller();
        if (p == null || p.equals(e.getEntity())) return;
        ItemStack item = p.getInventory().getItemInMainHand();
        ItemBehavior b = read(p, item);
        if (b != null) fire(p, item, EquipmentSlot.HAND, b, Trigger.ELIMINATION, e.getEntity());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent e) {
        ItemBehavior b = read(e.getPlayer(), e.getItem());
        if (b == null) return;
        if (refusesCommand(e.getPlayer(), b.actions(Trigger.CONSOMMATION))) {
            e.setCancelled(true); // sinon l'item serait perdu sans avoir rien fait
            return;
        }
        fire(e.getPlayer(), e.getItem(), e.getHand(), b, Trigger.CONSOMMATION, null);
    }

    /**
     * Une commande de ces actions n'est pas (ou plus) permise par config.yml ? Alors rien ne se lance et rien n'est
     * décompté : une récompense à usage unique ne doit pas disparaître pour rien. La console dit quoi corriger, au plus
     * une fois par minute et par joueur.
     */
    private boolean refusesCommand(Player p, List<ItemBehavior.Action> actions) {
        List<ItemBehavior.Action> refused = allowed.get().refused(actions);
        if (refused.isEmpty()) return false;
        p.sendActionBar(Msg.parse("<red>Cet item lance une commande non permise ici : préviens l'équipe."));
        long now = System.currentTimeMillis();
        Long last = lastRefusal.get(p.getUniqueId());
        if (last != null && now - last < WARN_MS) return true;
        lastRefusal.put(p.getUniqueId(), now);
        ItemBehavior.Action a = refused.getFirst();
        log.warning("Item de " + p.getName() + " bloqué, sans être usé : « " + a.value() + " », " + allowed.get().problem(a)
                + (a.type() == ItemBehavior.Type.COMMANDE_JOUEUR ? "."
                : ". Pour permettre une commande : config.yml, " + AllowedCommands.PATH + "."));
        return true;
    }

    /** Comportement valide de l'item ; null sinon (avertit, au plus une fois par minute, si la signature est fausse). */
    private ItemBehavior read(Player p, ItemStack item) {
        ActionStore.Read read = store.read(item);
        if (read.status() == ActionStore.Status.INVALID) warnInvalid(p);
        return read.status() == ActionStore.Status.VALID ? read.behavior() : null;
    }

    private void fire(Player p, ItemStack item, EquipmentSlot hand, ItemBehavior b, Trigger trigger, Entity target) {
        List<ItemBehavior.Action> actions = b.actions(trigger);
        if (actions.isEmpty()) return;
        boolean deliberate = trigger != Trigger.FRAPPE && trigger != Trigger.ELIMINATION;
        if (!p.hasPermission(Perms.UTILISER)) {
            if (deliberate) msg.send(p, "<red>Tu ne peux pas utiliser cet item.");
            return;
        }

        long now = System.currentTimeMillis();
        long[] last = lastUse.computeIfAbsent(p.getUniqueId(), k -> new long[Trigger.values().length]);
        if (now - last[trigger.ordinal()] < DEBOUNCE_MS) return;
        last[trigger.ordinal()] = now;
        if (refusesCommand(p, actions)) return;

        // Temps de recharge rangé dans les données du joueur : il survit à une déconnexion et à un redémarrage
        // (sinon se reconnecter suffirait à le contourner), et il est partagé par toutes les copies de l'item.
        // Un essai de l'équipe en créatif n'use rien : sinon la recharge lancée en créant l'item le fait paraître cassé
        // quand on l'essaie ensuite en survie.
        if (isTrial(p)) {
            runner.run(p, actions, target);
            return;
        }
        double left = rechargeLeft(p, b);
        if (left > 0) {
            if (trigger != Trigger.ELIMINATION) {
                p.sendActionBar(Msg.parse("<red>Recharge : encore <white>" + Values.time(Math.ceil(left * 10) / 10)));
            }
            return;
        }
        NamespacedKey cdKey = rechargeKey(b);
        var playerData = p.getPersistentDataContainer();
        playerData.remove(cdKey);

        // Utilisation décomptée AVANT d'exécuter : une action qui échoue ne rend pas l'item réutilisable. Un item
        // mangé ou bu disparaît de lui-même : rien à décompter.
        if (b.maxUses() > 0 && trigger != Trigger.CONSOMMATION) consumeUse(p, hand, item, b);
        if (b.cooldown() > 0) playerData.set(cdKey, PersistentDataType.LONG, now + Math.round(b.cooldown() * 1000));
        runner.run(p, actions, target);
    }

    /**
     * Essai en créatif, par qui pourrait de toute façon changer ces réglages : ni recharge, ni utilisation décomptée.
     * Pas pour un animateur, qui ne fait que distribuer.
     */
    public static boolean isTrial(Player p) {
        return p.getGameMode() == GameMode.CREATIVE && p.hasPermission(Perms.STAFF);
    }

    /** Secondes avant que ce joueur puisse réutiliser l'item (0 : prêt). */
    public static double rechargeLeft(Player p, ItemBehavior b) {
        Long until = p.getPersistentDataContainer().get(rechargeKey(b), PersistentDataType.LONG);
        return until == null ? 0 : Math.max(0, (until - System.currentTimeMillis()) / 1000.0);
    }

    private static NamespacedKey rechargeKey(ItemBehavior b) {
        return new NamespacedKey("itemcustomizer", "recharge_" + b.id());
    }

    /** Retire une utilisation ; à la dernière, l'item est consommé et la pile suivante repart à neuf. */
    private void consumeUse(Player p, EquipmentSlot hand, ItemStack item, ItemBehavior b) {
        int left = ActionStore.usesLeft(item, b) - 1;
        ItemStack updated = item.clone();
        if (left <= 0) {
            updated.setAmount(updated.getAmount() - 1);
            if (updated.getAmount() > 0) {
                updated.editPersistentDataContainer(pdc -> ActionStore.setUsesLeft(pdc, b.maxUses()));
            }
        } else {
            updated.editPersistentDataContainer(pdc -> ActionStore.setUsesLeft(pdc, left));
            p.sendActionBar(Msg.parse("<gray>Utilisations restantes : <white>" + left + "/" + b.maxUses()));
        }
        p.getInventory().setItem(hand, updated.getAmount() > 0 ? updated : null);
    }

    private void warnInvalid(Player p) {
        long now = System.currentTimeMillis();
        Long last = lastWarn.get(p.getUniqueId());
        if (last != null && now - last < WARN_MS) return;
        lastWarn.put(p.getUniqueId(), now);
        if (!store.available()) {
            msg.send(p, "<red>Les pouvoirs des items sont désactivés (voir la console).");
            return;
        }
        // Signature invalide : item fabriqué hors du plugin (créatif, éditeur NBT) ou venu d'un serveur avec une
        // autre clé. Rien n'est exécuté.
        msg.send(p, "<red>Cet item a des pouvoirs non reconnus par le serveur : ils sont ignorés.");
        log.warning(p.getName() + " a utilisé un item aux pouvoirs non signés par ce serveur (ignorés). S'il vient d'un "
                + "autre de tes serveurs : copie aussi son fichier cle-actions.key, puis redémarre.");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastUse.remove(e.getPlayer().getUniqueId());
        lastWarn.remove(e.getPlayer().getUniqueId());
        lastRefusal.remove(e.getPlayer().getUniqueId());
    }
}
