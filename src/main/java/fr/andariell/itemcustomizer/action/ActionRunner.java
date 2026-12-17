package fr.andariell.itemcustomizer.action;

import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Exécute les actions d'un item. Chaque action est isolée : une valeur devenue invalide (son retiré d'un pack, effet
 * d'un datapack désinstallé...) est ignorée sans empêcher les suivantes.
 * <p>
 * Variables : {joueur} = pseudo ; {cible} = pseudo de la cible si c'est un joueur, sinon son UUID (utilisable comme
 * sélecteur dans une commande) ; {cible_nom} = nom affiché de la cible, dans les messages seulement : un nom de
 * créature est choisi librement (étiquette, enclume) et ne doit jamais finir dans une commande.
 * <p>
 * Une commande ne part que si config.yml la permet encore (voir {@link AllowedCommands}), même signée : la liste a pu
 * être réduite depuis la création de l'item.
 */
public final class ActionRunner {

    private final Supplier<AllowedCommands> allowed;
    private final Logger log;

    public ActionRunner(Supplier<AllowedCommands> allowed, Logger log) {
        this.allowed = allowed;
        this.log = log;
    }

    /** {@code target} : entité frappée ou éliminée (null pour les autres déclencheurs). */
    public void run(Player p, List<ItemBehavior.Action> actions, Entity target) {
        String cible = target == null ? "" : target instanceof Player tp ? tp.getName() : target.getUniqueId().toString();
        for (ItemBehavior.Action a : actions) {
            try {
                if (!allowed.get().allows(a)) throw new IllegalArgumentException("commande non permise par config.yml");
                String value = a.type().command ? AllowedCommands.resolve(a.value(), p.getName(), cible)
                        : a.value().replace("{joueur}", p.getName()).replace("{cible}", cible);
                if (a.type() == ItemBehavior.Type.MESSAGE) {
                    String name = target == null ? "" : PlainTextComponentSerializer.plainText().serialize(target.name());
                    value = value.replace("{cible_nom}", Msg.escape(name));
                }
                run(p, a, value);
            } catch (RuntimeException e) {
                log.log(Level.WARNING, "Action « " + a.type().code + " " + a.value() + " » impossible pour "
                        + p.getName() + " : " + e.getMessage(), e);
            }
        }
    }

    private void run(Player p, ItemBehavior.Action a, String value) {
        String[] parts = value.split("\\s+");
        switch (a.type()) {
            case MESSAGE -> p.sendMessage(ItemText.parse(value));
            case SON -> {
                // Joué à l'endroit du joueur : ceux qui sont autour l'entendent aussi.
                float volume = parts.length > 1 ? Float.parseFloat(parts[1]) : 1f;
                float pitch = parts.length > 2 ? Float.parseFloat(parts[2]) : 1f;
                p.getWorld().playSound(Sound.sound(Key.key(parts[0]), Sound.Source.PLAYER, volume, pitch),
                        p.getX(), p.getY(), p.getZ());
            }
            case EFFET -> {
                PotionEffectType type = RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT)
                        .get(Key.key(parts[0]));
                if (type == null) throw new IllegalArgumentException("effet inconnu");
                float chance = parts.length > 3 ? Float.parseFloat(parts[3]) : 1f;
                if (chance < 1 && ThreadLocalRandom.current().nextFloat() >= chance) return;
                p.addPotionEffect(new PotionEffect(type, Integer.parseInt(parts[1]), Integer.parseInt(parts[2])));
            }
            case PARTICULES -> {
                Particle particle = RegistryAccess.registryAccess().getRegistry(RegistryKey.PARTICLE_TYPE)
                        .get(Key.key(parts[0]));
                // Une particule qui demande des données (couleur, bloc...) lèverait une erreur : refusée à la création.
                if (particle == null || particle.getDataType() != Void.class) {
                    throw new IllegalArgumentException("particule inconnue ou non prise en charge");
                }
                int count = parts.length > 1 ? Integer.parseInt(parts[1]) : 20;
                Location at = p.getLocation().add(0, 1, 0);
                p.getWorld().spawnParticle(particle, at, count, 0.4, 0.6, 0.4, 0.02);
            }
            case COMMANDE -> {
                // Trace de chaque commande console : l'admin doit pouvoir vérifier ce que font les items.
                log.info(p.getName() + " a utilisé un item (" + a.trigger().code + ") → commande console : " + value);
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), value);
            }
            case COMMANDE_JOUEUR -> throw new IllegalStateException("type retiré"); // déjà refusé par AllowedCommands
        }
    }
}
