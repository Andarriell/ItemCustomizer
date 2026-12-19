package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.Perms;
import fr.andariell.itemcustomizer.edit.DraftItem;
import fr.andariell.itemcustomizer.integration.ItemProvider;
import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import fr.andariell.itemcustomizer.text.TextSource;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * « Items des plugins » : les catalogues des plugins d'items custom installés (voir Integrations), un onglet par
 * plugin. Choisir un item démarre un brouillon dessus, comme « Créer un objet » : on peut ensuite lui ajouter des
 * actions ou des protections, le prendre, ou l'enregistrer dans la bibliothèque pour le donner. Les items affichés
 * sont des copies : MenuListener annule tous les clics.
 */
final class PluginItemsMenu implements Menu {

    private static final int FIRST = 9, PER_PAGE = 36, MAX_TABS = 9;
    private static final int PREV = 45, INFO = 47, BACK = 49, SEAL = 50, VARIANT = 51, NEXT = 53;
    /** Longueur visible maximale de l'étiquette d'un item scellé (une ligne de description). */
    private static final int SEAL_MAX = 48;
    /** Délai pour confirmer le remplacement d'un brouillon déjà personnalisé (second clic). */
    private static final long CONFIRM_MS = 5000;

    private final ItemCustomizerPlugin plugin;
    private final Player player;
    private final Runnable onBack;
    private final MenuLook look;
    private final Inventory inv;
    /** Onglet ouvert, par nom de plugin : reste juste si un plugin est désactivé entre deux affichages. */
    private String tab;
    /** Version choisie (index dans les versions de l'onglet). */
    private int variant;
    /** Scellé : null = non, "" = sans étiquette, sinon l'étiquette (MiniMessage déjà nettoyé). */
    private String seal;
    private int page;
    /** Catalogues et identifiants affichés au dernier affichage, dans l'ordre des cases. */
    private List<ItemProvider> providers = List.of();
    private List<String> shown = List.of();
    /**
     * Icônes déjà fabriquées pendant cette ouverture du menu : changer de page ou d'onglet ne refait pas fabriquer
     * chaque item au plugin. Vidé à chaque ouverture (sa configuration a pu être rechargée).
     */
    private final Map<String, ItemStack> icons = new HashMap<>();
    private String pendingReplace;
    private long pendingReplaceAt;

    private PluginItemsMenu(ItemCustomizerPlugin plugin, Player player, Runnable onBack) {
        this.plugin = plugin;
        this.player = player;
        this.onBack = onBack;
        this.look = MenuLook.of(player);
        this.inv = look.inventory(this, 54, Msg.parse("<dark_aqua><bold>Items des plugins"));
    }

    /** Case qui mène à ce menu, ou null s'il n'y a aucun plugin à proposer. */
    static ItemStack accessIcon(ItemCustomizerPlugin plugin) {
        List<ItemProvider> providers = plugin.integrations().available();
        if (providers.isEmpty()) return null;
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Items custom des autres plugins,");
        lore.add("<gray>fabriqués par eux (ils gardent");
        lore.add("<gray>leurs effets) :");
        for (ItemProvider p : providers) lore.add("<white>• " + Msg.escape(p.title()));
        lore.add("");
        lore.add("<yellow>Clic : ouvrir");
        return Icons.of(Material.ENDER_CHEST, "<light_purple><bold>Items des plugins", lore);
    }

    /** {@code onBack} : rouvre le menu d'où l'on vient. */
    static void open(ItemCustomizerPlugin plugin, Player player, Runnable onBack) {
        if (!plugin.editor().allowed(player)) return;
        new PluginItemsMenu(plugin, player, onBack).open();
    }

    private void open() {
        icons.clear();
        render();
        player.openInventory(inv);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inv;
    }

    /** Catalogue de l'onglet ouvert (le premier par défaut), ou null s'il n'y en a aucun. */
    private ItemProvider current() {
        for (ItemProvider p : providers) if (p.plugin().equals(tab)) return p;
        if (providers.isEmpty()) return null;
        tab = providers.getFirst().plugin();
        return providers.getFirst();
    }

    /** Scellé à demander à ce catalogue (null s'il ne sait pas sceller). */
    private String seal(ItemProvider p) {
        return p.sealable() ? seal : null;
    }

    /** Clé d'un item tel qu'il serait fabriqué maintenant (icônes déjà faites, second clic de confirmation). */
    private String key(ItemProvider p, String id, String variantKey) {
        return p.plugin() + '\0' + variantKey + '\0' + seal(p) + '\0' + id;
    }

    /** Clé de la version choisie dans ce catalogue, ou null s'il n'en propose pas. */
    private String variantKey(ItemProvider p) {
        List<ItemProvider.Variant> variants = p.variants();
        if (variants.isEmpty()) return null;
        variant = Math.clamp(variant, 0, variants.size() - 1);
        return variants.get(variant).key();
    }

    private void render() {
        inv.clear();
        List<ItemProvider> all = plugin.integrations().available();
        providers = all.subList(0, Math.min(all.size(), MAX_TABS));
        ItemProvider current = current();
        for (int i = 0; i < FIRST; i++) {
            inv.setItem(i, i < providers.size() ? tabIcon(providers.get(i), providers.get(i) == current) : look.filler());
        }
        shown = current == null ? List.of() : current.ids();
        int pages = Math.max(1, (shown.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.clamp(page, 0, pages - 1);
        if (current != null) {
            String v = variantKey(current);
            for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < shown.size(); i++) {
                inv.setItem(FIRST + i, icon(current, shown.get(page * PER_PAGE + i), v));
            }
        }
        if (current == null) {
            inv.setItem(22, Icons.of(Material.BARRIER, "<red><bold>Aucun plugin d'items reconnu",
                    "<gray>Plugins pris en charge :",
                    "<white>TheBrewingProject",
                    "",
                    "<gray>Les items des autres plugins peuvent",
                    "<gray>tout de même être pris en main puis",
                    "<gray>enregistrés dans la bibliothèque."));
        } else if (shown.isEmpty()) {
            inv.setItem(22, Icons.of(Material.CLOCK, "<yellow><bold>Aucun item pour l'instant",
                    "<gray>" + Msg.escape(current.plugin()) + " n'a pas d'item à proposer,",
                    "<gray>ou finit de charger sa configuration.",
                    "<gray>Rouvre ce menu dans un instant."));
        }
        for (int i = FIRST + PER_PAGE; i < 54; i++) inv.setItem(i, look.filler());
        if (page > 0) inv.setItem(PREV, Icons.of(Material.ARROW, "<yellow>« Page précédente"));
        if (page < pages - 1) inv.setItem(NEXT, Icons.of(Material.ARROW, "<yellow>Page suivante »"));
        inv.setItem(INFO, Icons.of(Material.BOOK, "<gold><bold>Items des plugins",
                "<gray>Fabriqués par leur plugin : ils gardent",
                "<gray>ce qui les fait marcher (recette,",
                "<gray>qualité et effets d'une boisson...).",
                "",
                "<gray>Choisis-en un pour lui ajouter des",
                "<gray>actions ou des protections, puis",
                "<gray>prends-le ou enregistre-le dans la",
                "<gray>bibliothèque pour le donner."));
        inv.setItem(BACK, Icons.of(Material.ARROW, "<yellow>« Retour", "<dark_gray>Page " + (page + 1) + "/" + pages));
        if (current != null && current.variants().size() > 1) inv.setItem(VARIANT, variantButton(current));
        if (current != null && current.sealable()) inv.setItem(SEAL, sealButton());
        ItemStack resume = ResumeButton.icon(plugin, player);
        if (resume != null) inv.setItem(ResumeButton.SLOT, resume);
    }

    private ItemStack sealButton() {
        List<Component> lore = new ArrayList<>();
        lore.add(Msg.item("<gray>Cache le détail de la recette"));
        lore.add(Msg.item("<gray>(ingrédients, durées) : restent le"));
        lore.add(Msg.item("<gray>type des étapes, la qualité et une"));
        lore.add(Msg.item("<gray>étiquette, ex. « Cuvée de Noël 2026 »."));
        lore.add(Component.empty());
        if (seal == null) {
            lore.add(Msg.item("<gray>Actuel : <red>non"));
        } else {
            lore.add(Msg.item("<gray>Actuel : <green>oui"));
            lore.add(seal.isEmpty() ? Msg.item("<gray>Étiquette : <dark_gray>aucune")
                    : Msg.item("<gray>Étiquette : ").append(ItemText.parse(seal)));
        }
        lore.add(Component.empty());
        lore.add(Msg.item("<yellow>Clic gauche <gray>: sceller / ne plus sceller"));
        lore.add(Msg.item("<yellow>Clic droit <gray>: écrire l'étiquette"));
        lore.add(Msg.item("<dark_gray>{joueur}, {date} et {numero} y sont"));
        lore.add(Msg.item("<dark_gray>remplacés comme dans la description."));
        return Icons.glow(Icons.of(Material.HONEYCOMB, Msg.item("<gold><bold>Scellée"), lore), seal != null);
    }

    /** Étiquette écrite dans une fenêtre : nettoyée (balises sûres seulement), puis le menu est rouvert. */
    private void askSealLabel() {
        AskDialog.open(plugin, player, Question.colored("Étiquette de la boisson scellée", "Étiquette",
                seal == null || seal.isEmpty() ? null : seal, NamedTextColor.WHITE,
                "<yellow>Par exemple <white>Cuvée de Noël 2026</white>."), text -> {
            Component label = ItemText.parse(text.strip());
            if (ItemText.visibleLength(label) > SEAL_MAX) {
                plugin.msg().send(player, "<red>Étiquette trop longue (" + SEAL_MAX + " caractères au plus).");
                return false;
            }
            if (ItemText.plain(label).isBlank()) {
                plugin.msg().send(player, "<red>Étiquette vide.");
                return false;
            }
            seal = ItemText.toMiniMessage(label);
            pendingReplace = null;
            return true;
        }, () -> player.hasPermission(Perms.STAFF), this::open, () -> { });
    }

    private ItemStack tabIcon(ItemProvider p, boolean open) {
        int count = open ? shown.size() : p.ids().size();
        return Icons.glow(Icons.of(p.icon(), (open ? "<green><bold>" : "<gold>") + Msg.escape(p.title()),
                "<gray>" + count + " item(s)", "", open ? "<green>Onglet ouvert" : "<yellow>Clic : ouvrir"), open);
    }

    /** Bouton des versions : la version choisie et la liste de toutes. */
    private ItemStack variantButton(ItemProvider p) {
        List<ItemProvider.Variant> variants = p.variants();
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Version des items proposés :");
        for (int i = 0; i < variants.size(); i++) {
            lore.add((i == variant ? "<green>▶ " : "<gray>  ") + Msg.escape(variants.get(i).label()));
        }
        lore.add("");
        lore.add("<yellow>Clic gauche <gray>: suivante");
        lore.add("<yellow>Clic droit <gray>: précédente");
        return Icons.of(Material.CLOCK, "<gold><bold>" + Msg.escape(p.variantTitle()) + " : <white>"
                + Msg.escape(variants.get(variant).label()), lore);
    }

    /** L'item fabriqué par son plugin, avec son identifiant et l'instruction ajoutés à sa description. */
    private ItemStack icon(ItemProvider p, String id, String variantKey) {
        String key = key(p, id, variantKey);
        ItemStack made = icons.computeIfAbsent(key, k -> {
            ItemStack it = p.create(id, variantKey, seal(p));
            return it == null ? null : it.asOne();
        });
        if (made == null) {
            return Icons.of(Material.BARRIER, "<red>" + Msg.escape(id), "<gray>Cet item n'existe plus",
                    "<gray>(configuration rechargée).");
        }
        ItemStack it = made.clone();
        TooltipDisplay tooltip = it.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        // Une infobulle entièrement masquée cacherait l'instruction : l'aperçu la remet.
        if (tooltip != null && tooltip.hideTooltip()) it.resetData(DataComponentTypes.TOOLTIP_DISPLAY);
        boolean confirm = key.equals(pendingReplace);
        it.editMeta(meta -> {
            List<Component> lore = new ArrayList<>();
            List<Component> own = meta.lore();
            if (own != null) lore.addAll(own);
            lore.add(Component.empty());
            lore.add(Msg.item("<dark_gray><id>", Msg.ph("id", id)));
            lore.add(confirm ? Msg.item("<red><bold>Clique à nouveau : remplace ton brouillon")
                    : Msg.item("<yellow>Clic : créer un objet à partir de celui-ci"));
            meta.lore(lore);
        });
        if (confirm) it.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        return it;
    }

    @Override
    public void onClick(int slot, ClickType click) {
        if (slot < FIRST) {
            if (slot < providers.size()) {
                tab = providers.get(slot).plugin();
                variant = 0;
                seal = null;
                page = 0;
                pendingReplace = null;
                render();
            }
            return;
        }
        if (slot < FIRST + PER_PAGE) {
            int index = page * PER_PAGE + slot - FIRST;
            ItemProvider current = current();
            if (current != null && index < shown.size()) pick(current, shown.get(index));
            return;
        }
        switch (slot) {
            case PREV -> {
                page--;
                render();
            }
            case NEXT -> {
                page++;
                render();
            }
            case VARIANT -> {
                ItemProvider current = current();
                if (current == null || current.variants().size() < 2) return;
                variant = Math.floorMod(variant + (click.isRightClick() ? -1 : 1), current.variants().size());
                pendingReplace = null;
                render();
            }
            case SEAL -> {
                ItemProvider current = current();
                if (current == null || !current.sealable()) return;
                pendingReplace = null;
                if (click.isRightClick()) {
                    askSealLabel();
                    return;
                }
                seal = seal == null ? "" : null;
                render();
            }
            case ResumeButton.SLOT -> ResumeButton.open(plugin, player);
            case BACK -> {
                if (onBack != null) onBack.run();
                else player.closeInventory();
            }
            default -> {
            }
        }
    }

    /**
     * Démarre un brouillon sur un item fabriqué à l'instant par son plugin (pas sur l'icône affichée) ; un brouillon
     * déjà personnalisé n'est remplacé qu'au second clic.
     */
    private void pick(ItemProvider p, String id) {
        if (!plugin.editor().allowed(player)) return;
        String v = variantKey(p);
        String key = key(p, id, v);
        DraftItem current = plugin.drafts().get(player);
        long now = System.currentTimeMillis();
        boolean confirmed = key.equals(pendingReplace) && now - pendingReplaceAt <= CONFIRM_MS;
        if (current != null && current.isCustomized() && !confirmed) {
            pendingReplace = key;
            pendingReplaceAt = now;
            ResumeButton.warnReplace(plugin, current);
            render();
            return;
        }
        ItemStack made = p.create(id, v, seal(p));
        if (made == null || made.isEmpty()) {
            plugin.msg().send(player, "<red>Cet item n'existe plus dans " + Msg.escape(p.plugin()) + ".");
            icons.clear();
            render();
            return;
        }
        String label = seal(p);
        if (label != null && !label.isEmpty()) adoptLabel(made, label);
        DraftItem draft = plugin.drafts().create(player, made);
        new HubMenu(plugin, draft).open();
    }

    /**
     * La ligne qui affiche l'étiquette devient une ligne d'ItemCustomizer (son texte source est enregistré) : elle se
     * modifie dans l'éditeur, ses variables sont remplacées au don et la bouteille souvenir la garde. Le plugin
     * écrit sa description déjà rendue : la ligne se retrouve à son texte.
     */
    private static void adoptLabel(ItemStack item, String label) {
        String plain = ItemText.plain(ItemText.parse(label));
        item.editMeta(meta -> {
            List<Component> lore = ItemText.lore(meta);
            for (int i = lore.size() - 1; i >= 0; i--) {
                if (!ItemText.plain(lore.get(i)).equals(plain)) continue;
                List<String> sources = new ArrayList<>(TextSource.lore(meta, lore.size()));
                sources.set(i, "<gray>" + label);
                TextSource.write(meta, TextSource.name(meta), sources);
                return;
            }
        });
    }
}
