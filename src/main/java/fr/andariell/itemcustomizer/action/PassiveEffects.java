package fr.andariell.itemcustomizer.action;

import fr.andariell.itemcustomizer.Perms;
import fr.andariell.itemcustomizer.action.ItemBehavior.Passive;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Registry;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Effets passifs : un effet de potion tant que l'item est porté ou tenu (voir {@link ItemBehavior.Slot}).
 * <p>
 * Coût maîtrisé : chaque joueur est vérifié une fois par seconde, les joueurs étant répartis sur les 20 ticks (pas de
 * pic toutes les secondes), et une signature déjà vérifiée n'est pas recalculée (cache d'ActionStore).
 * <p>
 * Les effets durent {@link #DURATION} ticks et sont renouvelés : sous 10 s, l'icône clignote (et la vision nocturne
 * aussi), et un effet infini resterait à vie sur le joueur si le serveur s'arrêtait brutalement. Quand l'item quitte
 * sa place, l'effet n'est retiré que s'il est bien le nôtre (même niveau, durée courte, sans particules) : une potion
 * bue par le joueur n'est pas touchée.
 */
public final class PassiveEffects implements Listener {

    static final int DURATION = 300;
    /** Renouvelé sous ce seuil : toujours au-dessus des 200 ticks où l'icône se met à clignoter. */
    private static final int REFRESH_BELOW = 240;
    /** Index de PlayerInventory#getContents : 0-35 sac, 36 pieds, 37 jambes, 38 torse, 39 tête, 40 main secondaire. */
    private static final int FEET = 36, LEGS = 37, CHEST = 38, HEAD = 39, OFF_HAND = 40;

    private final ActionStore store;
    private final Registry<PotionEffectType> effects = RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT);
    /** Effets que nous avons posés, par joueur (effet → niveau), pour savoir quoi retirer. Thread principal. */
    private final Map<UUID, Map<PotionEffectType, Integer>> applied = new HashMap<>();
    private long tick;

    public PassiveEffects(ActionStore store) {
        this.store = store;
    }

    /** À appeler à chaque tick (tâche répétée du plugin). */
    public void tick() {
        tick++;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (Math.floorMod(p.getEntityId() + tick, 20) == 0) update(p);
        }
    }

    private void update(Player p) {
        Map<PotionEffectType, Integer> wanted = p.isDead() || !p.hasPermission(Perms.UTILISER) ? Map.of() : wanted(p);
        Map<PotionEffectType, Integer> before = applied.getOrDefault(p.getUniqueId(), Map.of());
        for (Map.Entry<PotionEffectType, Integer> e : before.entrySet()) {
            Integer level = wanted.get(e.getKey());
            if (level == null || level < e.getValue()) removeOurs(p, e.getKey(), e.getValue());
        }
        for (Map.Entry<PotionEffectType, Integer> e : wanted.entrySet()) apply(p, e.getKey(), e.getValue());
        if (wanted.isEmpty()) applied.remove(p.getUniqueId());
        else applied.put(p.getUniqueId(), wanted);
    }

    /** Effets dus aux items du joueur (le plus haut niveau l'emporte quand deux items donnent le même effet). */
    private Map<PotionEffectType, Integer> wanted(Player p) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] contents = inv.getContents();
        int held = inv.getHeldItemSlot();
        Map<PotionEffectType, Integer> out = new HashMap<>();
        for (int i = 0; i < contents.length; i++) {
            ItemStack it = contents[i];
            if (it == null || it.isEmpty()) continue;
            ItemBehavior b = store.behavior(it);
            if (b == null || b.passives().isEmpty()) continue;
            for (Passive passive : b.passives()) {
                if (!at(passive.slot(), i, held)) continue;
                PotionEffectType type = effects.get(Key.key(passive.effect()));
                if (type != null) out.merge(type, passive.amplifier(), Math::max); // effet retiré par un datapack : ignoré
            }
        }
        return out;
    }

    private static boolean at(ItemBehavior.Slot slot, int index, int held) {
        return switch (slot) {
            case MAIN -> index == held;
            case SECONDAIRE -> index == OFF_HAND;
            case MAINS -> index == held || index == OFF_HAND;
            case TETE -> index == HEAD;
            case TORSE -> index == CHEST;
            case JAMBES -> index == LEGS;
            case PIEDS -> index == FEET;
            case ARMURE -> index >= FEET && index <= HEAD;
            case INVENTAIRE -> true;
        };
    }

    private static void apply(Player p, PotionEffectType type, int level) {
        PotionEffect cur = p.getPotionEffect(type);
        // Un effet plus fort, infini, ou du même niveau qui dure encore assez : rien à faire.
        if (cur != null && (cur.getAmplifier() > level || cur.isInfinite()
                || cur.getAmplifier() == level && cur.getDuration() >= REFRESH_BELOW)) {
            return;
        }
        // Ambiant et sans particules : discret, et reconnaissable comme le nôtre au moment de le retirer.
        p.addPotionEffect(new PotionEffect(type, DURATION, level, true, false, true));
    }

    private static void removeOurs(Player p, PotionEffectType type, int level) {
        PotionEffect cur = p.getPotionEffect(type);
        if (cur != null && cur.getAmplifier() == level && !cur.isInfinite() && cur.getDuration() <= DURATION
                && cur.isAmbient() && !cur.hasParticles()) {
            p.removePotionEffect(type);
        }
    }

    /** À l'arrêt du plugin : retire nos effets aux joueurs connectés (sinon ils dureraient encore 15 s sans contrôle). */
    public void clear() {
        for (Map.Entry<UUID, Map<PotionEffectType, Integer>> e : applied.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null) e.getValue().forEach((type, level) -> removeOurs(p, type, level));
        }
        applied.clear();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        applied.remove(e.getPlayer().getUniqueId());
    }
}
