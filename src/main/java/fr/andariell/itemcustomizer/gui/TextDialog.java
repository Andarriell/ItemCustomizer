package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.text.TextWidth;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Fenêtre où s'écrit un texte (une commande, une recherche, un nom...), sur le modèle de celle du bloc de commande : un
 * champ, un bouton pour valider et « Annuler ». Celle du bloc elle-même ne peut pas servir : le client ne l'ouvre que pour
 * un opérateur en créatif.
 */
final class TextDialog {

    /** Mêmes largeurs que la fenêtre du bloc de commande. */
    static final int WIDTH = 300;
    private static final int BUTTON_WIDTH = 150, COLUMNS = 2;
    /** Sous un texte de plusieurs lignes, trois boutons tiennent sur une rangée : il faut garder de la hauteur. */
    private static final int BLOCK_BUTTON_WIDTH = 130, BLOCK_COLUMNS = 3;
    /** Plus large pour un texte de plusieurs lignes : la même place que l'infobulle d'un item à longue description. */
    static final int WIDE = 400;
    /**
     * Hauteur entre le titre et « Annuler », en pixels d'interface, pour un écran de 1920 x 1080 au réglage automatique. Ce
     * qui dépasse ne se voit qu'en faisant défiler, et les boutons sont tout en bas.
     */
    private static final int HEIGHT = 204;
    /** Hauteur d'une ligne, marges d'un texte ou d'un champ, écart entre deux éléments, nom du champ, bouton (mesurés dans le jeu). */
    private static final int LINE = 9, MARGINS = 8, GAP = 10, LABEL = 13, BUTTON = 20;
    /** Hauteur du champ, en lignes : ce qu'on lui donne d'habitude, et le moins qu'on lui laisse. Au-delà, il défile. */
    private static final int LINES = 6, LINES_MIN = 4;
    private static final String FIELD = "texte";
    /** Au-delà, une fenêtre restée ouverte ne répond plus : le serveur ne garde pas ses boutons indéfiniment. */
    private static final Duration LIFETIME = Duration.ofHours(1);

    /**
     * Le champ : son nom, sa longueur, le texte déjà écrit (à corriger), le bouton qui valide, et s'il a plusieurs lignes.
     */
    record Field(String label, int maxLength, String text, String confirm, boolean block) {

        Field(String label, int maxLength, String text, String confirm) {
            this(label, maxLength, text, confirm, false);
        }

        private int width() {
            return block ? WIDE : WIDTH;
        }

        private int buttonWidth() {
            return block ? BLOCK_BUTTON_WIDTH : BUTTON_WIDTH;
        }

        private DialogInput input(List<Component> explanations) {
            TextDialogInput.Builder input = DialogInput.text(FIELD, Component.text(label)).width(width()).maxLength(maxLength)
                    .initial(text.substring(0, Math.min(text.length(), maxLength)));
            if (block) {
                int wanted = Math.max(LINES, (int) text.lines().count() + 2);
                int shown = Math.max(LINES_MIN, Math.min(wanted, linesLeft(explanations)));
                // Pas de nombre de lignes donné au client : il compte aussi ses retours automatiques, et ouvre un champ vide si
                // le texte de départ en a déjà trop.
                input.multiline(TextDialogInput.MultilineOptions.create(null, LINE * shown + MARGINS));
            }
            return input.build();
        }
    }

    /** Bouton de plus, entre celui qui valide et « Annuler » : il reçoit aussi le texte écrit, et ferme la fenêtre. */
    record Extra(String label, Consumer<String> then) {
    }

    private TextDialog() {
    }

    /** Lignes qui restent à un champ de plusieurs lignes sous ces textes, sans pousser les boutons hors de l'écran. */
    private static int linesLeft(List<Component> explanations) {
        int used = LABEL + MARGINS + GAP + BUTTON;
        for (Component text : explanations) used += LINE * TextWidth.rows(text, WIDE - MARGINS) + MARGINS + GAP;
        return (HEIGHT - used) / LINE;
    }

    /** Ces textes laissent-ils assez de place à un champ de plusieurs lignes ? */
    static boolean fits(List<Component> explanations) {
        return linesLeft(explanations) >= LINES_MIN;
    }

    /**
     * Ferme le menu et ouvre la fenêtre. {@code then} reçoit, sur le thread principal, le texte validé, ou null pour
     * « Annuler » et Échap.
     */
    static void open(Plugin plugin, Player player, Component title, List<Component> explanations, Field field,
                     Consumer<String> then) {
        open(plugin, player, title, explanations, field, List.of(), then);
    }

    static void open(Plugin plugin, Player player, Component title, List<Component> explanations, Field field,
                     List<Extra> extras, Consumer<String> then) {
        player.closeInventory();
        DarkBackdrop backdrop = DarkBackdrop.show(plugin, player);
        ActionButton confirm = button(plugin, player, field.confirm(), field, hiding(backdrop, then));
        ActionButton cancel = button(plugin, player, "Annuler", null, hiding(backdrop, then));
        List<ActionButton> actions = new ArrayList<>(List.of(confirm));
        for (Extra extra : extras) actions.add(button(plugin, player, extra.label(), field, hiding(backdrop, extra.then())));
        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(title)
                        .pause(false)
                        .body(explanations.stream().map(line -> DialogBody.plainMessage(line, field.width())).toList())
                        .inputs(List.of(field.input(explanations)))
                        .build())
                .type(extras.isEmpty() ? DialogType.confirmation(confirm, cancel)
                        : DialogType.multiAction(actions, cancel, field.block() ? BLOCK_COLUMNS : COLUMNS)));
        player.showDialog(dialog);
    }

    private static Consumer<String> hiding(DarkBackdrop backdrop, Consumer<String> then) {
        return typed -> {
            backdrop.hide();
            then.accept(typed);
        };
    }

    /**
     * Ce que le champ du client laisse écrire : ni caractère de contrôle, ni code « § », ni retour à la ligne s'il n'en a
     * qu'une. Un client modifié peut envoyer autre chose.
     */
    static String clean(String typed, boolean several) {
        return typed.replaceAll(several ? "§.?|[\\p{Cc}&&[^\n]]" : "§.?|\\p{Cc}", "");
    }

    /** {@code answers} : le champ dont le texte est rendu, ou null pour un bouton qui n'en rend pas. */
    private static ActionButton button(Plugin plugin, Player player, String label, Field answers, Consumer<String> then) {
        return ActionButton.builder(Component.text(label)).width(answers == null ? BUTTON_WIDTH : answers.buttonWidth()).action(DialogAction.customClick(
                (response, who) -> {
                    // Ce que renvoie le client n'est sûr de rien : champ absent, texte trop long... (vérifié ensuite).
                    String typed = answers == null ? null : response.getText(FIELD);
                    if (!plugin.isEnabled()) return; // arrêt en cours : plus de tâche possible
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (player.isConnected()) then.accept(answers == null ? null : typed == null ? "" : clean(typed, answers.block()));
                    });
                },
                ClickCallback.Options.builder().uses(1).lifetime(LIFETIME).build())).build();
    }
}
