package fr.andariell.itemcustomizer;

import fr.andariell.itemcustomizer.action.AllowedCommands;
import fr.andariell.itemcustomizer.edit.Rarities;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.configuration.file.FileConfiguration;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Réglages de config.yml, lus à un seul endroit et bornés : une valeur absurde est ramenée dans les limites avec un
 * avertissement en console, au lieu de casser le plugin ou d'autoriser des items démesurés.
 */
public record Settings(String prefix, int weightMax,
                       DateTimeFormatter dateFormat, Set<String> ignoredOrigins, AllowedCommands commands,
                       boolean brewing, Pack pack) {

    /**
     * Pack de ressources proposé aux joueurs.
     *
     * @param required    qui le refuse ne peut pas entrer
     * @param menus       contient le décor des menus du plugin
     * @param titleColor  couleur des titres écrits sur ce décor
     * @param frames      paliers de rareté (et ajouts) dont il contient le cadre d'infobulle
     * @param combined    contient aussi le cadre de chaque palier avec chaque ajout
     * @param frameWidths largeurs dessinées pour ces cadres, dans l'ordre ; vide : un cadre par palier
     * @param menuFrames  largeurs dessinées pour le cadre d'infobulle des boutons de menu ; vide : il n'en a pas
     * @param centered    contient la police qui met le nom au centre de ces cadres, un peu plus bas
     * @param indent      sans centered, pixels laissés devant chaque ligne de ces infobulles
     * @param effects     contient une icône par effet de potion
     * @param items       contient des textures d'objets, reconnus à leur identifiant de bibliothèque
     */
    public record Pack(URI url, String sha1, boolean required, boolean menus, TextColor titleColor, Set<String> frames,
                       boolean combined, List<Integer> frameWidths, List<Integer> menuFrames, boolean centered, int indent,
                       boolean effects, boolean items) {

        /** Même fichier, même identifiant : le jeu ne le recharge pas s'il l'a déjà. */
        public UUID id() {
            return UUID.nameUUIDFromBytes(("itemcustomizer:pack:" + sha1).getBytes(StandardCharsets.UTF_8));
        }

        /** Contient-il ce que voient tous les joueurs (leurs objets), et pas seulement des menus du plugin ? */
        public boolean forEveryone() {
            return items || !frames.isEmpty();
        }
    }

    /** Format de {date} dans les items donnés, si celui de config.yml est invalide. */
    public static final String DEFAULT_DATE = "dd/MM/yyyy";
    public static final String BREWING = "brassage";
    /** Espace de noms de clé tel que Minecraft l'accepte. */
    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9._-]{1,64}");
    /** Entrées de origines.ignorer gardées au plus (une liste démesurée ne sert à rien). */
    private static final int MAX_IGNORED = 64;
    /** Plus large que l'écran le plus grand : inutile au-delà. */
    private static final int MAX_FRAME = 1000;
    /** Titres des menus décorés : beige clair, pour un bandeau sombre. */
    static final TextColor DEFAULT_TITLE = TextColor.color(0xF3E2C0);
    private static final Pattern SHA1 = Pattern.compile("[0-9a-f]{40}");

    public static Settings load(FileConfiguration c, Logger log) {
        return new Settings(
                c.getString("prefixe", ""),
                clamp(c, "limites.poids-max", 12000, 1000, 100_000, log),
                dateFormat(c.getString("dons.format-date", DEFAULT_DATE), log),
                namespaces(c.getStringList("origines.ignorer"), log),
                AllowedCommands.of(commands(c, log), log),
                brewing(c, log),
                pack(c, log));
    }

    /** Pack de ressources ; null (tout reste ordinaire) sans adresse, ou si l'adresse ou l'empreinte ne va pas. */
    private static Pack pack(FileConfiguration c, Logger log) {
        String address = c.getString("pack.adresse", "").strip();
        if (address.isEmpty()) {
            if (!c.getString("decor.adresse", "").isBlank()) {
                log.warning("config.yml : la partie « decor » s'appelle maintenant « pack ». Y recopier adresse et sha1, puis mettre "
                        + "menus: true.");
            }
            return null;
        }
        URI url = webAddress(address);
        if (url == null) {
            log.warning("pack.adresse = \"" + address + "\" : il faut une adresse complète en https:// ou http://. Aucun pack "
                    + "proposé en attendant.");
            return null;
        }
        String sha1 = c.getString("pack.sha1", "").strip().toLowerCase(Locale.ROOT);
        if (!SHA1.matcher(sha1).matches()) {
            log.warning("pack.sha1 : il faut l'empreinte SHA-1 du pack, 40 chiffres et lettres de a à f entre guillemets. Aucun pack "
                    + "proposé en attendant.");
            return null;
        }
        List<Integer> widths = frameWidths(c, "pack.largeurs", log), menuFrames = frameWidths(c, "pack.infobulle-menus", log);
        boolean centered = c.getBoolean("pack.titre-centre");
        if (centered && widths.isEmpty() && menuFrames.isEmpty()) {
            log.warning("pack.titre-centre : il faut aussi pack.largeurs, pour savoir où est le milieu. Ignoré en attendant.");
            centered = false;
        }
        return new Pack(url, sha1, c.getBoolean("pack.obligatoire"), c.getBoolean("pack.menus"), titleColor(c, log), frames(c, log),
                c.getBoolean("pack.infobulles-combinees"), widths, menuFrames, centered, clamp(c, "pack.retrait", 8, 0, 40, log), c.getBoolean("pack.effets"), c.getBoolean("pack.objets"));
    }

    /** pack.couleur-titre : « #RRGGBB » ; sans guillemets, YAML prend le # pour un commentaire et la valeur est vide. */
    private static TextColor titleColor(FileConfiguration c, Logger log) {
        String raw = c.getString("pack.couleur-titre", "").strip();
        TextColor color = raw.length() == 7 ? TextColor.fromHexString(raw) : null;
        if (color != null) return color;
        if (c.isSet("pack.couleur-titre")) {
            log.warning("pack.couleur-titre = \"" + raw + "\" : il faut une couleur entre guillemets, comme \""
                    + DEFAULT_TITLE.asHexString() + "\". Beige clair en attendant.");
        }
        return DEFAULT_TITLE;
    }

    /** pack.infobulles : identifiants de paliers ; un identifiant invalide est signalé puis ignoré. */
    private static Set<String> frames(FileConfiguration c, Logger log) {
        Set<String> out = new TreeSet<>();
        for (String raw : c.getStringList("pack.infobulles")) {
            String id = raw.strip();
            if (Rarities.isId(id)) out.add(id);
            else log.warning("pack.infobulles : « " + raw + " » n'est pas un identifiant de palier (a-z 0-9 _ -), ignoré.");
        }
        return Set.copyOf(out);
    }

    private static List<Integer> frameWidths(FileConfiguration c, String path, Logger log) {
        Set<Integer> out = new TreeSet<>();
        for (Object raw : c.getList(path, List.of())) {
            if (raw instanceof Integer w && w >= 1 && w <= MAX_FRAME) out.add(w);
            else log.warning(path + " : « " + raw + " » ignoré, il faut un nombre entier de 1 à " + MAX_FRAME + ".");
        }
        return List.copyOf(out);
    }

    private static URI webAddress(String address) {
        try {
            URI url = new URI(address);
            boolean web = "https".equalsIgnoreCase(url.getScheme()) || "http".equalsIgnoreCase(url.getScheme());
            return web && url.getHost() != null ? url : null;
        } catch (URISyntaxException e) {
            return null;
        }
    }

    /**
     * « brassage: true » allume l'éditeur de recettes, les ingrédients et les indices. Éteint d'origine, et absent exprès
     * du config.yml livré : c'est fait pour le serveur d'origine du plugin, pas pour la version partagée. Les boissons et
     * les items des autres plugins n'en dépendent pas.
     */
    private static boolean brewing(FileConfiguration c, Logger log) {
        if (c.contains(BREWING) && !c.isBoolean(BREWING)) {
            log.warning(BREWING + " = " + c.get(BREWING) + " : écrire true ou false. Éteint en attendant.");
        }
        return c.getBoolean(BREWING, false);
    }

    /** Liste de commandes permises ; illisible, elle est vide : rien n'est permis plutôt que tout. */
    private static List<String> commands(FileConfiguration c, Logger log) {
        String path = AllowedCommands.PATH;
        if (c.contains(path) && !c.isList(path)) {
            log.warning(path + " doit être une liste, une commande par ligne après un tiret : aucune n'est permise en attendant.");
            return List.of();
        }
        return c.getStringList(path);
    }

    /** origines.ignorer : espaces de noms valides, en minuscules ; une entrée invalide est signalée puis ignorée. */
    private static Set<String> namespaces(List<String> raw, Logger log) {
        Set<String> out = new TreeSet<>();
        for (String r : raw) {
            String ns = r == null ? "" : r.strip().toLowerCase(Locale.ROOT);
            if (!NAMESPACE.matcher(ns).matches()) {
                log.warning("origines.ignorer : « " + r + " » n'est pas un espace de noms (a-z, 0-9, . _ -), ignoré.");
            } else if (out.size() >= MAX_IGNORED) {
                log.warning("origines.ignorer : plus de " + MAX_IGNORED + " entrées, la suite est ignorée.");
                break;
            } else {
                out.add(ns);
            }
        }
        return Set.copyOf(out);
    }

    /** Motif de date (ex. dd/MM/yyyy) vérifié en formatant une date : un motif invalide est remplacé par le défaut. */
    private static DateTimeFormatter dateFormat(String pattern, Logger log) {
        try {
            if (pattern == null || pattern.isBlank() || pattern.length() > 32) throw new IllegalArgumentException("vide ou trop long");
            DateTimeFormatter f = DateTimeFormatter.ofPattern(pattern, Locale.FRANCE);
            f.format(LocalDateTime.now());
            return f;
        } catch (IllegalArgumentException | DateTimeException e) {
            log.warning("dons.format-date = \"" + pattern + "\" invalide (" + e.getMessage() + ") : " + DEFAULT_DATE + " utilisé.");
            return DateTimeFormatter.ofPattern(DEFAULT_DATE, Locale.FRANCE);
        }
    }

    private static int clamp(FileConfiguration c, String path, int def, int min, int max, Logger log) {
        int v = c.getInt(path, def);
        int r = Math.clamp(v, min, max);
        if (r != v) log.warning(path + " = " + v + " hors limites [" + min + " ; " + max + "] : " + r + " utilisé.");
        return r;
    }
}
