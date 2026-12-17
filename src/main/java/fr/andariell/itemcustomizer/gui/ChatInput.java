package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.text.Msg;
import fr.andariell.itemcustomizer.text.TextSource;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.IntSupplier;

/** Saisie d'un texte dans le chat (nom, ligne de description) pendant l'édition. */
public final class ChatInput implements Listener {

    /** Comparée par identité (pas un record) : l'expiration d'une ancienne saisie ne doit pas annuler la suivante. */
    private static final class Prompt {
        private final Consumer<String> callback;

        private Prompt(Consumer<String> callback) {
            this.callback = callback;
        }
    }

    private final Plugin plugin;
    private final Msg msg;
    private final IntSupplier delaySeconds;
    /** Le chat arrive sur un autre thread que le jeu : table concurrente. */
    private final Map<UUID, Prompt> prompts = new ConcurrentHashMap<>();

    public ChatInput(Plugin plugin, Msg msg, IntSupplier delaySeconds) {
        this.plugin = plugin;
        this.msg = msg;
        this.delaySeconds = delaySeconds;
    }

    /**
     * Ferme le menu et attend la prochaine ligne de chat du joueur, puis appelle {@code callback} sur le thread
     * principal avec le texte, ou null s'il a écrit « annuler ».
     */
    public void ask(Player player, String question, Consumer<String> callback) {
        ask(player, question, null, callback);
    }

    /**
     * Comme {@link #ask(Player, String, Consumer)}, avec un lien qui remet {@code current} (texte actuel) dans la
     * zone de saisie du chat : on corrige une faute sans tout retaper.
     */
    public void ask(Player player, String question, String current, Consumer<String> callback) {
        int delay = delaySeconds.getAsInt();
        Prompt prompt = new Prompt(callback);
        prompts.put(player.getUniqueId(), prompt);
        // Sans ce message, le joueur qui écrit encore enverrait son texte à tout le serveur sans comprendre pourquoi.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (prompts.remove(player.getUniqueId(), prompt)) {
                msg.send(player, "<red>Temps écoulé : <gray>ton prochain message ira dans le chat public. Rouvre "
                        + "<white>" + msg.command() + "</white> pour reprendre.");
            }
        }, delay * 20L);
        player.closeInventory();
        msg.send(player, question);
        if (current != null && !current.isBlank()) player.sendMessage(suggestion(current));
        msg.send(player, "<gray>Tape <white>annuler</white> pour revenir. <dark_gray>(" + delay + " s)");
    }

    /** Lien « reprendre le texte actuel », ou une explication si le texte ne tient pas dans la zone de saisie. */
    static Component suggestion(String current) {
        if (current.length() > TextSource.CHAT_MAX) {
            return Component.text("  (texte actuel trop long pour être repris dans le chat)", NamedTextColor.DARK_GRAY);
        }
        return Component.text("  [✎ Reprendre le texte actuel]", NamedTextColor.AQUA)
                .clickEvent(ClickEvent.suggestCommand(current))
                .hoverEvent(HoverEvent.showText(Component.text("Clic : le texte s'écrit dans le chat, à corriger.",
                                NamedTextColor.GRAY)
                        .append(Component.newline())
                        .append(Component.text(current, NamedTextColor.WHITE))));
    }

    /** Oublie la saisie en attente (le joueur a rouvert le menu autrement, par exemple). */
    public void cancel(Player player) {
        prompts.remove(player.getUniqueId());
    }

    /**
     * LOWEST : on annule le message avant que les autres plugins (chat, Discord...) ne le diffusent. Sans
     * ignoreCancelled : la saisie n'est montrée à personne, un joueur réduit au silence peut donc quand même répondre.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        Player player = e.getPlayer();
        Prompt prompt = prompts.remove(player.getUniqueId());
        if (prompt == null) return; // rien de demandé, ou délai écoulé : chat normal
        e.setCancelled(true);
        // Texte tel que tapé par le joueur : message() a pu être déjà transformé par un plugin de chat (codes &
        // convertis en couleurs, par exemple), et les couleurs seraient perdues.
        String text = e.signedMessage().message().strip();
        if (!plugin.isEnabled()) return; // arrêt en cours : plus de tâche possible
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) prompt.callback.accept(text.equalsIgnoreCase("annuler") ? null : text);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        prompts.remove(e.getPlayer().getUniqueId());
    }
}
