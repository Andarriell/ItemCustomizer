package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.edit.DraftItem;
import fr.andariell.itemcustomizer.edit.EditTarget;
import fr.andariell.itemcustomizer.edit.HeldItem;
import fr.andariell.itemcustomizer.integration.ItemOrigins;
import fr.andariell.itemcustomizer.library.Gifts;
import fr.andariell.itemcustomizer.library.ItemLibrary;
import fr.andariell.itemcustomizer.text.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Menu principal (/ic) : une entrée par catégorie. Il édite l'item en main ou le brouillon créé avec « Créer un
 * objet ».
 */
public final class HubMenu extends EditorMenu {

    HubMenu(ItemCustomizerPlugin plugin, EditTarget target) {
        super(plugin, target, title(target));
    }

    private static String title(EditTarget target) {
        String linked = libraryId(target);
        if (linked != null) return "<dark_aqua><bold>Modifier « " + Msg.escape(linked) + " »";
        return target.isDraft() ? "<dark_aqua><bold>Nouvel objet <dark_gray>(brouillon)" : "<dark_aqua><bold>Éditeur d'item";
    }

    /** Identifiant de bibliothèque d'un brouillon ouvert depuis la bibliothèque, sinon null. */
    private static String libraryId(EditTarget target) {
        return target instanceof DraftItem d ? d.libraryId() : null;
    }

    /** Ouvre l'éditeur sur l'item que le joueur tient en main. */
    public static void open(ItemCustomizerPlugin plugin, Player player) {
        if (!plugin.editor().allowed(player)) return;
        HeldItem target = HeldItem.of(player);
        if (target == null) {
            plugin.msg().send(player, "<red>Prends en main l'item à modifier, <gray>ou crée-en un : <white>"
                    + plugin.msg().command() + " creer");
            return;
        }
        new HubMenu(plugin, target).open();
    }

    /** Rouvre l'éditeur sur le brouillon du joueur, s'il en a toujours un. */
    private static void openDraft(ItemCustomizerPlugin plugin, Player player) {
        DraftItem draft = plugin.drafts().get(player);
        if (draft != null) new HubMenu(plugin, draft).open();
    }

    @Override
    protected EditorMenu parent() {
        return null;
    }

    @Override
    protected void draw(ItemStack item) {
        button(19, Icons.of(Material.NAME_TAG, "<gold><bold>Nom et description",
                "<gray>Nom et lignes de description",
                "<gray>en couleur.",
                "",
                "<yellow>Clic gauche <gray>: ouvrir le menu",
                "<yellow>Clic droit <gray>: écrire la description"), c -> {
            TextMenu texts = new TextMenu(plugin, target);
            if (c.isRightClick()) texts.writeLore(false, this::open);
            else texts.open();
        });
        category(20, Material.PAINTING, "Apparence", () -> new AppearanceMenu(plugin, target),
                "Brillance, rareté, modèle, couleur,", "taille de pile, infobulle.");
        category(21, Material.ENCHANTING_TABLE, "Enchantements et durabilité",
                () -> new EnchantMenu(plugin, target),
                "Enchantements jusqu'au niveau 255,", "incassable, durabilité, réparation.");
        category(22, Material.IRON_SWORD, "Attributs", () -> new AttributeMenu(plugin, target),
                "Dégâts, vitesse, armure, santé max...", "selon l'endroit où l'item est porté.");
        category(23, Material.TOTEM_OF_UNDYING, "Composants spéciaux",
                () -> new ComponentsMenu(plugin, target),
                "Se mange (avec effets), se porte,", "totem, planeur, résiste au feu...");
        category(24, Material.BLAZE_ROD, "Actions", () -> new ActionsMenu(plugin, target),
                "Au clic, en frappant, en éliminant,", "en mangeant : message, son, effet,",
                "particules, commandes.");
        category(25, Material.BREWING_STAND, "Effets passifs", () -> new PassivesMenu(plugin, target),
                "Un effet tant que l'item est porté", "ou tenu (vitesse, vision nocturne...).");

        button(29, RarityMenu.icon(plugin, item), c -> RarityMenu.open(plugin, target, this::open));
        category(31, Material.SHIELD, "Protections", () -> new ProtectionsMenu(plugin, target),
                "Récompense : pas un ingrédient, pas", "d'enclume, gardée à la mort, liée...");
        special(33, item);
        origin(13, item);

        // Création et bibliothèque : pas des menus d'édition, d'où des boutons à part.
        button(37, Icons.of(Material.CRAFTING_TABLE, "<gold><bold>Créer un objet",
                "<gray>Choisir un item de base dans un menu",
                "<gray>façon créatif, sans l'avoir en main.",
                "",
                "<yellow>Clic : ouvrir le sélecteur"), c -> CreativeMenu.open(plugin, player, this::open));
        String linked = libraryId(target);
        if (linked != null) {
            takeLinkedButton(43, (DraftItem) target, item);
        } else if (target.isDraft()) {
            List<String> lore = new ArrayList<>(List.of(
                    "<gray>Ce brouillon n'existe que dans le menu :",
                    "<gray>il est perdu à la déconnexion.",
                    "",
                    "<yellow>Clic <gray>: en prendre 1",
                    "<yellow>Maj + clic <gray>: en prendre une pile"));
            boolean variables = Gifts.uses(item, Gifts.PLAYER, Gifts.DATE);
            if (variables) {
                lore.add("<dark_gray>{joueur} et {date} sont remplacés par");
                lore.add("<dark_gray>ton pseudo et la date du jour.");
                lore.add("<yellow>Clic droit <gray>: garder les variables");
                lore.add("<dark_gray>(pour l'enregistrer ensuite avec " + plugin.msg().command() + " sauver)");
            }
            button(43, Icons.of(Material.CHEST, "<green><bold>Prendre l'objet", lore),
                    c -> take(c.isShiftClick(), variables && c.isRightClick()));
        }
        ItemStack saveIcon = linked != null
                ? Icons.of(Material.WRITABLE_BOOK, "<gold><bold>Mettre à jour « " + Msg.escape(linked) + " »",
                "<gray>Remplace l'item de la bibliothèque par",
                "<gray>cette version : les prochains dons",
                "<gray>l'utiliseront. Compteur et limite",
                "<gray>d'édition sont gardés.",
                "<dark_gray>Les exemplaires déjà donnés ne",
                "<dark_gray>changent pas.",
                "",
                "<yellow>Clic gauche <gray>: mettre à jour",
                "<yellow>Clic droit <gray>: enregistrer une copie sous",
                "<white>" + Msg.escape(plugin.library().suggestId(item)),
                "<yellow>Maj + clic droit <gray>: copie, autre identifiant")
                : Icons.of(Material.WRITABLE_BOOK, "<gold><bold>Enregistrer dans la bibliothèque",
                "<gray>Garde une copie de cet item pour",
                "<gray>le redonner plus tard (" + plugin.msg().command() + " donner).",
                "",
                "<yellow>Clic gauche <gray>: enregistrer sous",
                "<white>" + Msg.escape(plugin.library().suggestId(item)),
                "<yellow>Clic droit <gray>: autre identifiant");
        button(39, saveIcon, c -> {
            ItemStack edited = target.current(); // l'item édité, pas ce qu'il tient maintenant
            if (edited == null) {
                plugin.editor().itemChanged(player);
                return;
            }
            if (linked != null && !c.isRightClick()) {
                if (plugin.library().update(player, edited, linked)) ((DraftItem) target).markSaved();
                refresh();
                return;
            }
            // Brouillon lié : clic droit = copie sous l'identifiant proposé, Maj + clic droit = identifiant à écrire.
            if (!c.isRightClick() || linked != null && !c.isShiftClick()) {
                // Recalculé au clic : le nom ou la bibliothèque ont pu changer depuis l'affichage.
                HubMenu next = save(edited, plugin.library().suggestId(edited));
                if (next == null || next == this) refresh();
                else next.open();
                return;
            }
            HubMenu[] next = {this};
            ask(Question.id(plugin.library().suggestId(edited)), text -> {
                ItemStack now = target.current();
                if (now == null) {
                    plugin.editor().itemChanged(player);
                    return false;
                }
                HubMenu saved = save(now, text);
                if (saved != null) next[0] = saved;
                return saved != null;
            }, () -> next[0].open());
        });
        button(41, Icons.of(Material.BOOKSHELF, "<gold><bold>Bibliothèque",
                "<gray>Items enregistrés : prendre, donner,",
                "<gray>limiter l'édition, supprimer.",
                "",
                "<yellow>Clic : ouvrir"), c -> LibraryMenu.open(plugin, player, this::open));
        ItemStack recipes = RecipeListMenu.accessIcon(plugin, player);
        if (recipes != null) button(49, recipes, c -> RecipeListMenu.access(plugin, player, this::open, c));
        // Item en main alors qu'un brouillon attend : sans cette case, rien ne le rappellerait ici.
        ItemStack draft = target.isDraft() ? null : ResumeButton.icon(plugin.drafts().get(player));
        if (draft != null) button(ResumeButton.SLOT, draft, c -> openDraft(plugin, player));
    }

    /**
     * Enregistre l'item sous un nouvel identifiant, et renvoie le menu à montrer ensuite (null : refusé). Un brouillon créé de zéro
     * devient celui de l'item enregistré : « Prendre l'objet » en sort alors un exemplaire de la bibliothèque, au lieu
     * d'une copie sans identifiant. Celui d'un item de la bibliothèque ne change pas : la copie est un autre item.
     */
    private HubMenu save(ItemStack edited, String id) {
        if (!plugin.library().save(player, edited, id, false)) return null;
        if (!(target instanceof DraftItem draft) || draft.libraryId() != null) return this;
        ItemLibrary.Entry e = plugin.library().library().get(ItemLibrary.normalize(id));
        draft.link(e.id(), e.item());
        return new HubMenu(plugin, target); // autre titre, autres boutons
    }

    /**
     * Item fabriqué par un autre plugin (boisson de Brewery...) : on le signale sous l'aperçu, car ce plugin garde la
     * main sur ce qui fait l'item (ses effets propres) et peut réécrire son nom ou sa description.
     */
    private void origin(int slot, ItemStack item) {
        ItemOrigins.Origin o = plugin.origins().of(item);
        if (o == null) return;
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Reconnu à ses données « " + Msg.escape(o.namespace()) + " ».");
        List<Component> about = plugin.integrations().describe(item);
        lore.add("");
        if (o.plugin() == null) {
            lore.add("<red>Ce plugin n'est pas installé ici :");
            lore.add("<red>ses effets propres ne marchent pas.");
        } else {
            lore.add("<gray>Ses effets propres restent gérés par");
            lore.add("<gray>ce plugin. Tu peux lui ajouter des");
            lore.add("<gray>actions, des protections, l'enregistrer.");
            lore.add("");
            lore.add("<gold>Attention : <gray>ce plugin peut réécrire");
            lore.add("<gray>son nom ou sa description, et changer");
            lore.add("<gray>son type peut le rendre inutilisable.");
            List<String> notes = plugin.integrations().editNotes(item);
            if (!notes.isEmpty()) {
                lore.add("");
                lore.addAll(notes);
            }
        }
        List<Component> lines = new ArrayList<>(about);
        if (!about.isEmpty()) lines.add(Component.empty());
        for (String l : lore) lines.add(Msg.item(l));
        button(slot, Icons.of(Material.KNOWLEDGE_BOOK, Msg.item("<light_purple><bold>Item de <o>", Msg.ph("o", o.label())),
                lines), null);
    }

    /** Réglages propres à certains items : tête de joueur (texture), potions et flèches (effets, couleur). */
    private void special(int slot, ItemStack item) {
        if (HeadMenu.applies(item)) {
            category(slot, Material.PLAYER_HEAD, "Tête personnalisée", () -> new HeadMenu(plugin, target),
                    "Tête d'un joueur ou texture", "des sites de têtes.");
        } else if (PotionMenu.applies(item)) {
            category(slot, Material.POTION, "Potion", () -> new PotionMenu(plugin, target),
                    "Couleur et effets personnalisés.");
        } else {
            button(slot, Icons.of(Material.GRAY_DYE, "<dark_gray><bold>Réglages spéciaux",
                    "<dark_gray>Pour une tête de joueur (texture)",
                    "<dark_gray>ou une potion, une flèche à effet",
                    "<dark_gray>(couleur, effets)."), null);
        }
    }

    /**
     * « Prendre l'objet » pour un item de la bibliothèque : c'est elle qui sort l'exemplaire, compté et certifié comme
     * un don. Avec des changements en attente, ils y sont d'abord enregistrés : l'exemplaire est ce que montre l'aperçu.
     */
    private void takeLinkedButton(int slot, DraftItem draft, ItemStack item) {
        ItemLibrary.Entry e = plugin.library().library().get(draft.libraryId());
        if (e == null) {
            button(slot, Icons.of(Material.GRAY_DYE, "<dark_gray><bold>Prendre l'objet",
                    "<red>Supprimé de la bibliothèque entre-temps.",
                    "<gray>Enregistre-le comme nouvel item : clic",
                    "<gray>droit sur le livre, à gauche."), null);
            return;
        }
        if (e.remaining() == 0) {
            button(slot, Icons.of(Material.GRAY_DYE, "<dark_gray><bold>Prendre l'objet",
                    "<red>Édition épuisée : " + e.distributed() + "/" + e.limit() + ".",
                    "<gray>La limite se règle dans sa fiche, dans",
                    "<gray>la bibliothèque."), null);
            return;
        }
        List<String> lore = new ArrayList<>(List.of(
                "<gray>Un exemplaire de la bibliothèque, compté",
                "<gray>comme un don.",
                LibraryEntryMenu.stock(e)));
        boolean changed = draft.isCustomized();
        if (changed) {
            lore.add("<gold>Tes changements sont d'abord enregistrés,");
            lore.add("<gold>comme avec « Mettre à jour ».");
        }
        lore.add("");
        lore.add("<yellow>Clic <gray>: " + (changed ? "mettre à jour et en prendre 1" : "en prendre 1"));
        if (!Gifts.numbered(item) && item.getMaxStackSize() > 1) lore.add("<yellow>Maj + clic <gray>: en prendre une pile");
        button(slot, Icons.of(Material.CHEST, "<green><bold>Prendre l'objet", lore), c -> takeLinked(draft, c.isShiftClick()));
    }

    /** Clic sur la case ci-dessus : tout est relu, la bibliothèque a pu changer depuis l'affichage. */
    private void takeLinked(DraftItem draft, boolean stack) {
        ItemStack edited = draft.current();
        ItemLibrary.Entry e = plugin.library().library().get(draft.libraryId());
        // Supprimé ou épuisé : rien ne sortira, donc ne pas enregistrer les changements pour autant.
        if (edited != null && e != null && e.remaining() > 0) {
            boolean upToDate = !draft.isCustomized() || edited.isSimilar(e.item());
            if (upToDate || plugin.library().update(player, edited, e.id())) {
                draft.markSaved();
                int amount = stack && !Gifts.numbered(edited) ? Math.min(edited.getMaxStackSize(), e.remaining()) : 1;
                plugin.library().take(player, e.id(), amount);
            }
        }
        refresh();
    }

    /**
     * Donne une copie du brouillon (création d'items : permission revérifiée à chaque clic). Jamais pour un brouillon
     * de la bibliothèque : ses exemplaires sortent par la bibliothèque, comptés et certifiés. {@code raw} : garder
     * les variables ({joueur}, {date}) au lieu de les remplacer.
     */
    private void take(boolean stack, boolean raw) {
        if (libraryId(target) != null || !plugin.editor().allowed(player)) return;
        ItemStack item = target.current();
        if (item == null) {
            plugin.editor().itemChanged(player);
            player.closeInventory();
            return;
        }
        if (!raw) item = plugin.library().draftCopy(player, item);
        plugin.library().receive(player, item, stack ? item.getMaxStackSize() : 1);
        if (!raw && Gifts.uses(item, Gifts.NUMBER, Gifts.MAX)) {
            plugin.msg().send(player, "<gray>{numero} et {max} ne sont remplacés qu'en sortant l'item de la "
                    + "bibliothèque : c'est elle qui compte les exemplaires.");
        }
    }

    private void category(int slot, Material icon, String name, Supplier<EditorMenu> menu, String... description) {
        List<String> lore = new ArrayList<>();
        for (String line : description) lore.add("<gray>" + line);
        lore.add("");
        lore.add("<yellow>Clic : ouvrir");
        button(slot, Icons.of(icon, "<gold><bold>" + name, lore), c -> menu.get().open());
    }
}
