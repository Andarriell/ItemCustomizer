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
 * Charte de rareté : ajoute à l'item les lignes d'un palier de raretes.yml (en-tête, pied) et sa brillance, et celles d'un
 * ajout (Maudit, Unique...) sous celles du palier. Le nom n'est jamais touché ici : le menu « Style du nom » propose les
 * couleurs du palier à qui les veut.
 */
final class RarityMenu extends EditorMenu {

    private static final int[] TIERS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25};
    /** Début de la rangée des ajouts, centrés sur {@link Rarities#MAX_EXTRAS} cases. */
    private static final int EXTRAS = 37;
    private static final int NONE = 47, INFO = 49, NAME_STYLE = 51;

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
     * Case « Rareté », la même dans tous les menus : la rareté de l'item et celles de la charte. C'est la seule rareté
     * de l'interface ; celle de Minecraft (quatre couleurs de nom) n'y est jamais proposée.
     */
    static ItemStack icon(ItemCustomizerPlugin plugin, ItemStack item) {
        List<Rarities.Tier> charter = plugin.rarities();
        List<Component> lore = new ArrayList<>(List.of(Msg.item("<gray>Actuelle : ").append(current(item, charter)), Component.empty()));
        list(lore, "<gray>Paliers : ", only(charter, false));
        list(lore, "<gray>En plus : ", only(charter, true));
        lore.addAll(List.of(
                Msg.item("<gray>S'ajoute à la description."),
                Msg.item("<gray>Le nom de l'item ne change pas."),
                Component.empty(),
                Msg.item("<yellow>Clic : ouvrir")));
        return Icons.of(Material.NETHER_STAR, Msg.item("<gold><bold>Rareté"), lore);
    }

    /** « Primordial + Maudit », ou ce que l'item a gardé d'une charte changée depuis. */
    private static Component current(ItemStack item, List<Rarities.Tier> charter) {
        List<Rarities.Tier> parts = TextEditor.rarity(item, charter).parts();
        if (parts.isEmpty()) {
            String id = TextEditor.rarity(item);
            return Msg.item(id == null ? "<dark_gray>aucune" : "<dark_gray>" + Msg.escape(id) + " (n'est plus dans raretes.yml)");
        }
        Component out = ItemText.parse(parts.getFirst().name());
        return parts.size() == 1 ? out : Component.textOfChildren(out, Msg.item("<gray> + "), ItemText.parse(parts.getLast().name()));
    }

    /** Les noms de ces paliers, trois par ligne. */
    private static void list(List<Component> lore, String title, List<Rarities.Tier> tiers) {
        for (int i = 0; i < tiers.size(); i += 3) {
            Component line = Msg.item(i == 0 ? title : "<gray>");
            for (int j = i; j < Math.min(i + 3, tiers.size()); j++) {
                line = line.append(ItemText.parse(tiers.get(j).name()));
                if (j < tiers.size() - 1) line = line.append(Msg.item("<gray>, "));
            }
            lore.add(line);
        }
    }

    private static List<Rarities.Tier> only(List<Rarities.Tier> charter, boolean extra) {
        return charter.stream().filter(t -> t.extra() == extra).toList();
    }

    /** Clic sur cette case. */
    static void open(ItemCustomizerPlugin plugin, EditTarget target, Runnable back) {
        new RarityMenu(plugin, target, back).open();
    }

    @Override
    protected void draw(ItemStack item) {
        List<Rarities.Tier> charter = plugin.rarities(), tiers = only(charter, false), extras = only(charter, true);
        Rarities.Choice current = TextEditor.rarity(item, charter);

        for (int i = 0; i < tiers.size() && i < TIERS.length; i++) tier(TIERS[i], tiers.get(i), item, current);
        int first = EXTRAS + (Rarities.MAX_EXTRAS - extras.size()) / 2;
        for (int i = 0; i < extras.size(); i++) tier(first + i, extras.get(i), item, current);

        if (TextEditor.rarity(item) != null) {
            button(NONE, Icons.of(Material.BUCKET, "<white><bold>Aucune",
                    "<gray>Retire les lignes et la brillance",
                    "<gray>données par la rareté.",
                    "",
                    "<yellow>Clic : retirer"), c -> set(Rarities.Choice.NONE));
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
                named ? c -> TextStyleMenu.name(plugin, target, this::open).open() : null);

        List<String> help = new ArrayList<>();
        if (charter.isEmpty()) help.add("<red>Aucun palier : voir raretes.yml.");
        if (!tiers.isEmpty()) help.add("<gray>En haut, " + tiers.size() + " palier(s) : un seul par objet.");
        if (!extras.isEmpty()) {
            help.add("<gray>En bas, ce qui s'ajoute à n'importe");
            help.add("<gray>quel palier, ou se met seul.");
        }
        help.addAll(List.of("",
                "<gray>Définis dans",
                "<gray>plugins/ItemCustomizer/raretes.yml",
                "<gray>(puis " + plugin.msg().command() + " reload).",
                "",
                "<gray>Tout s'écrit dans la description : le",
                "<gray>nom et ses couleurs ne changent pas."));
        button(INFO, Icons.of(Material.BOOK, "<gold><bold>Charte de rareté", help.toArray(String[]::new)), null);
    }

    /** Case d'un palier ou d'un ajout. */
    private void tier(int slot, Rarities.Tier t, ItemStack item, Rarities.Choice current) {
        boolean active = current.has(t), lost = active && TextEditor.lostLine(item, t);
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
        if (lost) {
            lore.add(Msg.item("<gold>" + (t.extra() ? "Ajouté" : "Palier actuel") + ", mais sa ligne a été"));
            lore.add(Msg.item("<gold>retirée ou modifiée."));
            lore.add(Msg.item("<yellow>Clic : la remettre"));
        } else if (t.extra()) {
            boolean alone = current.tier() == null;
            lore.add(Msg.item(active ? "<green>" + (alone ? "Ajouté" : "En plus du palier") + " <gray>(clic : retirer)"
                    : alone ? "<yellow>Clic : l'ajouter" : "<yellow>Clic : l'ajouter au palier"));
        } else {
            lore.add(Msg.item(active ? "<green>Palier actuel <gray>(clic : réappliquer)" : "<yellow>Clic : appliquer"));
        }
        Material material = active ? Material.NETHER_STAR : t.extra() ? Material.ECHO_SHARD : Material.AMETHYST_SHARD;
        ItemStack icon = Icons.of(material, ItemText.parse(t.name()), lore);
        button(slot, Icons.glow(TextEditor.showTier(icon, t), active), c -> choose(t));
    }

    /**
     * Pose ce palier ou cet ajout à la place de l'autre ; un ajout déjà posé est retiré, sauf s'il manque sa ligne. Décidé sur
     * l'item tel qu'il est au moment du clic : il a pu changer depuis que le menu est affiché.
     */
    private void choose(Rarities.Tier t) {
        ItemStack item = target.current();
        Rarities.Choice current = item == null ? Rarities.Choice.NONE : TextEditor.rarity(item, plugin.rarities());
        boolean remove = t.extra() && current.has(t) && !TextEditor.lostLine(item, t);
        set(remove ? current.withoutExtra() : current.with(t));
    }

    private void set(Rarities.Choice rarity) {
        plugin.texts().setRarity(target, rarity, plugin.rarities());
        refresh();
    }
}
