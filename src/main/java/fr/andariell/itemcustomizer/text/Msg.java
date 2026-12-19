package fr.andariell.itemcustomizer.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Messages du plugin. Les textes écrits ici sont du MiniMessage complet ; un texte venant d'un joueur n'y est jamais
 * concaténé : il passe par {@link #ph} (inséré tel quel, sans être interprété) ou par {@link #escape}.
 */
public final class Msg {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final Supplier<String> prefix;
    private final Supplier<String> command;
    /** Voir {@link #hold}. Par thread : un message envoyé d'ailleurs au même moment part normalement. */
    private final ThreadLocal<Held> held = new ThreadLocal<>();

    private record Held(CommandSender to, List<Component> messages) {
    }

    public Msg(Supplier<String> prefix, Supplier<String> command) {
        this.prefix = prefix;
        this.command = command;
    }

    /** « /ic », ou le nom qui marche sur ce serveur si un autre plugin a pris /ic : à écrire dans tout texte affiché. */
    public String command() {
        return "/" + command.get();
    }

    public void send(CommandSender to, String miniMessage, TagResolver... resolvers) {
        Held kept = held.get();
        if (kept != null && kept.to().equals(to)) kept.messages().add(MM.deserialize(miniMessage, resolvers));
        else to.sendMessage(MM.deserialize(prefix.get() + miniMessage, resolvers));
    }

    /**
     * Les messages que {@code action} aurait envoyés à {@code to}, gardés au lieu de partir dans son chat : une fenêtre
     * peut ainsi montrer elle-même pourquoi une réponse est refusée. Sinon, les remettre avec {@link #deliver}.
     */
    public List<Component> hold(CommandSender to, Runnable action) {
        Held before = held.get();
        Held now = new Held(to, new ArrayList<>());
        held.set(now);
        try {
            action.run();
        } finally {
            if (before == null) held.remove();
            else held.set(before);
        }
        return now.messages();
    }

    /** Envoie des messages gardés par {@link #hold}. */
    public void deliver(CommandSender to, List<Component> messages) {
        for (Component message : messages) to.sendMessage(MM.deserialize(prefix.get()).append(message));
    }

    public static Component parse(String miniMessage, TagResolver... resolvers) {
        return MM.deserialize(miniMessage == null ? "" : miniMessage, resolvers);
    }

    /** Texte pour le nom ou la description d'une icône de menu (sans l'italique par défaut de Minecraft). */
    public static Component item(String miniMessage, TagResolver... resolvers) {
        return parse(miniMessage, resolvers).decoration(TextDecoration.ITALIC, false);
    }

    /** Texte inséré tel quel : les balises qu'il contient s'affichent sans être interprétées. */
    public static TagResolver ph(String key, String value) {
        return Placeholder.unparsed(key, value);
    }

    public static TagResolver ph(String key, Component value) {
        return Placeholder.component(key, value);
    }

    public static String escape(String s) {
        return MM.escapeTags(s);
    }
}
