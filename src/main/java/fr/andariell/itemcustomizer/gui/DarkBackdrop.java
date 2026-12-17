package fr.andariell.itemcustomizer.gui;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

/**
 * Assombrit le décor derrière une fenêtre de saisie ({@link CommandDialog}) : le client y écrit sans fond, et le texte se
 * lit mal devant la neige ou le ciel. Le jeu n'a pas de réglage pour cela ; on envoie donc une cécité au client seul. Le
 * serveur ne donne aucun effet au joueur : rien ne change pour le jeu, ni pour les autres.
 * <p>
 * Rien ne prévient quand la fenêtre se ferme autrement que par ses boutons (mort, menu ouvert par un autre plugin...).
 * L'effet est donc court, et renouvelé tant que le joueur n'a pas repris la main : il ne peut pas rester dans le noir.
 */
final class DarkBackdrop extends BukkitRunnable {

    private static final int PERIOD = 20, DURATION = 60;
    private static final PotionEffectType DARK = PotionEffectType.BLINDNESS;

    private final Player player;
    /** Une fenêtre ouverte bloque la souris : si le regard bouge, elle n'est plus là. */
    private final Location start;

    private DarkBackdrop(Player player) {
        this.player = player;
        this.start = player.getLocation();
    }

    static DarkBackdrop show(Plugin plugin, Player player) {
        DarkBackdrop backdrop = new DarkBackdrop(player);
        backdrop.runTaskTimer(plugin, 0, PERIOD);
        return backdrop;
    }

    @Override
    public void run() {
        if (!windowOpen()) {
            hide();
        } else if (!player.hasPotionEffect(DARK)) { // sinon il est déjà dans le noir, pour de vrai
            player.sendPotionEffectChange(player, new PotionEffect(DARK, DURATION, 0, false, false, false));
        }
    }

    private boolean windowOpen() {
        Location now = player.getLocation();
        return player.isConnected() && !player.isDead() && now.getYaw() == start.getYaw() && now.getPitch() == start.getPitch()
                && player.getOpenInventory().getTopInventory().getType() == InventoryType.CRAFTING;
    }

    /** Rend au client l'état réel du joueur. Sans effet la seconde fois. */
    void hide() {
        if (isCancelled()) return;
        cancel();
        if (!player.isConnected()) return;
        PotionEffect real = player.getPotionEffect(DARK);
        if (real != null) player.sendPotionEffectChange(player, real);
        else player.sendPotionEffectChangeRemove(player, DARK);
    }
}
