package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.search.ItemSearch;
import fr.andariell.itemcustomizer.text.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** Fenêtre « Rechercher un objet » (voir {@link ItemSearch}), rouverte avec la raison tant que rien n'est trouvé. */
final class SearchDialog {

    private SearchDialog() {
    }

    /** Ferme le menu et ouvre la fenêtre. {@code then} reçoit des résultats, au moins un, ou null pour « Annuler ». */
    static void open(ItemCustomizerPlugin plugin, Player player, Consumer<ItemCatalog.Found> then) {
        open(plugin, player, "", null, then);
    }

    /** Cherche {@code text} ; la fenêtre ne s'ouvre que s'il ne donne rien. */
    static void search(ItemCustomizerPlugin plugin, Player player, String text, Consumer<ItemCatalog.Found> then) {
        ItemCatalog.Found found = plugin.catalog().search(text, player.getWorld());
        if (found.items().isEmpty()) open(plugin, player, found.result().text(), problem(found.result()), then);
        else then.accept(found);
    }

    /** {@code text} et {@code problem} : recherche qui n'a rien donné, à corriger, et pourquoi (null : aucune). */
    private static void open(ItemCustomizerPlugin plugin, Player player, String text, Component problem,
                             Consumer<ItemCatalog.Found> then) {
        List<Component> lines = new ArrayList<>();
        if (problem != null) lines.add(problem);
        lines.add(Msg.parse("<yellow>Un nom français ou anglais, un ID comme <white>minecraft:mace</white>, ou un groupe comme "
                + "<white>#swords</white>."));
        TextDialog.open(plugin, player, Component.text("Rechercher un objet"), lines,
                new TextDialog.Field("Nom, ID ou groupe", ItemSearch.MAX_LENGTH, text, "Chercher"), typed -> {
                    if (typed == null) then.accept(null);
                    else search(plugin, player, typed, then);
                });
    }

    private static Component problem(ItemSearch.Result result) {
        return switch (result.kind()) {
            case EMPTY -> Msg.parse("<red>Écris un mot ou un ID.");
            case GROUP -> Msg.parse("<red>Le groupe <white><q></white> est vide.", Msg.ph("q", result.text()));
            case UNKNOWN_GROUP -> Msg.parse("<red>Aucun groupe <white><q></white>." + (result.notes().isEmpty() ? ""
                    : " Proches : <white><close></white>."), Msg.ph("q", result.text()),
                    Msg.ph("close", result.notes().stream().map(name -> "#" + name).collect(Collectors.joining(", "))));
            case EXACT, WORDS -> Msg.parse("<red>Aucun objet pour « <white><q></white> ». Essaie un mot plus court, ou un ID.",
                    Msg.ph("q", result.text()));
        };
    }
}
