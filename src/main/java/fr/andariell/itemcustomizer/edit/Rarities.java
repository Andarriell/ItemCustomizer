package fr.andariell.itemcustomizer.edit;

import fr.andariell.itemcustomizer.text.ItemText;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemRarity;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Charte de rareté du serveur (raretes.yml) : chaque palier ajoute à l'item une ligne d'en-tête et de pied dans la
 * description, et sa brillance. Il ne touche pas au nom : ses couleurs sont seulement proposées dans « Style du nom ».
 * Changer de palier retire proprement les lignes de l'ancien, à condition qu'elles n'aient pas été modifiées à la main
 * depuis.
 * <p>
 * Le fichier appartient au serveur dès qu'il l'a modifié : il n'est alors plus jamais écrasé (une clé supprimée par
 * l'admin ne revient pas, contrairement aux valeurs par défaut de config.yml).
 */
public final class Rarities {

    /** Palier appliqué à l'item (identifiant). */
    static final NamespacedKey TIER = NamespacedKey.fromString("itemcustomizer:rarete");
    /** Texte brut des lignes ajoutées en haut et en bas, pour les reconnaître au prochain changement. */
    static final NamespacedKey TOP = NamespacedKey.fromString("itemcustomizer:rarete_haut");
    static final NamespacedKey BOTTOM = NamespacedKey.fromString("itemcustomizer:rarete_bas");

    public static final int MAX_TIERS = 14;
    private static final Pattern ID = Pattern.compile("[a-z0-9_-]{1,32}");
    private static final int MAX_STYLE = 128, MAX_LINE = 256;
    /**
     * Empreintes (SHA-256, fins de ligne « \n ») des chartes déjà livrées, dans l'ordre. La dernière est celle de la
     * 0.28.0 : y ajouter la charte en place avant de la changer, sinon les serveurs qui l'ont telle quelle la gardent.
     */
    private static final Set<String> OLD_DEFAULTS = Set.of(
            "1dc93a33d28360846528990f452c5a4955176535def092869619ac0fa5341f6c",
            "b371bd11a802d2750f271728d1604a0619440d33666486d6df2e4a847b67890f",
            "66dc74393904bce79ed4c396de3022279add1b3a1c76139c1d34117a69a40916",
            "a1b72336f0571e44a5e7e591b98f2aa61bd6c28c62c073da4df565631a0efbba",
            "7396e8ec00d7045e739344dfd90b6034d20aa6ead2c967b58572196b4133ffef");

    /**
     * @param style  balises ouvrantes à placer devant le nom (ex. {@code <gradient:gold:yellow>}), seulement si le
     *               joueur le demande ("" : aucune)
     * @param header ligne ajoutée en haut de la description ("" : aucune)
     * @param footer ligne ajoutée en bas, précédée d'une ligne vide si la description n'est pas vide ("" : aucune)
     * @param glint  brillance forcée ; null : inchangée
     * @param rarity rareté Minecraft donnée au nom si {@code style} ne contient aucune couleur ; null : aucune
     */
    public record Tier(String id, String name, String style, String header, String footer, Boolean glint,
                       ItemRarity rarity) {

        /** Ce palier a-t-il des couleurs à proposer pour le nom ? */
        public boolean colorsName() {
            return !style.isEmpty() || rarity != null;
        }
    }

    private Rarities() {
    }

    /** Lit raretes.yml ; un palier invalide est ignoré avec un avertissement, un fichier illisible donne une charte vide. */
    public static List<Tier> load(File file, Logger log) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (Exception e) {
            log.warning(file.getName() + " illisible, aucune rareté proposée : " + e.getMessage());
            return List.of();
        }
        ConfigurationSection root = yaml.getConfigurationSection("raretes");
        if (root == null) return List.of();
        List<Tier> out = new ArrayList<>();
        for (String id : root.getKeys(false)) {
            ConfigurationSection c = root.getConfigurationSection(id);
            if (c == null || !ID.matcher(id).matches()) {
                log.warning(file.getName() + " : palier « " + id + " » ignoré (identifiant a-z 0-9 _ - attendu).");
                continue;
            }
            if (out.size() >= MAX_TIERS) {
                log.warning(file.getName() + " : " + MAX_TIERS + " paliers au plus, les suivants sont ignorés.");
                break;
            }
            String style = c.getString("style-nom", "");
            String header = c.getString("entete", "");
            String footer = c.getString("pied", "");
            if (style.length() > MAX_STYLE || header.length() > MAX_LINE || footer.length() > MAX_LINE) {
                log.warning(file.getName() + " : palier « " + id + " » ignoré (texte trop long).");
                continue;
            }
            ItemRarity rarity = null;
            String r = c.getString("rarete");
            if (r != null && !r.isBlank()) {
                try {
                    rarity = ItemRarity.valueOf(r.strip().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException e) {
                    log.warning(file.getName() + " : rareté « " + r + " » inconnue pour « " + id
                            + " » (common, uncommon, rare ou epic), ignorée.");
                }
            }
            Boolean glint = c.isBoolean("brillance") ? c.getBoolean("brillance") : null;
            out.add(new Tier(id, c.getString("nom", id), style, header, footer, glint, rarity));
        }
        return List.copyOf(out);
    }

    /** Le palier {@code id} de la charte, ou null (aucun palier, ou retiré de la charte depuis). */
    public static Tier find(List<Tier> charter, String id) {
        for (Tier t : charter) if (t.id().equals(id)) return t;
        return null;
    }

    /** Ce texte peut-il être l'identifiant d'un palier ? */
    public static boolean isId(String text) {
        return ID.matcher(text).matches();
    }

    /** Ce fichier est-il la charte livrée par une ancienne version, jamais modifiée ? Il peut alors être remplacé. */
    public static boolean isOldDefault(File file) {
        try {
            byte[] text = Files.readString(file.toPath()).replace("\r\n", "\n").getBytes(StandardCharsets.UTF_8);
            return OLD_DEFAULTS.contains(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text)));
        } catch (IOException | NoSuchAlgorithmException e) {
            return false; // dans le doute, on n'y touche pas ; load expliquera pourquoi il ne se lit pas
        }
    }

    /** Texte brut d'une ligne en MiniMessage, tel qu'il apparaîtra dans l'item (pour comparer). */
    static String plain(String source) {
        return source.isEmpty() ? "" : ItemText.plain(ItemText.parse(source));
    }

    /**
     * Place des lignes du palier dans une description.
     *
     * @param added leurs numéros, ligne vide de séparation comprise
     * @param start début de la description propre à l'item : après l'en-tête, s'il est bien en haut
     * @param end   fin de la description propre à l'item : avant le pied, s'il est bien en bas
     */
    public record Layout(BitSet added, int start, int end) {
    }

    /**
     * Retrouve dans {@code lore} les lignes ajoutées par le palier ({@code top}, {@code bottom} : leur texte brut au
     * moment de l'ajout), même si d'autres lignes ont été mises au-dessus ou au-dessous depuis. Une ligne modifiée à
     * la main n'est plus reconnue : elle appartient à l'item.
     */
    static Layout layout(List<String> lore, List<String> top, List<String> bottom) {
        BitSet added = new BitSet();
        for (String line : top) {
            int i = line.isEmpty() ? -1 : lore.indexOf(line);
            if (i >= 0) added.set(i);
        }
        int start = added.get(0) ? 1 : 0;
        int foot = bottom.isEmpty() || bottom.getLast().isEmpty() ? -1 : lore.lastIndexOf(bottom.getLast());
        if (foot >= 0 && !added.get(foot)) {
            added.set(foot);
            if (bottom.size() > 1 && foot > start && lore.get(foot - 1).isEmpty()) added.set(foot - 1);
        }
        int end = lore.size();
        while (end > start && added.get(end - 1)) end--;
        return new Layout(added, start, end);
    }
}
