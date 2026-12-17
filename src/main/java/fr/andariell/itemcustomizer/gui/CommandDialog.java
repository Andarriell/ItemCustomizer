package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.action.ItemBehavior;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;

/**
 * Fenêtre où s'écrit une commande, sur le modèle de celle du bloc de commande : un champ, « Terminé » et « Annuler ».
 * Celle du bloc elle-même ne peut pas servir : le client ne l'ouvre que pour un opérateur en créatif.
 */
final class CommandDialog {

    /** Mêmes largeurs que la fenêtre du bloc de commande. */
    private static final int WIDTH = 300, BUTTON_WIDTH = 150;
    private static final String FIELD = "commande";
    /** Au-delà, une fenêtre restée ouverte ne répond plus : le serveur ne garde pas ses boutons indéfiniment. */
    private static final Duration LIFETIME = Duration.ofHours(1);

    private CommandDialog() {
    }

    /**
     * Ferme le menu et ouvre la fenêtre. {@code text} : commande déjà écrite, à corriger. {@code then} reçoit, sur le
     * thread principal, le texte de « Terminé », ou null pour « Annuler » et Échap.
     */
    static void open(Plugin plugin, Player player, Component title, List<Component> explanations, String text,
                     Consumer<String> then) {
        int max = ItemBehavior.MAX_VALUE_LENGTH;
        player.closeInventory();
        DarkBackdrop backdrop = DarkBackdrop.show(plugin, player);
        Consumer<String> answer = typed -> {
            backdrop.hide();
            then.accept(typed);
        };
        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(title)
                        .pause(false)
                        .body(explanations.stream().map(line -> DialogBody.plainMessage(line, WIDTH)).toList())
                        .inputs(List.of(DialogInput.text(FIELD, Component.text("Commande de la console"))
                                .width(WIDTH).maxLength(max).initial(text.substring(0, Math.min(text.length(), max))).build()))
                        .build())
                .type(DialogType.confirmation(
                        button(plugin, player, "Terminé", true, answer),
                        button(plugin, player, "Annuler", false, answer))));
        player.showDialog(dialog);
    }

    private static ActionButton button(Plugin plugin, Player player, String label, boolean answers, Consumer<String> then) {
        return ActionButton.builder(Component.text(label)).width(BUTTON_WIDTH).action(DialogAction.customClick(
                (response, who) -> {
                    // Ce que renvoie le client n'est sûr de rien : champ absent, texte trop long... (vérifié ensuite).
                    String typed = answers ? response.getText(FIELD) : null;
                    if (!plugin.isEnabled()) return; // arrêt en cours : plus de tâche possible
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (player.isConnected()) then.accept(answers && typed == null ? "" : typed);
                    });
                },
                ClickCallback.Options.builder().uses(1).lifetime(LIFETIME).build())).build();
    }
}
