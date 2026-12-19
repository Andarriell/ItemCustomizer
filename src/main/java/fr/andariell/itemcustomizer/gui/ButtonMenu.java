package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.Perms;
import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.edit.Values;
import fr.andariell.itemcustomizer.text.Msg;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Base des menus d'édition : boutons « Retour » et « Fermer » en bas, boutons recalculés à chaque affichage à partir
 * de ce qui est réellement édité (jamais d'un état gardé dans le menu), questions dans une fenêtre et réglages de valeurs
 * qui reviennent ici.
 */
abstract class ButtonMenu implements Menu {

    static final int SIZE = 54, PREVIEW = 4, BACK = 45, CLOSE = 53;

    protected final ItemCustomizerPlugin plugin;
    protected final Player player;
    private final MenuLook look;
    private final Inventory inv;
    private final Map<Integer, Consumer<ClickType>> buttons = new HashMap<>();

    protected ButtonMenu(ItemCustomizerPlugin plugin, Player player, String title) {
        this.plugin = plugin;
        this.player = player;
        this.look = MenuLook.of(player);
        this.inv = look.inventory(this, SIZE, Msg.parse(title));
    }

    /** Place les boutons du menu avec {@link #button}. */
    protected abstract void draw();

    /** Ce que le menu édite existe-t-il toujours ? Revérifié avant chaque affichage et après chaque saisie. */
    protected abstract boolean available();

    /** Dit au joueur que ce qu'il éditait n'est plus là. */
    protected abstract void explainGone();

    /** Icône du haut, une copie (null : aucune). */
    protected abstract ItemStack preview();

    /** Ce que fait « Retour » (null : pas de bouton). */
    protected abstract Runnable onBack();

    @Override
    public final @NotNull Inventory getInventory() {
        return inv;
    }

    protected final void button(int slot, ItemStack icon, Consumer<ClickType> action) {
        inv.setItem(slot, icon);
        if (action != null) buttons.put(slot, action);
        else buttons.remove(slot);
    }

    /** Case « Item en cours » ({@link ResumeButton}), s'il y a un item à reprendre. */
    protected final void resumeButton() {
        ItemStack icon = ResumeButton.icon(plugin, player);
        if (icon != null) button(ResumeButton.SLOT, icon, c -> ResumeButton.open(plugin, player));
    }

    public final void open() {
        if (!available()) {
            explainGone();
            return;
        }
        render();
        player.openInventory(inv);
    }

    /** Après une modification : redessine, ou ferme si ce qui est édité n'est plus là (message déjà envoyé). */
    protected final void refresh() {
        if (available()) {
            render();
        } else if (isOpen()) {
            player.closeInventory();
        }
    }

    private boolean isOpen() {
        return player.getOpenInventory().getTopInventory().getHolder(false) == this;
    }

    private void render() {
        buttons.clear();
        for (int i = 0; i < SIZE; i++) inv.setItem(i, look.filler());
        ItemStack preview = preview();
        if (preview != null) inv.setItem(PREVIEW, preview);
        Runnable back = onBack();
        if (back != null) button(BACK, Icons.of(Material.ARROW, "<yellow>« Retour"), c -> back.run());
        button(CLOSE, Icons.of(Material.BARRIER, "<red>Fermer"), c -> player.closeInventory());
        draw();
    }

    @Override
    public final void onClick(int slot, ClickType click) {
        Consumer<ClickType> action = buttons.get(slot);
        if (action != null) action.accept(click);
    }

    /**
     * Demande un texte dans une fenêtre (le menu se ferme), l'applique puis rouvre ce menu. {@code apply} renvoie true si
     * c'est accepté ; sinon la fenêtre revient avec le message qu'il a envoyé. La permission et l'existence sont
     * revérifiées en appliquant.
     */
    protected final void ask(Question question, Predicate<String> apply) {
        ask(question, apply, this::open);
    }

    /** {@code then} : suite après la réponse ou « Annuler » (par défaut, rouvrir ce menu). */
    protected final void ask(Question question, Predicate<String> apply, Runnable then) {
        ask(question, apply, then, List.of());
    }

    /** {@code more} : boutons qui enregistrent aussi la réponse, mais mènent ailleurs. */
    protected final void ask(Question question, Predicate<String> apply, Runnable then, List<AskDialog.Go> more) {
        AskDialog.open(plugin, player, question, apply, () -> available() && player.hasPermission(Perms.STAFF), then, () -> {
            if (!available()) explainGone();
        }, more);
    }

    /**
     * Règle des valeurs dans un menu (voir {@link ValueMenu}), puis {@code apply} les applique et renvoie true si
     * c'est accepté : ce menu est alors rouvert. Sinon le réglage reste ouvert pour corriger (le message a expliqué
     * pourquoi), ou se ferme si ce qui est édité n'est plus là.
     */
    protected final void adjust(String title, List<ValueMenu.Field> fields, Predicate<long[]> apply) {
        adjust(title, fields, null, null, apply);
    }

    /** {@code header} : icône du haut ; null = {@link #preview}. {@code onHeaderClick} : clic dessus, ou null. */
    protected final void adjust(String title, List<ValueMenu.Field> fields, Function<long[], ItemStack> header,
                                Consumer<long[]> onHeaderClick, Predicate<long[]> apply) {
        adjust(title, fields, header, onHeaderClick, apply, this::open);
    }

    /** {@code onBack} : bouton « Retour » du réglage (par défaut, ce menu). */
    protected final void adjust(String title, List<ValueMenu.Field> fields, Function<long[], ItemStack> header,
                                Consumer<long[]> onHeaderClick, Predicate<long[]> apply, Runnable onBack) {
        if (!available()) {
            explainGone();
            return;
        }
        ItemStack preview = preview();
        new ValueMenu(player, title, fields, header != null ? header : v -> preview, onHeaderClick,
                values -> {
                    if (apply.test(values)) open();
                    else if (!available()) player.closeInventory();
                }, onBack).open();
    }

    /**
     * Choisit une couleur (palette, réglage fin ou code écrit) puis {@code apply} l'applique et renvoie true si
     * c'est accepté ; null = « par défaut », proposé si {@code resettable}.
     */
    protected final void pickColor(String title, Color current, boolean resettable, Predicate<Color> apply) {
        new ColorMenu(player, title, current, resettable, color -> {
            if (apply.test(color)) open();
            else if (!available()) player.closeInventory();
        }, () -> {
            Color start = current != null ? current : Color.WHITE;
            adjust(title, List.of(
                            ValueMenu.field("Rouge", Material.RED_DYE, 0, 255, String::valueOf, 1, 16, 64).value(start.getRed()),
                            ValueMenu.field("Vert", Material.LIME_DYE, 0, 255, String::valueOf, 1, 16, 64).value(start.getGreen()),
                            ValueMenu.field("Bleu", Material.BLUE_DYE, 0, 255, String::valueOf, 1, 16, 64).value(start.getBlue())),
                    v -> {
                        Color c = Color.fromRGB((int) v[0], (int) v[1], (int) v[2]);
                        return ColorMenu.swatch(c, "<" + Values.hex(c) + "><bold>Aperçu", List.of("<white>" + Values.hex(c)));
                    }, null,
                    v -> apply.test(Color.fromRGB((int) v[0], (int) v[1], (int) v[2])),
                    () -> pickColor(title, current, resettable, apply));
        }, () -> ask(Question.word("Code de la couleur", "Couleur", current == null ? null : Values.hex(current),
                "<yellow>Par exemple <white>#ff8800</white> ou <white>255 136 0</white>."), text -> {
                    Color chosen = Values.color(text);
                    return chosen == null ? invalid("une couleur #rrggbb ou trois nombres de 0 à 255") : apply.test(chosen);
                }), this::open).open();
    }

    /** Dit pourquoi une réponse est refusée ; {@link #ask} le montre dans la fenêtre. */
    protected final boolean invalid(String what) {
        plugin.msg().send(player, "<red>Valeur invalide : <gray>" + what);
        return false;
    }
}
