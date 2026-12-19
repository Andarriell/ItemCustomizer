package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Pose une {@link Question} dans une fenêtre. Une réponse refusée n'est pas perdue : la fenêtre revient avec la raison et le
 * texte à corriger. Pour un texte en couleur, « Voir le rendu » le montre sans rien enregistrer (le client ne sait pas colorer
 * ce qu'on écrit).
 */
final class AskDialog {

    private final ItemCustomizerPlugin plugin;
    private final Player player;
    private final Question question;
    private final Predicate<String> apply;
    private final BooleanSupplier here;
    private final Runnable then, gone;
    private final List<Go> more;

    /** Bouton de plus : enregistre le texte comme « Terminé », puis fait {@code then} au lieu de la suite habituelle. */
    record Go(String label, Runnable then) {
    }

    private AskDialog(ItemCustomizerPlugin plugin, Player player, Question question, Predicate<String> apply,
                      BooleanSupplier here, Runnable then, Runnable gone, List<Go> more) {
        this.plugin = plugin;
        this.player = player;
        this.question = question;
        this.apply = apply;
        this.here = here;
        this.then = then;
        this.gone = gone;
        this.more = more;
    }

    /**
     * @param apply applique la réponse et renvoie true ; false = refusée, après avoir dit pourquoi avec {@link Msg#send}
     * @param here  faux si la question n'a plus lieu d'être (item disparu, permission retirée) : rien n'est rouvert
     * @param then  suite, une fois la réponse acceptée ou après « Annuler »
     * @param gone  dit pourquoi plus rien ne s'ouvre, quand {@code apply} n'a pas pu le faire
     * @param more  autres suites possibles, une par bouton
     */
    static void open(ItemCustomizerPlugin plugin, Player player, Question question, Predicate<String> apply,
                     BooleanSupplier here, Runnable then, Runnable gone, List<Go> more) {
        AskDialog dialog = new AskDialog(plugin, player, question, apply, here, then, gone, more);
        dialog.show(dialog.start(), List.of(), false);
    }

    static void open(ItemCustomizerPlugin plugin, Player player, Question question, Predicate<String> apply,
                     BooleanSupplier here, Runnable then, Runnable gone) {
        open(plugin, player, question, apply, here, then, gone, List.of());
    }

    /** Texte de départ du champ. */
    private String start() {
        return question.current() == null ? "" : question.current();
    }

    /** {@code asked} : le rendu vient d'être demandé, il est donc montré même s'il prend toute la place. */
    private void show(String text, List<Component> problems, boolean asked) {
        List<Component> render = render(text), help = question.help().stream().map(Msg::parse).toList();
        List<Component> lines = join(problems, render, help);
        if (question.block() && !TextDialog.fits(lines)) {
            lines = asked ? join(problems, render, List.of()) : join(problems, List.of(), help);
        }
        List<TextDialog.Extra> extras = new ArrayList<>();
        if (question.render() != null) {
            extras.add(new TextDialog.Extra("Voir le rendu", typed -> {
                if (here.getAsBoolean()) show(typed, List.of(), true);
                else gone.run();
            }));
        }
        for (Go go : more) {
            extras.add(new TextDialog.Extra(go.label(), typed -> {
                // Rien n'a été écrit : on peut passer à la suite, même depuis une ligne vide.
                if (typed.equals(start()) && here.getAsBoolean()) go.then().run();
                else answer(typed, go.then());
            }));
        }
        TextDialog.open(plugin, player, Component.text(question.title()), lines,
                new TextDialog.Field(question.label(), limit(), text, "Terminé", question.block()), extras,
                typed -> answer(typed, then));
    }

    /** Le texte en couleur, ou rien s'il n'y en a pas à montrer. */
    private List<Component> render(String text) {
        // Le client ne borne pas ce qu'envoie un client modifié : inutile de mettre en forme un texte qui sera refusé.
        if (question.render() == null || text.length() > limit()) return List.of();
        Component shown = question.render().apply(text);
        return ItemText.isBlank(shown) ? List.of() : List.of(shown);
    }

    private static List<Component> join(List<Component> problems, List<Component> render, List<Component> help) {
        return Stream.of(problems, render, help).flatMap(List::stream).toList();
    }

    private int limit() {
        return Math.max(question.maxLength(), start().length());
    }

    /** {@code next} : suite si la réponse est acceptée. */
    private void answer(String typed, Runnable next) {
        if (typed == null) {
            if (here.getAsBoolean()) then.run();
            else gone.run();
            return;
        }
        boolean[] accepted = {false};
        List<Component> messages = plugin.msg().hold(player, () -> accepted[0] = check(typed) && apply.test(typed));
        if (!here.getAsBoolean()) {
            plugin.msg().deliver(player, messages);
        } else if (accepted[0]) {
            plugin.msg().deliver(player, messages);
            next.run();
        } else {
            show(typed, messages, false);
        }
    }

    /** Le client respecte déjà la longueur, mais un client modifié peut envoyer plus. */
    private boolean check(String typed) {
        if (typed.isBlank()) {
            plugin.msg().send(player, "<red>Le texte est vide.");
            return false;
        }
        if (typed.length() > limit()) {
            plugin.msg().send(player, "<red>Texte trop long (" + limit() + " caractères au plus).");
            return false;
        }
        return true;
    }
}
