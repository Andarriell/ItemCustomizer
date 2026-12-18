package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.Perms;
import fr.andariell.itemcustomizer.text.Msg;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongFunction;

/**
 * Réglage de valeurs sans le chat : une rangée par valeur, avec des boutons « − » et « + » (trois pas au plus, ×10
 * avec Maj), puis « Valider ». Tant qu'on n'a pas validé, rien n'est écrit : l'action finale revérifie la permission
 * et l'item comme toute autre modification.
 * <p>
 * Les valeurs sont des entiers dans l'unité qui convient (ticks, centièmes...) : pas d'erreur d'arrondi en
 * additionnant des pas décimaux, et l'affichage passe par le {@code format} de chaque valeur.
 */
final class ValueMenu implements Menu {

    private static final int MAX_FIELDS = 4, HEADER = 4;

    /** Une valeur réglable. Se construit avec {@link #field}, puis {@link #special} et {@link #value}. */
    static final class Field {
        private final String label;
        private final Material icon;
        private final long min, max;
        private final long[] steps;
        private final LongFunction<String> format;
        private Long special;
        private String specialLabel;
        private Material specialIcon;
        private long value, initial, lastRegular;

        private Field(String label, Material icon, long min, long max, LongFunction<String> format, long[] steps) {
            if (min > max || steps.length == 0 || steps.length > 3) throw new IllegalArgumentException("champ invalide");
            for (long s : steps) if (s <= 0) throw new IllegalArgumentException("pas invalide");
            this.label = label;
            this.icon = icon;
            this.min = min;
            this.max = max;
            this.format = format;
            this.steps = steps.clone();
            this.value = this.initial = this.lastRegular = min;
        }

        /**
         * Valeur particulière proposée par un bouton en bout de rangée, en général hors bornes (-1 = infini, 0 =
         * illimité...). {@code fallback} : valeur reprise quand on la quitte, si aucune autre n'a été choisie.
         */
        Field special(long value, String label, Material icon, long fallback) {
            this.special = value;
            this.specialLabel = label;
            this.specialIcon = icon;
            this.lastRegular = Math.clamp(fallback, min, max);
            return this;
        }

        /** Valeur de départ : ramenée dans les bornes, sauf si c'est la valeur particulière. */
        Field value(long v) {
            value = isSpecial(v) ? v : Math.clamp(v, min, max);
            if (!isSpecial(value)) lastRegular = value;
            initial = value;
            return this;
        }

        private boolean isSpecial(long v) {
            return special != null && special == v;
        }

        private String show(long v) {
            return isSpecial(v) ? specialLabel : format.apply(v);
        }

        long current() {
            return value;
        }

        void step(long delta) {
            long base = isSpecial(value) ? lastRegular : value;
            long next;
            if (delta > 0 && base == min && Math.floorMod(min, delta) != 0) {
                // Depuis le minimum, on retombe sur les multiples du pas (1 s, 2 s...) au lieu de 1,05 s, 2,05 s.
                next = Math.floorDiv(min, delta) * delta + delta;
            } else {
                next = base + delta;
            }
            value = Math.clamp(next, min, max);
            lastRegular = value;
        }

        void toggleSpecial() {
            value = isSpecial(value) ? lastRegular : special;
        }
    }

    static Field field(String label, Material icon, long min, long max, LongFunction<String> format, long... steps) {
        return new Field(label, icon, min, max, format, steps);
    }

    private final Player player;
    private final List<Field> fields;
    private final Function<long[], ItemStack> header;
    private final Consumer<long[]> onHeaderClick;
    private final Consumer<long[]> onConfirm;
    private final Runnable onBack;
    private final MenuLook look;
    private final Inventory inv;
    private final int size;

    /**
     * {@code header} : icône du haut, recalculée à chaque changement (aperçu d'une couleur...) ; null = aucune.
     * {@code onHeaderClick} : clic sur cette icône (écouter un son...) ; null = rien. {@code onConfirm} reçoit les
     * valeurs dans l'ordre des champs : s'il n'ouvre pas d'autre menu (valeur refusée), celui-ci reste ouvert.
     */
    ValueMenu(Player player, String title, List<Field> fields, Function<long[], ItemStack> header,
              Consumer<long[]> onHeaderClick, Consumer<long[]> onConfirm, Runnable onBack) {
        if (fields.isEmpty() || fields.size() > MAX_FIELDS) throw new IllegalArgumentException("1 à 4 champs");
        this.player = player;
        this.fields = List.copyOf(fields);
        this.header = header;
        this.onHeaderClick = onHeaderClick;
        this.onConfirm = onConfirm;
        this.onBack = onBack;
        this.size = 9 * (fields.size() + 2);
        this.look = MenuLook.of(player);
        this.inv = look.inventory(this, size, Msg.parse(title));
    }

    void open() {
        render();
        player.openInventory(inv);
    }

    long[] values() {
        long[] v = new long[fields.size()];
        for (int i = 0; i < v.length; i++) v[i] = fields.get(i).value;
        return v;
    }

    /** Sert aussi à donner un item de la bibliothèque ; ce qui en est fait revérifie sa propre permission. */
    @Override
    public String permission() {
        return Perms.ANIMATEUR;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inv;
    }

    // Disposition d'une rangée : [ ][−3][−2][−1][valeur][+1][+2][+3][particulière], le plus petit pas au centre.
    private static int minusSlot(int row, int stepIndex) {
        return row * 9 + 3 - stepIndex;
    }

    private static int plusSlot(int row, int stepIndex) {
        return row * 9 + 5 + stepIndex;
    }

    private int lastRow() {
        return size / 9 - 1;
    }

    private void render() {
        for (int i = 0; i < size; i++) inv.setItem(i, look.filler());
        long[] values = values();
        if (header != null) inv.setItem(HEADER, header.apply(values));

        for (int i = 0; i < fields.size(); i++) {
            Field f = fields.get(i);
            int row = i + 1;
            for (int s = 0; s < f.steps.length; s++) {
                long step = f.steps[s];
                inv.setItem(minusSlot(row, s), Icons.of(Material.RED_STAINED_GLASS_PANE, "<red><bold>− " + f.format.apply(step),
                        "<gray>Maj + clic : <red>− " + f.format.apply(step * 10)));
                inv.setItem(plusSlot(row, s), Icons.of(Material.LIME_STAINED_GLASS_PANE, "<green><bold>+ " + f.format.apply(step),
                        "<gray>Maj + clic : <green>+ " + f.format.apply(step * 10)));
            }
            List<String> lore = new ArrayList<>();
            lore.add("<yellow>" + f.show(f.value));
            lore.add("<dark_gray>De " + f.format.apply(f.min) + " à " + f.format.apply(f.max)
                    + (f.special != null ? ", ou " + f.specialLabel.toLowerCase(java.util.Locale.ROOT) : ""));
            if (f.value != f.initial) {
                lore.add("");
                lore.add("<gray>Avant : " + f.show(f.initial));
                lore.add("<yellow>Clic <gray>: revenir à cette valeur");
            }
            inv.setItem(row * 9 + 4, Icons.of(f.icon, "<white><bold>" + f.label, lore));
            if (f.special != null) {
                boolean on = f.isSpecial(f.value);
                inv.setItem(row * 9 + 8, Icons.glow(Icons.of(f.specialIcon, "<white><bold>" + f.specialLabel,
                        on ? "<green>Choisi" : "", on ? "<yellow>Clic <gray>: reprendre une valeur" : "<yellow>Clic <gray>: choisir"), on));
            }
        }

        int base = lastRow() * 9;
        inv.setItem(base, Icons.of(Material.ARROW, "<yellow>« Retour", "<dark_gray>Sans rien changer."));
        List<String> summary = new ArrayList<>();
        for (Field f : fields) summary.add("<gray>" + f.label + " : <white>" + f.show(f.value));
        summary.add("");
        summary.add("<yellow>Clic : appliquer");
        inv.setItem(base + 4, Icons.of(Material.LIME_CONCRETE, "<green><bold>Valider", summary));
        inv.setItem(base + 8, Icons.of(Material.BARRIER, "<red>Fermer"));
    }

    @Override
    public void onClick(int slot, ClickType click) {
        int row = slot / 9, col = slot % 9, base = lastRow() * 9;
        if (slot == HEADER && onHeaderClick != null) {
            onHeaderClick.accept(values());
            return;
        }
        if (slot == base) {
            onBack.run();
            return;
        }
        if (slot == base + 4) {
            onConfirm.accept(values());
            return;
        }
        if (slot == base + 8) {
            player.closeInventory();
            return;
        }
        if (row < 1 || row > fields.size()) return;
        Field f = fields.get(row - 1);
        long factor = click.isShiftClick() ? 10 : 1;
        if (col >= 1 && col <= 3 && 3 - col < f.steps.length) {
            f.step(-f.steps[3 - col] * factor);
        } else if (col >= 5 && col <= 7 && col - 5 < f.steps.length) {
            f.step(f.steps[col - 5] * factor);
        } else if (col == 4) {
            f.value = f.initial;
            if (!f.isSpecial(f.value)) f.lastRegular = f.value;
        } else if (col == 8 && f.special != null) {
            f.toggleSpecial();
        } else {
            return;
        }
        render();
    }
}
