package fr.andariell.itemcustomizer.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;

import java.util.function.Supplier;

/**
 * Messages du plugin. Les textes écrits ici sont du MiniMessage complet ; un texte venant d'un joueur n'y est jamais
 * concaténé : il passe par {@link #ph} (inséré tel quel, sans être interprété) ou par {@link #escape}.
 */
public final class Msg {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final Supplier<String> prefix;
    private final Supplier<String> command;

    public Msg(Supplier<String> prefix, Supplier<String> command) {
        this.prefix = prefix;
        this.command = command;
    }

    /** « /ic », ou le nom qui marche sur ce serveur si un autre plugin a pris /ic : à écrire dans tout texte affiché. */
    public String command() {
        return "/" + command.get();
    }

    public void send(CommandSender to, String miniMessage, TagResolver... resolvers) {
        to.sendMessage(MM.deserialize(prefix.get() + miniMessage, resolvers));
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
