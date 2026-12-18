package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.edit.EditTarget;
import fr.andariell.itemcustomizer.edit.Rarities;
import fr.andariell.itemcustomizer.edit.TextEditor;
import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Charte de rareté : ajoute à l'item les lignes d'un palier de raretes.yml (en-tête, pied) et sa brillance. Le nom
 * n'est jamais touché ici : le menu « Style du nom » propose les couleurs du palier à qui les veut.
 */
final class RarityMenu extends EditorMenu {

    private static final int[] SLOTS = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};
    private static final int NONE = 39, NAME_STYLE = 41, INFO = 49;

    private final Runnable back;

    /** {@code back} : rouvre le menu d'où l'on vient. */
    RarityMenu(ItemCustomizerPlugin plugin, EditTarget target, Runnable back) {
        super(plugin, target, "<dark_aqua><bold>Rareté");
        this.back = back;
    }

    @Override
    protected Runnable onBack() {
        return back;
    }

    /**
     * Case « Rareté », la même dans tous les menus : le palier de l'item et ceux de la charte. C'est la seule rareté
     * de l'interface ; celle de Minecraft (quatre couleurs de nom) n'y est jamais proposée.
     */
    static ItemStack icon(ItemCustomizerPlugin plugin, ItemStack item) {
        List<Rarities.Tier> tiers = plugin.rarities();
        String id = TextEditor.rarity(item);
        Rarities.Tier current = Rarities.find(tiers, id);
        Component name = current != null ? ItemText.parse(current.name())
                : Msg.item(id == null ? "<dark_gray>aucune" : "<dark_gray>" + Msg.escape(id) + " (n'est plus dans raretes.yml)");
        List<Component> lore = new ArrayList<>(List.of(Msg.item("<gray>Actuelle : ").append(name), Component.empty()));
        for (int i = 0; i < tiers.size(); i += 3) {
            Component line = Msg.item(i == 0 ? "<gray>Paliers : " : "<gray>");
            for (int j = i; j < Math.min(i + 3, tiers.size()); j++) {
                line = line.append(ItemText.parse(tiers.get(j).name()));
                if (j < tiers.size() - 1) line = line.append(Msg.item("<gray>, "));
            }
            lore.add(line);
        }
        lore.addAll(List.of(
                Msg.item("<gray>Ajoute une ligne à la description."),
                Msg.item("<gray>Le nom de l'item ne change pas."),
                Component.empty(),
                Msg.item("<yellow>Clic : ouvrir")));
        return Icons.of(Material.NETHER_STAR, Msg.item("<gold><bold>Rareté"), lore);
    }

    /** Clic sur cette case. */
    static void open(ItemCustomizerPlugin plugin, EditTarget target, Runnable back) {
        new RarityMenu(plugin, target, back).open();
    }

    @Override
    protected void draw(ItemStack item) {
        List<Rarities.Tier> tiers = plugin.rarities();
        String current = TextEditor.rarity(item);
        boolean shown = !TextEditor.rarityLines(item.getItemMeta()).isEmpty();

        for (int i = 0; i < tiers.size() && i < SLOTS.length; i++) {
            Rarities.Tier t = tiers.get(i);
            boolean active = t.id().equals(current);
            List<Component> lore = new ArrayList<>();
            lore.add(Msg.item("<dark_gray>Dans la description :"));
            if (!t.header().isEmpty()) lore.add(ItemText.parse(t.header()));
            lore.add(Msg.item("<dark_gray><italic>… description …"));
            if (!t.footer().isEmpty()) {
                lore.add(Component.empty());
                lore.add(ItemText.parse(t.footer()));
            }
            lore.add(Component.empty());
            if (t.glint() != null) lore.add(Msg.item("<gray>Brillance : " + Icons.onOff(t.glint())));
            if (active && !shown && !(t.header().isEmpty() && t.footer().isEmpty())) {
                lore.add(Msg.item("<gold>Palier actuel, mais sa ligne a été"));
                lore.add(Msg.item("<gold>retirée ou modifiée."));
                lore.add(Msg.item("<yellow>Clic : la remettre"));
            } else {
                lore.add(Msg.item(active ? "<green>Palier actuel <gray>(clic : réappliquer)" : "<yellow>Clic : appliquer"));
            }
            ItemStack icon = Icons.of(active ? Material.NETHER_STAR : Material.AMETHYST_SHARD, ItemText.parse(t.name()), lore);
            button(SLOTS[i], Icons.glow(TextEditor.showTier(icon, t), active), c -> set(t));
        }

        if (current != null) {
            button(NONE, Icons.of(Material.BUCKET, "<white><bold>Aucune",
                    "<gray>Retire l'en-tête, le pied et la",
                    "<gray>brillance du palier.",
                    "",
                    "<yellow>Clic : retirer"), c -> set(null));
        }

        boolean named = ItemText.name(item.getItemMeta()) != null;
        button(NAME_STYLE, named
                ? Icons.of(Material.BRUSH, "<white><bold>Style du nom",
                "<gray>Couleur, dégradé, gras... du nom.",
                "<gray>Une fois le palier choisi, « Assortir à",
                "<gray>la rareté » lui donne les mêmes couleurs.",
                "",
                "<yellow>Clic : ouvrir")
                : Icons.of(Material.GRAY_DYE, "<dark_gray><bold>Style du nom", "<gray>L'item garde son nom d'origine."),
                named ? c -> TextStyleMenu.item(plugin, target, -1, this::open).open() : null);

        button(INFO, Icons.of(Material.BOOK, "<gold><bold>Charte de rareté",
                tiers.isEmpty() ? "<red>Aucun palier : voir raretes.yml." : "<gray>" + tiers.size() + " palier(s), définis dans",
                tiers.isEmpty() ? "" : "<gray>plugins/ItemCustomizer/raretes.yml",
                "<gray>(puis " + plugin.msg().command() + " reload).",
                "",
                "<gray>Le palier s'ajoute à la description :",
                "<gray>le nom et ses couleurs ne changent pas."), null);
    }

    /** {@code tier} null : retire le palier. */
    private void set(Rarities.Tier tier) {
        plugin.texts().setRarity(target, tier, plugin.rarities());
        refresh();
    }
}
