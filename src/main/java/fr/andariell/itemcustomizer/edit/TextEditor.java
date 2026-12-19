package fr.andariell.itemcustomizer.edit;

import fr.andariell.itemcustomizer.Settings;
import fr.andariell.itemcustomizer.text.HiddenStyle;
import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import fr.andariell.itemcustomizer.text.NumberedText;
import fr.andariell.itemcustomizer.text.TextSource;
import fr.andariell.itemcustomizer.text.TextStyle;
import io.papermc.paper.persistence.PersistentDataContainerView;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Modifications du nom et de la description, communes à la commande et au menu. La permission et les plafonds sont
 * vérifiés ici, au moment d'appliquer : la permission a pu être retirée pendant que le joueur écrivait.
 * Chaque méthode envoie elle-même le message d'erreur et renvoie false si rien n'a été modifié.
 */
public final class TextEditor {

    /**
     * Nom et description d'un item, avant ou après une modification, avec leur texte d'origine ({@link TextSource}) :
     * {@code loreSrc} a toujours la même taille que {@code lore}.
     */
    private record State(Component name, String nameSrc, List<Component> lore, List<String> loreSrc) {

        State withName(Component name, String src) {
            return new State(name, src, lore, loreSrc);
        }

        State withLore(List<Component> lore, List<String> src) {
            return new State(name, nameSrc, lore, src);
        }

        static State of(ItemMeta meta) {
            List<Component> lore = ItemText.lore(meta);
            return new State(ItemText.name(meta), TextSource.name(meta), lore, TextSource.lore(meta, lore.size()));
        }

        int weight() {
            return ItemText.weight(name, lore) + TextSource.weight(nameSrc, loreSrc);
        }
    }

    private final Supplier<Settings> settings;
    private final Msg msg;
    private final ItemEditor editor;

    public TextEditor(Supplier<Settings> settings, Msg msg, ItemEditor editor) {
        this.settings = settings;
        this.msg = msg;
        this.editor = editor;
    }

    private void itemChanged(Player p) {
        editor.itemChanged(p);
    }

    /** Texte à proposer pour modifier le nom (null si l'item garde son nom d'origine). */
    public static String editableName(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        return TextSource.editable(TextSource.name(meta), ItemText.name(meta));
    }

    /** Texte à proposer pour modifier la ligne {@code index} (null si elle n'existe pas). */
    public static String editableLine(ItemStack item, int index) {
        ItemMeta meta = item.getItemMeta();
        List<Component> lore = ItemText.lore(meta);
        if (index < 0 || index >= lore.size()) return null;
        return TextSource.editable(TextSource.lore(meta, lore.size()).get(index), lore.get(index));
    }

    /** Nom à montrer dans le champ d'une fenêtre : sans ses balises si ses effets peuvent être gardés à part. */
    public static String shownName(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        return HiddenStyle.shown(TextSource.name(meta), ItemText.name(meta));
    }

    /**
     * Toute la description, numérotée ({@link NumberedText}), sans les lignes de rareté qui l'encadrent. {@code more} : avec
     * une ligne vide de plus à la fin, prête à être écrite ; elle n'est pas gardée si elle reste vide.
     */
    public static String shownLore(ItemStack item, boolean more) {
        State s = State.of(item.getItemMeta());
        Rarities.Layout body = body(item);
        List<String> lines = new ArrayList<>();
        for (int i = body.start(); i < body.end(); i++) lines.add(HiddenStyle.shown(s.loreSrc().get(i), s.lore().get(i)));
        if (more && !lines.isEmpty()) lines.add("");
        return NumberedText.write(lines, body.start() + 1);
    }

    /** Place de la description propre à l'item, entre l'en-tête et le pied de son palier de rareté. */
    public static Rarities.Layout body(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        return layout(meta, ItemText.lore(meta));
    }

    /** Rangs des lignes propres à l'item qu'on peut mettre en forme : ni vides, ni ajoutées par la rareté. */
    public static List<Integer> ownLines(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        return ownLines(ItemText.lore(meta), rarityLines(meta));
    }

    private static List<Integer> ownLines(List<Component> lore, BitSet tier) {
        return IntStream.range(0, lore.size()).filter(i -> !tier.get(i) && !ItemText.isBlank(lore.get(i))).boxed().toList();
    }

    /** Le nom tel qu'il serait avec {@code typed} écrit dans le champ. */
    public static Component previewName(ItemStack item, String typed) {
        ItemMeta meta = item.getItemMeta();
        return ItemText.parse(HiddenStyle.typed(TextSource.name(meta), ItemText.name(meta), typed));
    }

    /** La description entière telle qu'elle serait avec {@code typed}, lignes de rareté comprises. */
    public static List<Component> previewLore(ItemStack item, String typed) {
        ItemMeta meta = item.getItemMeta();
        return rewrite(meta, State.of(meta), typed, new ArrayList<>()).lore();
    }

    // ------------------------------------------------------------------ opérations

    /** Nom écrit dans la fenêtre : il garde ses effets, sauf si une balise y est écrite. */
    public boolean writeName(EditTarget target, String typed) {
        return change(target, s -> {
            if (typed.equals(HiddenStyle.shown(s.nameSrc(), s.name()))) return s;
            String raw = HiddenStyle.typed(s.nameSrc(), s.name(), typed);
            return s.withName(ItemText.parse(raw), raw);
        });
    }

    /**
     * Toute la description d'un coup, écrite à partir de {@link #shownLore}. Les lignes de rareté ne bougent pas, et chaque
     * ligne garde ses effets.
     */
    public boolean writeLore(EditTarget target, String typed) {
        List<String> bottom = new ArrayList<>();
        return change(target, (meta, s) -> {
            bottom.clear();
            Rarities.Layout body = layout(meta, s.lore());
            State after = rewrite(meta, s, typed, bottom);
            int lines = after.lore().size() - s.lore().size() + body.end() - body.start();
            if (after.lore().subList(body.start(), body.start() + lines).stream().allMatch(ItemText::isBlank)) {
                msg.send(target.player(), "<red>La description est vide. Pour la retirer, la case « Vider la description » "
                        + "est dans le menu.");
                return null;
            }
            return after;
        }, meta -> {
            if (!bottom.isEmpty()) tierLines(meta, Rarities.BOTTOM, bottom);
        });
    }

    /** {@code bottom} reçoit le nouveau pied du palier s'il faut maintenant une ligne vide au-dessus. */
    private static State rewrite(ItemMeta meta, State s, String typed, List<String> bottom) {
        Rarities.Layout body = layout(meta, s.lore());
        List<Component> lore = new ArrayList<>(s.lore().subList(0, body.start()));
        List<String> src = new ArrayList<>(s.loreSrc().subList(0, body.start()));
        for (NumberedText.Line line : NumberedText.read(typed, body.start() + 1, body.end() - body.start())) {
            rewriteLine(s, line.from() < 0 ? -1 : body.start() + line.from(), line.text(), lore::add, src::add);
        }
        int end = lore.size();
        lore.addAll(s.lore().subList(body.end(), s.lore().size()));
        src.addAll(s.loreSrc().subList(body.end(), s.lore().size()));
        if (body.start() == body.end() && end > body.start()) separateFooter(meta, end, lore, src, bottom);
        return s.withLore(lore, src);
    }

    /** {@code index} : ligne d'avant dont ce texte vient, ou -1. Un texte qui n'a pas changé est repris tel quel. */
    private static void rewriteLine(State s, int index, String typed, Consumer<Component> line, Consumer<String> source) {
        Component old = index < 0 ? null : s.lore().get(index);
        String oldSrc = index < 0 ? null : s.loreSrc().get(index);
        if (old != null && typed.equals(HiddenStyle.shown(oldSrc, old))) {
            line.accept(old);
            source.accept(oldSrc);
            return;
        }
        String raw = typed.isBlank() ? "" : HiddenStyle.typed(oldSrc, old, typed);
        line.accept(lineText(raw));
        source.accept(raw);
    }

    /**
     * Première ligne d'une description vide : le pied du palier, s'il y en a un en {@code at}, était posé seul et doit
     * maintenant en être séparé par une ligne vide. {@code bottom} reçoit alors le nouveau pied.
     */
    private static void separateFooter(ItemMeta meta, int at, List<Component> lore, List<String> src, List<String> bottom) {
        List<String> foot = tierLines(meta, Rarities.BOTTOM);
        if (foot.isEmpty() || foot.getFirst().isEmpty() || at >= lore.size()) return;
        lore.add(at, Component.empty());
        src.add(at, "");
        bottom.add("");
        bottom.addAll(foot);
    }

    /** Texte vide ou null : l'item reprend son nom d'origine. */
    public boolean setName(EditTarget target, String raw) {
        return change(target, (meta, s) -> {
            if (raw == null || raw.isBlank()) return s.withName(null, null);
            return s.withName(ItemText.parse(raw), raw);
        }, meta -> {
            if (raw == null || raw.isBlank()) meta.setRarity(null); // nom d'origine, couleur d'origine
        });
    }

    /**
     * Ajoute une ligne à la position {@code index} (-1 = à la fin), mais toujours entre l'en-tête et le pied du palier
     * de rareté : ils restent la première et la dernière ligne. Texte vide : ligne vide, pour aérer.
     */
    public boolean addLine(EditTarget target, int index, String raw) {
        List<String> bottom = new ArrayList<>();
        return change(target, (meta, s) -> {
            bottom.clear();
            if (index > s.lore().size()) return missingLine(target.player(), index);
            Component line = lineText(raw);
            List<Component> lore = new ArrayList<>(s.lore());
            List<String> src = new ArrayList<>(s.loreSrc());
            Rarities.Layout tier = layout(meta, s.lore());
            int at = index < 0 ? tier.end() : Math.clamp(index, tier.start(), tier.end());
            if (tier.start() == tier.end()) separateFooter(meta, at, lore, src, bottom);
            lore.add(at, line);
            src.add(at, raw == null || raw.isBlank() ? "" : raw);
            return s.withLore(lore, src);
        }, meta -> {
            if (!bottom.isEmpty()) tierLines(meta, Rarities.BOTTOM, bottom);
        });
    }

    public boolean setLine(EditTarget target, int index, String raw) {
        return change(target, s -> {
            if (index < 0 || index >= s.lore().size()) return missingLine(target.player(), index);
            Component line = lineText(raw);
            List<Component> lore = new ArrayList<>(s.lore());
            List<String> src = new ArrayList<>(s.loreSrc());
            lore.set(index, line);
            src.set(index, raw == null || raw.isBlank() ? "" : raw);
            return s.withLore(lore, src);
        });
    }

    public boolean removeLine(EditTarget target, int index) {
        return change(target, (meta, s) -> {
            if (index < 0 || index >= s.lore().size()) return missingLine(target.player(), index);
            BitSet removed = new BitSet();
            removed.set(index);
            return without(meta, s, removed);
        }, TextEditor::joinFooter);
    }

    /** Retire la description propre à l'item ; les lignes de son palier de rareté restent (menu Rareté pour les ôter). */
    public boolean clearLore(EditTarget target) {
        return change(target, (meta, s) -> {
            BitSet removed = layout(meta, s.lore()).added();
            removed.flip(0, s.lore().size());
            if (removed.isEmpty() && !s.lore().isEmpty()) {
                msg.send(target.player(), "<gray>Il ne reste que la rareté de l'item : elle s'enlève dans son menu "
                        + "<white>Rareté</white>, case « Aucune ».");
                return null;
            }
            return without(meta, s, removed);
        }, TextEditor::joinFooter);
    }

    /** Description sans ces lignes, ni la ligne vide qui séparait le pied du palier s'il n'y a plus rien à séparer. */
    private static State without(ItemMeta meta, State s, BitSet removed) {
        BitSet tier = layout(meta, s.lore()).added();
        BitSet own = new BitSet();
        own.set(0, s.lore().size());
        own.andNot(tier);
        own.andNot(removed);
        boolean footer = false;
        List<Component> lore = new ArrayList<>();
        List<String> src = new ArrayList<>();
        for (int i = s.lore().size() - 1; i >= 0; i--) {
            boolean separator = tier.get(i) && ItemText.plain(s.lore().get(i)).isEmpty();
            if (removed.get(i) || separator && (own.isEmpty() || !footer)) continue;
            footer |= tier.get(i);
            lore.addFirst(s.lore().get(i));
            src.addFirst(s.loreSrc().get(i));
        }
        return s.withLore(lore, src);
    }

    /** Après un retrait : le pied n'est plus noté comme précédé d'une ligne vide s'il ne l'est plus. */
    private static void joinFooter(ItemMeta meta) {
        List<String> foot = tierLines(meta, Rarities.BOTTOM);
        if (foot.size() < 2 || !foot.getFirst().isEmpty()) return;
        List<Component> lore = ItemText.lore(meta);
        boolean separated = layout(meta, lore).added().stream().anyMatch(i -> ItemText.plain(lore.get(i)).isEmpty());
        if (!separated) tierLines(meta, Rarities.BOTTOM, foot.subList(1, foot.size()));
    }

    /** Mise en forme d'un texte de l'item : exacte si elle a été réglée depuis le menu, devinée sinon. */
    public record Styled(TextStyle style, boolean exact) {
    }

    /**
     * Mise en forme actuelle du nom ({@code line} = -1) ou d'une ligne de description, ou null si ce texte n'existe
     * pas (nom d'origine, ligne vide ou absente).
     */
    public static Styled style(ItemStack item, int line) {
        ItemMeta meta = item.getItemMeta();
        Component text;
        String source;
        if (line < 0) {
            text = ItemText.name(meta);
            source = TextSource.name(meta);
        } else {
            List<Component> lore = ItemText.lore(meta);
            if (line >= lore.size()) return null;
            text = lore.get(line);
            source = TextSource.lore(meta, lore.size()).get(line);
        }
        return text == null || ItemText.isBlank(text) ? null : styleOf(source, text);
    }

    private static Styled styleOf(String source, Component text) {
        TextStyle exact = TextStyle.read(source, ItemText.plain(text));
        return exact != null ? new Styled(exact, true) : new Styled(TextStyle.guess(text), false);
    }

    /**
     * Remplace la mise en forme du nom ({@code line} = -1) ou d'une ligne par {@code style} : le texte est gardé,
     * sa mise en forme d'avant (balises tapées, charte de rareté) est remplacée, pas cumulée.
     */
    public boolean setStyle(EditTarget target, int line, TextStyle style) {
        return restyle(target, line, style.prefix(), null);
    }

    /**
     * Comme {@link #setStyle}, en laissant au texte sa couleur normale : le nom perd aussi la rareté Minecraft qui lui
     * en donnait une autre (posée par une ancienne version du plugin, un autre plugin ou une commande).
     */
    public boolean setPlainStyle(EditTarget target, int line, TextStyle style) {
        return restyle(target, line, style.prefix(), line < 0 ? meta -> meta.setRarity(null) : null);
    }

    /**
     * Donne au nom les couleurs du palier ({@code style-nom}, ou à défaut celle de sa rareté Minecraft). Jamais fait
     * en choisissant le palier : seulement quand le joueur le demande pour le nom.
     */
    public boolean matchName(EditTarget target, Rarities.Tier tier) {
        return restyle(target, -1, tier.style(), meta -> {
            Component name = ItemText.name(meta);
            meta.setRarity(name != null && ItemText.hasColor(name) ? null : tier.rarity());
        });
    }

    /** {@code prefix} : balises ouvrantes mises devant le texte brut ; {@code extra} : voir {@link #change}. */
    private boolean restyle(EditTarget target, int line, String prefix, Consumer<ItemMeta> extra) {
        Player p = target.player();
        return change(target, (meta, s) -> {
            Component text = line < 0 ? s.name() : line < s.lore().size() ? s.lore().get(line) : null;
            if (text == null || ItemText.isBlank(text)) {
                msg.send(p, line < 0 ? "<red>Donne d'abord un nom à l'item : le style s'applique à ce texte."
                        : "<red>Cette ligne est vide (ou a disparu) : rien à mettre en forme.");
                return null;
            }
            String src = prefix + Msg.escape(ItemText.plain(text));
            Component styled = styled(p, text, src);
            if (styled == null) return null;
            if (line < 0) return s.withName(styled, src);
            List<Component> lore = new ArrayList<>(s.lore());
            List<String> loreSrc = new ArrayList<>(s.loreSrc());
            lore.set(line, styled);
            loreSrc.set(line, src);
            return s.withLore(lore, loreSrc);
        }, extra);
    }

    /** {@code text} avec la mise en forme de {@code src}, ou null si ses mots changeraient (message envoyé). */
    private Component styled(Player p, Component text, String src) {
        Component styled = ItemText.parse(src);
        // Un « & » suivi d'une lettre de code (texte venu d'un autre plugin) serait relu comme une couleur : on vérifie que
        // le texte visible n'a pas changé plutôt que d'abîmer le nom.
        if (ItemText.plain(styled).equals(ItemText.plain(text))) return styled;
        msg.send(p, "<red>Ce texte contient un code « & » qui serait lu comme une couleur : réécris-le "
                + "d'abord (menu Nom et description).");
        return null;
    }

    /** Change la mise en forme de toutes les lignes propres à l'item ; chacune garde ce que {@code change} ne touche pas. */
    public boolean setStyles(EditTarget target, UnaryOperator<TextStyle> change) {
        return change(target, (meta, s) -> {
            List<Component> lore = new ArrayList<>(s.lore());
            List<String> src = new ArrayList<>(s.loreSrc());
            List<Integer> own = ownLines(s.lore(), layout(meta, s.lore()).added());
            if (own.isEmpty()) {
                msg.send(target.player(), "<red>La description est vide : rien à mettre en forme.");
                return null;
            }
            for (int i : own) {
                Component text = s.lore().get(i);
                String raw = change.apply(styleOf(src.get(i), text).style()).apply(ItemText.plain(text));
                Component styled = styled(target.player(), text, raw);
                if (styled == null) return null;
                lore.set(i, styled);
                src.set(i, raw);
            }
            return s.withLore(lore, src);
        }, null);
    }

    /**
     * Donne cette rareté à l'item, ou la retire ({@link Rarities.Choice#NONE}) : en-têtes et pieds de description à la
     * place de ceux d'avant, et brillance. Le nom et sa couleur ne changent pas (voir {@link #matchName}).
     * {@code charter} : la charte, pour savoir ce que la rareté d'avant avait réglé.
     */
    public boolean setRarity(EditTarget target, Rarities.Choice rarity, List<Rarities.Tier> charter) {
        List<String> top = new ArrayList<>(), bottom = new ArrayList<>();
        return change(target, (meta, s) -> {
            top.clear();
            bottom.clear();
            BitSet old = layout(meta, s.lore()).added();
            List<Component> lore = new ArrayList<>();
            List<String> src = new ArrayList<>();
            for (int i = old.nextClearBit(0); i < s.lore().size(); i = old.nextClearBit(i + 1)) {
                lore.add(s.lore().get(i));
                src.add(s.loreSrc().get(i));
            }
            boolean described = !lore.isEmpty();
            for (Rarities.Tier t : rarity.parts()) {
                if (!t.header().isEmpty()) {
                    lore.add(top.size(), ItemText.parse(t.header()));
                    src.add(top.size(), t.header());
                    top.add(Rarities.plain(t.header()));
                }
                if (t.footer().isEmpty()) continue;
                if (described && bottom.isEmpty()) { // une ligne vide sépare la description du pied
                    lore.add(Component.empty());
                    src.add("");
                    bottom.add("");
                }
                lore.add(ItemText.parse(t.footer()));
                src.add(t.footer());
                bottom.add(Rarities.plain(t.footer()));
            }
            return s.withLore(lore, src);
        }, meta -> {
            var pdc = meta.getPersistentDataContainer();
            Boolean old = rarity(pdc, charter).glint(), glint = rarity.glint();
            // La brillance donnée par l'ancienne rareté part avec elle ; celle réglée autrement dans Apparence reste.
            if (old != null && meta.hasEnchantmentGlintOverride() && old.equals(meta.getEnchantmentGlintOverride())) {
                meta.setEnchantmentGlintOverride(null);
            }
            if (glint != null) meta.setEnchantmentGlintOverride(glint);
            List<Rarities.Tier> parts = rarity.parts(); // un ajout seul est noté à la place du palier
            id(pdc, Rarities.TIER, parts.isEmpty() ? null : parts.getFirst());
            id(pdc, Rarities.EXTRA, parts.size() < 2 ? null : parts.getLast());
            tierLines(meta, Rarities.TOP, top);
            tierLines(meta, Rarities.BOTTOM, bottom);
        });
    }

    private static void id(PersistentDataContainer pdc, NamespacedKey key, Rarities.Tier tier) {
        if (tier == null) pdc.remove(key);
        else pdc.set(key, PersistentDataType.STRING, tier.id());
    }

    private static Rarities.Layout layout(ItemMeta meta, List<Component> lore) {
        return Rarities.layout(lore.stream().map(ItemText::plain).toList(),
                tierLines(meta, Rarities.TOP), tierLines(meta, Rarities.BOTTOM));
    }

    /** Numéros des lignes de description ajoutées par le palier de rareté, ligne vide de séparation comprise. */
    public static BitSet rarityLines(ItemMeta meta) {
        return layout(meta, ItemText.lore(meta)).added();
    }

    /** Manque-t-il à la description une ligne que {@code tier} y avait ajoutée (retirée ou modifiée à la main) ? */
    public static boolean lostLine(ItemStack item, Rarities.Tier tier) {
        ItemMeta meta = item.getItemMeta();
        List<Component> lore = ItemText.lore(meta);
        List<String> found = layout(meta, lore).added().stream().mapToObj(i -> ItemText.plain(lore.get(i))).toList();
        return Stream.of(Rarities.TOP, Rarities.BOTTOM).flatMap(key -> tierLines(meta, key).stream())
                .filter(line -> !line.isEmpty() && !found.contains(line))
                .anyMatch(line -> line.equals(Rarities.plain(tier.header())) || line.equals(Rarities.plain(tier.footer())));
    }

    /** Texte brut des lignes ajoutées par le palier, en haut ({@link Rarities#TOP}) ou en bas. */
    private static List<String> tierLines(ItemMeta meta, NamespacedKey key) {
        return meta.getPersistentDataContainer().getOrDefault(key, PersistentDataType.LIST.strings(), List.of());
    }

    private static void tierLines(ItemMeta meta, NamespacedKey key, List<String> lines) {
        if (lines.isEmpty()) meta.getPersistentDataContainer().remove(key);
        else meta.getPersistentDataContainer().set(key, PersistentDataType.LIST.strings(), List.copyOf(lines));
    }

    /** Palier de rareté appliqué à l'item (identifiant), à défaut l'ajout qu'il a seul, ou null. */
    public static String rarity(ItemStack item) {
        return item.getPersistentDataContainer().get(Rarities.TIER, PersistentDataType.STRING);
    }

    /** Ajout que l'item a en plus de ce palier (identifiant), ou null. */
    public static String rarityExtra(ItemStack item) {
        return item.getPersistentDataContainer().get(Rarities.EXTRA, PersistentDataType.STRING);
    }

    /** Rareté de l'item d'après la charte. */
    public static Rarities.Choice rarity(ItemStack item, List<Rarities.Tier> charter) {
        return rarity(item.getPersistentDataContainer(), charter);
    }

    private static Rarities.Choice rarity(PersistentDataContainerView pdc, List<Rarities.Tier> charter) {
        return Rarities.choice(charter, pdc.get(Rarities.TIER, PersistentDataType.STRING),
                pdc.get(Rarities.EXTRA, PersistentDataType.STRING));
    }

    /** Donne à une icône de menu le cadre d'infobulle de ce palier (ou de cet ajout), en aperçu ; son texte ne change pas. */
    public static ItemStack showTier(ItemStack icon, Rarities.Tier tier) {
        icon.editPersistentDataContainer(pdc -> pdc.set(Rarities.TIER, PersistentDataType.STRING, tier.id()));
        return icon;
    }

    // ------------------------------------------------------------------ mécanique commune

    /**
     * Lit l'état actuel de l'item, calcule le nouveau ({@code edit} renvoie null pour refuser, message déjà envoyé),
     * vérifie les plafonds puis l'écrit dans l'item.
     */
    private boolean change(EditTarget target, Function<State, State> edit) {
        return change(target, (meta, s) -> edit.apply(s), null);
    }

    /** {@code extra} : autres changements appliqués en même temps (null : aucun). */
    private boolean change(EditTarget target, BiFunction<ItemMeta, State, State> edit, Consumer<ItemMeta> extra) {
        Player p = target.player();
        if (!editor.allowed(p)) return false;
        ItemStack item = target.current();
        if (item == null) {
            itemChanged(p);
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        State before = State.of(meta);
        State after = edit.apply(meta, before);
        if (after == null || !withinCaps(p, before, after)) return false;

        boolean ok = target.edit(m -> {
            m.displayName(after.name());
            m.lore(after.lore().isEmpty() ? null : after.lore());
            TextSource.write(m, after.nameSrc(), after.loreSrc());
            if (extra != null) extra.accept(m);
        });
        if (!ok) itemChanged(p);
        return ok;
    }

    /**
     * Nombre de lignes et poids. Une modification qui ne fait qu'alléger reste permise : un item venu d'un autre
     * plugin, déjà au-dessus des plafonds, peut toujours être raccourci.
     */
    private boolean withinCaps(Player p, State before, State after) {
        int max = ItemText.MAX_LORE_LINES;
        if (after.lore().size() > before.lore().size() && after.lore().size() > max) {
            msg.send(p, "<red>" + max + " lignes de description au maximum.");
            return false;
        }
        int weightMax = settings.get().weightMax();
        int w = after.weight();
        if (w > weightMax && w > before.weight()) {
            msg.send(p, "<red>Texte trop chargé <gray>(poids " + w + "/" + weightMax + ")<red> : utilise moins de "
                    + "dégradés ou de lignes. <dark_gray>Un dégradé enregistre une couleur par lettre.");
            return false;
        }
        return true;
    }

    private static Component lineText(String raw) {
        return raw == null || raw.isBlank() ? Component.empty() : ItemText.parse(raw);
    }

    private State missingLine(Player p, int index) {
        msg.send(p, "<red>La ligne " + (index + 1) + " n'existe pas (ou plus).");
        return null;
    }
}
