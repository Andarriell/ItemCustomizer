package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.action.ActionStore;
import fr.andariell.itemcustomizer.action.ItemBehavior;
import fr.andariell.itemcustomizer.action.ItemBehavior.Protection;
import fr.andariell.itemcustomizer.edit.EditTarget;
import fr.andariell.itemcustomizer.library.Souvenirs;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Protections d'un item de récompense : ce qu'il refuse (servir d'ingrédient, passer à l'enclume...) et ce qu'il
 * garantit (gardé à la mort, lié au joueur). Enregistrées dans le comportement signé (ActionEditor), appliquées par
 * ProtectionListener.
 */
final class ProtectionsMenu extends EditorMenu {

    private static final int REWARD_PRESET = 29, CLEAR = 33, SOUVENIR = 40, STATUS = 49;
    /** Réglage conseillé pour une récompense ; « enchantement » et « lié » restent un choix (voir leur description). */
    private static final Set<Protection> REWARD = EnumSet.of(Protection.INGREDIENT, Protection.ENCLUME,
            Protection.MEULE, Protection.FORGE, Protection.POSER, Protection.GARDER);

    private record Look(int slot, Material icon, String... description) {
    }

    ProtectionsMenu(ItemCustomizerPlugin plugin, EditTarget target) {
        super(plugin, target, "<dark_aqua><bold>Protections");
    }

    private static Look look(Protection p) {
        return switch (p) {
            case INGREDIENT -> new Look(19, Material.CRAFTING_TABLE, "Craft, four, alambic, commerce avec",
                    "les villageois, balise, composteur... :", "l'item ne peut pas y être consommé.");
            case ENCLUME -> new Look(20, Material.ANVIL, "Ni renommé, ni combiné, ni réparé.");
            case MEULE -> new Look(21, Material.GRINDSTONE, "Ses enchantements ne peuvent pas", "être retirés.");
            case FORGE -> new Look(22, Material.SMITHING_TABLE, "Pas d'amélioration en netherite,", "ni d'ornement d'armure.");
            case ENCHANTEMENT -> new Look(23, Material.ENCHANTING_TABLE, "Pas de nouveaux enchantements.",
                    "Hors du réglage récompense : on peut", "vouloir laisser améliorer une arme.");
            case POSER -> new Look(24, Material.LANTERN, "Posé, un bloc perd sa description et",
                    "ses données : à cocher pour les têtes,", "bougies, lanternes, gâteaux...");
            case GARDER -> new Look(25, Material.TOTEM_OF_UNDYING, "Reste dans l'inventaire à la mort",
                    "au lieu de tomber au sol.");
            case LIE -> new Look(31, Material.LEAD, "Ne peut ni être jeté, ni rangé dans",
                    "un coffre, ni donné : il reste à celui",
                    "qui l'a reçu. Inclut « gardé à la mort »", "et « ne se pose pas ».",
                    "Hors du réglage récompense : l'item", "ne pourra plus être offert ni échangé.");
        };
    }

    @Override
    protected void draw(ItemStack item) {
        ActionStore store = plugin.actions().store();
        ActionStore.Read read = store.read(item);
        ItemStack problem = Icons.behaviorProblem(store.available(), read.status());
        ItemBehavior b = read.status() == ActionStore.Status.VALID ? read.behavior() : ItemBehavior.empty();

        for (Protection p : Protection.values()) {
            Look look = look(p);
            boolean own = b.protections().contains(p);
            boolean implied = !own && b.protects(p);
            List<String> lore = new ArrayList<>();
            for (String line : look.description()) lore.add("<gray>" + line);
            lore.add("");
            lore.add("<gray>Actuel : " + (own ? "<green>oui" : implied ? "<green>oui <dark_gray>(lié au joueur)" : "<red>non"));
            lore.add("<yellow>Clic : activer / désactiver");
            button(look.slot(), Icons.glow(Icons.of(look.icon(), "<white><bold>" + p.label, lore), own || implied),
                    c -> toggle(p));
        }

        button(REWARD_PRESET, Icons.of(Material.NETHER_STAR, "<gold><bold>Réglage récompense",
                "<gray>Coche : pas un ingrédient, pas",
                "<gray>d'enclume, de meule ni de forge, ne se",
                "<gray>pose pas, gardé à la mort.",
                "<gray>« Enchantement » et « lié » ne",
                "<gray>changent pas.",
                "",
                "<yellow>Clic : appliquer"), c -> change(cur -> {
            Set<Protection> next = EnumSet.copyOf(REWARD);
            next.addAll(cur.protections());
            return next;
        }));
        if (!b.protections().isEmpty()) {
            button(CLEAR, Icons.of(Material.LAVA_BUCKET, "<red><bold>Tout retirer", "", "<yellow>Maj + clic : confirmer"),
                    c -> {
                        if (c.isShiftClick()) change(cur -> Set.of());
                    });
        }
        if (Souvenirs.applies(item)) {
            boolean on = Souvenirs.enabled(item);
            button(SOUVENIR, Icons.glow(Icons.of(Material.GLASS_BOTTLE, "<white><bold>Bouteille souvenir",
                    "<gray>Une fois bue, la boisson laisse une",
                    "<gray>bouteille vide à son nom : elle garde",
                    "<gray>les lignes écrites ici, dit qui l'a bue",
                    "<gray>et quand, reprend le certificat et ces",
                    "<gray>protections. Elle ne se remplit pas.",
                    "<dark_gray>Seulement si la boisson est seule",
                    "<dark_gray>dans sa case.",
                    "",
                    "<gray>Actuel : " + (on ? "<green>oui" : "<red>non"),
                    "<yellow>Clic : activer / désactiver"), on), c -> edit(it -> {
                        it.editMeta(meta -> Souvenirs.set(meta, !on));
                        return true;
                    }));
        }
        button(STATUS, problem != null ? problem : Icons.of(Material.BOOK, "<gold><bold>Protections",
                "<gray>Signées par le serveur, comme les",
                "<gray>actions : impossible à fabriquer en",
                "<gray>créatif. Le joueur voit pourquoi un",
                "<gray>atelier refuse l'item (barre d'action)."), null);
    }

    private void toggle(Protection p) {
        change(cur -> {
            Set<Protection> next = cur.protections().isEmpty() ? EnumSet.noneOf(Protection.class)
                    : EnumSet.copyOf(cur.protections());
            if (!next.remove(p)) next.add(p);
            return next;
        });
    }

    private void change(java.util.function.Function<ItemBehavior, Set<Protection>> next) {
        plugin.actions().change(target, b -> b.withProtections(next.apply(b)));
        refresh();
    }
}
