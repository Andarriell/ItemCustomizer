package fr.andariell.itemcustomizer.pack;

import fr.andariell.itemcustomizer.Perms;
import fr.andariell.itemcustomizer.Settings;
import fr.andariell.itemcustomizer.text.Msg;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Pack de ressources du serveur (pack dans config.yml) : décor des menus, icônes d'effets, cadres d'infobulle et textures
 * d'objets. Seul celui qui l'a chargé les voit. Les textures d'objets ne demandent rien ici : le pack reconnaît l'item à
 * son identifiant (voir ItemLibrary.ID_TAG). Pour les autres, rien ne change : des textures absentes donneraient des caractères inconnus et des damiers violets.
 */
public final class ServerPack implements Listener {

    private final Plugin plugin;
    private final Supplier<Settings.Pack> settings;
    private final Logger log;
    private final Set<UUID> loaded = ConcurrentHashMap.newKeySet();
    /** Joueurs connectés à qui ce pack a été proposé : celui qui a refusé n'est pas redemandé à chaque /ic reload. */
    private final Set<UUID> asked = ConcurrentHashMap.newKeySet();
    /** Pack proposé aux joueurs connectés (null : aucun), pour le leur retirer si config.yml en change. */
    private Settings.Pack offered;
    /** Lus aussi par les threads réseau. */
    private volatile TooltipFrames frames = TooltipFrames.NONE;
    /** null : pas encore utile, ou impossible sur cette version du serveur. */
    private PacketItems packets;

    public ServerPack(Plugin plugin, Supplier<Settings.Pack> settings) {
        this.plugin = plugin;
        this.settings = settings;
        this.log = plugin.getLogger();
    }

    /** Couleur des titres sur le décor des menus ; null : ce joueur n'a pas le décor. */
    public TextColor menuTitle(Player player) {
        return offered != null && offered.menus() && loaded.contains(player.getUniqueId()) ? offered.titleColor() : null;
    }

    /** A-t-il l'icône de chaque effet de potion ? */
    public boolean effects(Player player) {
        return offered != null && offered.effects() && loaded.contains(player.getUniqueId());
    }

    /** Au démarrage et après /ic reload : retire l'ancien pack s'il a changé, et propose celui d'aujourd'hui. */
    public void refresh() {
        Settings.Pack old = offered;
        offered = settings.get();
        boolean sameFile = old != null && offered != null && old.id().equals(offered.id()) && old.url().equals(offered.url());
        TooltipFrames before = frames;
        frames = offered == null ? TooltipFrames.NONE : new TooltipFrames(offered.frames(), offered.combined(), offered.frameWidths(),
                offered.menuFrames(), offered.centered(), offered.indent());
        if (!frames.none() && packets == null) {
            packets = PacketItems.create(new Frames(), log);
        }
        if (!sameFile) asked.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (loaded.contains(p.getUniqueId())) {
                if (!sameFile) {
                    unload(p); // avant de retirer le pack : ses cadres n'existeront plus
                    p.removeResourcePacks(old.id());
                } else if (!before.equals(frames)) {
                    show(p);
                }
            }
            offer(p);
        }
    }

    /** Lit {@link #frames} à chaque item : ils suivent config.yml. */
    private final class Frames implements PacketItems.Retouch {
        @Override
        public ItemStack toPlayer(ItemStack item, boolean plainName) {
            return frames.dress(item, !plainName);
        }

        @Override
        public ItemStack fromPlayer(ItemStack item) {
            return TooltipFrames.undress(item);
        }

        @Override
        public String typed(String name) {
            return TooltipFrames.typed(name);
        }
    }

    /** À l'arrêt du plugin : chacun retrouve les infobulles ordinaires. */
    public void close() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            unload(p);
            if (packets != null) packets.remove(p);
        }
    }

    /** Les textures d'objets et les cadres d'infobulle concernent tous les joueurs ; le décor seul, ceux qui ouvrent les menus. */
    private void offer(Player p) {
        if (offered == null || !offered.forEveryone() && !p.hasPermission(Perms.ANIMATEUR)) return;
        if (!asked.add(p.getUniqueId())) return;
        p.sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                .packs(ResourcePackInfo.resourcePackInfo(offered.id(), offered.url(), offered.sha1()))
                .prompt(Msg.parse("<gold>Textures du serveur<newline><gray>" + (offered.required()
                        ? "Elles sont demandées pour jouer ici."
                        : "Facultatif : sans elles, les menus et les objets gardent l'apparence de Minecraft.")))
                .required(offered.required()).replace(false).build());
    }

    /** Branche la retouche des items si elle sert, et renvoie l'inventaire pour qu'elle s'y voie. */
    private void show(Player p) {
        if (packets == null) return;
        if (frames.none()) packets.stop(p);
        else packets.start(p);
        packets.plainNames(p, anvil(p.getOpenInventory().getType()));
        p.updateInventory();
    }

    private void unload(Player p) {
        if (!loaded.remove(p.getUniqueId()) || packets == null) return;
        packets.stop(p);
        p.updateInventory();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        offer(e.getPlayer());
    }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent e) {
        // Le serveur peut envoyer d'autres packs : seul le nôtre compte.
        if (offered == null || !offered.id().equals(e.getID())) return;
        Player p = e.getPlayer();
        switch (e.getStatus()) {
            case SUCCESSFULLY_LOADED -> {
                if (loaded.add(p.getUniqueId())) show(p);
            }
            case ACCEPTED, DOWNLOADED -> {
                // En cours : rien ne change tant que le pack n'est pas chargé.
            }
            case FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD -> {
                unload(p);
                asked.remove(p.getUniqueId()); // ce n'est pas un refus : /ic reload le proposera de nouveau
                log.warning("Pack de ressources non chargé par le jeu de " + p.getName() + " (" + e.getStatus() + "). Si tout le monde est "
                        + "concerné, vérifier pack.adresse et pack.sha1.");
            }
            default -> unload(p);
        }
    }

    /** L'événement précède l'envoi de l'enclume et de son contenu : les noms y arrivent donc déjà tels quels. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent e) {
        if (frames.movesNames() && anvil(e.getView().getType()) && e.getPlayer() instanceof Player p && framed(p)) packets.plainNames(p, true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!anvil(e.getView().getType()) || !(e.getPlayer() instanceof Player p) || !framed(p)) return;
        packets.plainNames(p, false);
        // Au tick suivant, l'enclume fermée : les noms de l'inventaire retrouvent leur place.
        if (plugin.isEnabled() && e.getReason() != InventoryCloseEvent.Reason.DISCONNECT) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline()) p.updateInventory();
            });
        }
    }

    private boolean framed(Player p) {
        return packets != null && loaded.contains(p.getUniqueId());
    }

    private static boolean anvil(InventoryType type) {
        return type == InventoryType.ANVIL;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        loaded.remove(e.getPlayer().getUniqueId());
        asked.remove(e.getPlayer().getUniqueId());
    }
}
