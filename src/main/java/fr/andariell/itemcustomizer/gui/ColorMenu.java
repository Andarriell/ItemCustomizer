package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.edit.Values;
import fr.andariell.itemcustomizer.text.Msg;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.DyedItemColor;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import org.bukkit.Color;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Choix d'une couleur sans le chat : palette (les 16 teintures de Minecraft et quelques couleurs en plus), réglage
 * fin rouge/vert/bleu, et code hexadécimal dans le chat pour qui l'a déjà (copié d'un site).
 */
final class ColorMenu implements Menu {

    record Swatch(String name, Color color) {
    }

    static final List<Swatch> PALETTE = List.of(
            new Swatch("Blanc", DyeColor.WHITE.getColor()),
            new Swatch("Gris clair", DyeColor.LIGHT_GRAY.getColor()),
            new Swatch("Gris", DyeColor.GRAY.getColor()),
            new Swatch("Noir", DyeColor.BLACK.getColor()),
            new Swatch("Marron", DyeColor.BROWN.getColor()),
            new Swatch("Rouge", DyeColor.RED.getColor()),
            new Swatch("Orange", DyeColor.ORANGE.getColor()),
            new Swatch("Jaune", DyeColor.YELLOW.getColor()),
            new Swatch("Vert clair", DyeColor.LIME.getColor()),
            new Swatch("Vert", DyeColor.GREEN.getColor()),
            new Swatch("Cyan", DyeColor.CYAN.getColor()),
            new Swatch("Bleu clair", DyeColor.LIGHT_BLUE.getColor()),
            new Swatch("Bleu", DyeColor.BLUE.getColor()),
            new Swatch("Violet", DyeColor.PURPLE.getColor()),
            new Swatch("Magenta", DyeColor.MAGENTA.getColor()),
            new Swatch("Rose", DyeColor.PINK.getColor()),
            new Swatch("Or", Color.fromRGB(0xFFD700)),
            new Swatch("Cramoisi", Color.fromRGB(0xDC143C)),
            new Swatch("Bordeaux", Color.fromRGB(0x800020)),
            new Swatch("Corail", Color.fromRGB(0xFF7F50)),
            new Swatch("Menthe", Color.fromRGB(0x98FF98)),
            new Swatch("Émeraude", Color.fromRGB(0x50C878)),
            new Swatch("Turquoise", Color.fromRGB(0x40E0D0)),
            new Swatch("Bleu nuit", Color.fromRGB(0x191970)),
            new Swatch("Lavande", Color.fromRGB(0xB57EDC)),
            new Swatch("Rose vif", Color.fromRGB(0xFF1493)),
            new Swatch("Argent", Color.fromRGB(0xC0C0C0)));

    private static final int SIZE = 45, FINE = 29, CURRENT = 31, CHAT = 33, BACK = 36, RESET = 40, CLOSE = 44;

    private final Player player;
    private final Color current;
    private final boolean resettable;
    private final Consumer<Color> onPick;
    private final Runnable onFine, onChat, onBack;
    private final MenuLook look;
    private final Inventory inv;

    /**
     * {@code onPick} reçoit la couleur choisie, ou null pour « par défaut » (proposé si {@code resettable}).
     * {@code onFine} : réglage rouge/vert/bleu ; {@code onChat} : saisie du code dans le chat.
     */
    ColorMenu(Player player, String title, Color current, boolean resettable,
              Consumer<Color> onPick, Runnable onFine, Runnable onChat, Runnable onBack) {
        this.player = player;
        this.current = current;
        this.resettable = resettable;
        this.onPick = onPick;
        this.onFine = onFine;
        this.onChat = onChat;
        this.onBack = onBack;
        this.look = MenuLook.of(player);
        this.inv = look.inventory(this, SIZE, Msg.parse(title));
    }

    /** Armure en cuir teinte : l'aperçu le plus fidèle d'une couleur dans un menu. */
    static ItemStack swatch(Color color, String name, List<String> lore) {
        ItemStack it = Icons.of(Material.LEATHER_CHESTPLATE, name, lore);
        it.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(color));
        // Sans la ligne « Teint » ni les points d'armure : l'icône ne montre que la couleur.
        it.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay()
                .addHiddenComponents(DataComponentTypes.DYED_COLOR, DataComponentTypes.ATTRIBUTE_MODIFIERS).build());
        return it;
    }

    void open() {
        render();
        player.openInventory(inv);
    }

    private void render() {
        for (int i = 0; i < SIZE; i++) inv.setItem(i, look.filler());
        for (int i = 0; i < PALETTE.size(); i++) {
            Swatch s = PALETTE.get(i);
            boolean chosen = s.color().equals(current);
            String hex = Values.hex(s.color());
            inv.setItem(i, Icons.glow(swatch(s.color(), "<" + hex + "><bold>" + s.name(), List.of("<dark_gray>" + hex, "",
                    chosen ? "<green>Couleur actuelle" : "<yellow>Clic : choisir")), chosen));
        }
        inv.setItem(FINE, Icons.of(Material.BRUSH, "<white><bold>Réglage fin",
                "<gray>Rouge, vert et bleu au point près,", "<gray>avec un aperçu.", "", "<yellow>Clic : régler"));
        List<String> now = new ArrayList<>();
        now.add(current == null ? "<dark_gray>aucune" : "<" + Values.hex(current) + ">■ <white>" + Values.hex(current));
        inv.setItem(CURRENT, current == null ? Icons.of(Material.GLASS, "<white><bold>Couleur actuelle", now)
                : swatch(current, "<white><bold>Couleur actuelle", now));
        inv.setItem(CHAT, Icons.of(Material.NAME_TAG, "<white><bold>Code couleur",
                "<gray>Pour coller un code déjà connu,", "<gray>ex. <white>#ff8800</white>.", "",
                "<yellow>Clic : écrire dans le chat"));
        inv.setItem(BACK, Icons.of(Material.ARROW, "<yellow>« Retour"));
        if (resettable && current != null) {
            inv.setItem(RESET, Icons.of(Material.BUCKET, "<white><bold>Par défaut", "<gray>Retire la couleur.", "",
                    "<yellow>Clic : retirer"));
        }
        inv.setItem(CLOSE, Icons.of(Material.BARRIER, "<red>Fermer"));
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inv;
    }

    @Override
    public void onClick(int slot, ClickType click) {
        if (slot < PALETTE.size()) {
            onPick.accept(PALETTE.get(slot).color());
            return;
        }
        switch (slot) {
            case FINE -> onFine.run();
            case CHAT -> onChat.run();
            case BACK -> onBack.run();
            case RESET -> {
                if (resettable && current != null) onPick.accept(null);
            }
            case CLOSE -> player.closeInventory();
            default -> {
            }
        }
    }
}
