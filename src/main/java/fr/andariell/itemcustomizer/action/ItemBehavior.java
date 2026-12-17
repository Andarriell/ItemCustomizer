package fr.andariell.itemcustomizer.action;

import fr.andariell.itemcustomizer.edit.Values;
import net.kyori.adventure.key.Key;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.StringJoiner;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Comportement d'un item : actions (au clic droit, en frappant...), effets passifs, protections et réglages.
 * Enregistré dans l'item sous forme de texte ({@link #encode}) signé par {@link ActionSigner} : seul le serveur peut
 * en créer. Tout ce qui donne un pouvoir à l'item est ici, sous une seule signature : un joueur en créatif ne peut
 * fabriquer ni une commande console, ni un item « gardé à la mort », ni un effet permanent.
 *
 * @param id          identifiant tiré au hasard à la création : les copies d'un même item partagent leur recharge
 * @param cooldown    temps de recharge en secondes (0 = aucun), commun à tous les déclencheurs
 * @param maxUses     utilisations par item avant qu'il ne soit consommé (0 = illimité)
 * @param blockUse    bloque l'usage normal de l'item au clic droit (poser le bloc, manger, lancer...)
 * @param protections ce que l'item refuse (servir d'ingrédient, passer à l'enclume...) ou garantit (gardé à la mort)
 * @param passives    effets de potion tant que l'item est porté ou tenu
 */
public record ItemBehavior(String id, double cooldown, int maxUses, boolean blockUse, List<Action> actions,
                           Set<Protection> protections, List<Passive> passives) {

    public static final int MAX_ACTIONS = 20;
    public static final int MAX_PASSIVES = 8;
    public static final int MAX_VALUE_LENGTH = 256;
    /** Inchangé depuis la 0.2 : les items déjà créés restent valides (les nouvelles lignes y sont simplement absentes). */
    private static final String HEADER = "itemcustomizer-actions v1";

    public enum Type {
        MESSAGE("message", false), SON("son", false), EFFET("effet", false), PARTICULES("particules", false),
        /** Exécutée par la console, si config.yml la permet (voir AllowedCommands). */
        COMMANDE("commande", true),
        /**
         * Lancée par le joueur lui-même. Retirée en 0.26.0 : ni proposée, ni lancée. Toujours lue, sinon un ancien item
         * l'oublierait sans rien dire et serait usé pour rien.
         */
        COMMANDE_JOUEUR("commande-joueur", true);

        public final String code;
        /** Un item qui en contient ne sort de la bibliothèque que par le staff (voir LibraryActions). */
        public final boolean command;

        Type(String code, boolean command) {
            this.code = code;
            this.command = command;
        }

        static Type of(String code) {
            for (Type t : values()) if (t.code.equals(code)) return t;
            return null;
        }
    }

    /** Ce qui déclenche une action. */
    public enum Trigger {
        CLIC_DROIT("clic-droit", "Au clic droit"),
        CLIC_GAUCHE("clic-gauche", "Au clic gauche"),
        /** Coup porté au corps à corps avec l'item en main (pas les flèches). */
        FRAPPE("frappe", "En frappant"),
        /** Créature ou joueur tué avec l'item en main. */
        ELIMINATION("elimination", "En éliminant"),
        /** Item mangé ou bu. */
        CONSOMMATION("consommation", "En mangeant ou buvant");

        public final String code;
        public final String label;

        Trigger(String code, String label) {
            this.code = code;
            this.label = label;
        }

        static Trigger of(String code) {
            for (Trigger t : values()) if (t.code.equals(code)) return t;
            return null;
        }
    }

    /** Protections d'un item de récompense. */
    public enum Protection {
        /** Ne sert pas d'ingrédient : craft, four, alambic, forge, commerce, balise... (il serait consommé). */
        INGREDIENT("ingredient", "Pas un ingrédient"),
        ENCLUME("enclume", "Pas d'enclume"),
        MEULE("meule", "Pas de meule"),
        FORGE("forge", "Pas de table de forge"),
        ENCHANTEMENT("enchantement", "Pas de table d'enchantement"),
        /** Un bloc posé perd sa description et ses données : la récompense serait perdue. */
        POSER("poser", "Ne se pose pas"),
        GARDER("garder", "Gardé à la mort"),
        /** Ne quitte pas l'inventaire de son détenteur ; implique GARDER et POSER. */
        LIE("lie", "Lié au joueur");

        public final String code;
        public final String label;

        Protection(String code, String label) {
            this.code = code;
            this.label = label;
        }

        static Protection of(String code) {
            for (Protection p : values()) if (p.code.equals(code)) return p;
            return null;
        }
    }

    /** Où l'item doit se trouver pour donner son effet passif. */
    public enum Slot {
        MAIN("main", "En main"),
        SECONDAIRE("secondaire", "En main secondaire"),
        MAINS("mains", "Dans une des deux mains"),
        TETE("tete", "Porté sur la tête"),
        TORSE("torse", "Porté sur le torse"),
        JAMBES("jambes", "Porté aux jambes"),
        PIEDS("pieds", "Porté aux pieds"),
        ARMURE("armure", "Porté (n'importe quelle pièce)"),
        INVENTAIRE("inventaire", "N'importe où dans l'inventaire");

        public final String code;
        public final String label;

        Slot(String code, String label) {
            this.code = code;
            this.label = label;
        }

        static Slot of(String code) {
            for (Slot s : values()) if (s.code.equals(code)) return s;
            return null;
        }
    }

    public record Action(Trigger trigger, Type type, String value) {
        public Action {
            // Une ligne par action dans le texte enregistré : jamais de saut de ligne dans une valeur.
            value = value.replace('\n', ' ').replace('\r', ' ').strip();
        }

        /** Action au clic droit (le déclencheur d'origine). */
        public Action(Type type, String value) {
            this(Trigger.CLIC_DROIT, type, value);
        }
    }

    /**
     * Effet de potion tant que l'item est à l'endroit voulu. {@code effect} : identifiant de l'effet (minecraft:speed),
     * vérifié contre le registre au moment de l'appliquer (un datapack a pu le retirer).
     */
    public record Passive(Slot slot, String effect, int amplifier) {
    }

    public ItemBehavior {
        actions = List.copyOf(actions);
        protections = protections.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(protections));
        passives = List.copyOf(passives);
    }

    public static ItemBehavior empty() {
        return new ItemBehavior(HexFormat.of().toHexDigits(ThreadLocalRandom.current().nextLong())
                + HexFormat.of().toHexDigits(ThreadLocalRandom.current().nextLong()), 0, 0, true, List.of(), Set.of(),
                List.of());
    }

    /** Rien à enregistrer : ni action, ni protection, ni effet passif, et réglages par défaut. */
    public boolean isDefault() {
        return actions.isEmpty() && protections.isEmpty() && passives.isEmpty() && cooldown == 0 && maxUses == 0
                && blockUse;
    }

    public boolean hasCommands() {
        return actions.stream().anyMatch(a -> a.type().command);
    }

    /** Actions de type commande, dans l'ordre : les changer laisse une trace en console (voir ActionEditor). */
    public List<Action> commandActions() {
        return actions.stream().filter(a -> a.type().command).toList();
    }

    public List<Action> actions(Trigger trigger) {
        return actions.stream().filter(a -> a.trigger() == trigger).toList();
    }

    /** Protection active, en tenant compte de « lié au joueur » qui implique « gardé à la mort » et « ne se pose pas ». */
    public boolean protects(Protection p) {
        if (protections.contains(p)) return true;
        return (p == Protection.GARDER || p == Protection.POSER) && protections.contains(Protection.LIE);
    }

    public ItemBehavior withCooldown(double seconds) {
        return new ItemBehavior(id, seconds, maxUses, blockUse, actions, protections, passives);
    }

    public ItemBehavior withMaxUses(int uses) {
        return new ItemBehavior(id, cooldown, uses, blockUse, actions, protections, passives);
    }

    public ItemBehavior withBlockUse(boolean block) {
        return new ItemBehavior(id, cooldown, maxUses, block, actions, protections, passives);
    }

    public ItemBehavior withActions(List<Action> list) {
        return new ItemBehavior(id, cooldown, maxUses, blockUse, list, protections, passives);
    }

    public ItemBehavior withProtections(Set<Protection> set) {
        return new ItemBehavior(id, cooldown, maxUses, blockUse, actions, set, passives);
    }

    public ItemBehavior withPassives(List<Passive> list) {
        return new ItemBehavior(id, cooldown, maxUses, blockUse, actions, protections, list);
    }

    public ItemBehavior plus(Action a) {
        List<Action> list = new ArrayList<>(actions);
        list.add(a);
        return withActions(list);
    }

    // ------------------------------------------------------------------ format enregistré

    public String encode() {
        StringBuilder s = new StringBuilder(HEADER).append('\n');
        s.append("id=").append(id).append('\n');
        s.append("recharge=").append(cooldown).append('\n');
        s.append("utilisations=").append(maxUses).append('\n');
        s.append("bloquer=").append(blockUse).append('\n');
        if (!protections.isEmpty()) {
            StringJoiner list = new StringJoiner(",");
            for (Protection p : Protection.values()) if (protections.contains(p)) list.add(p.code);
            s.append("protections=").append(list).append('\n');
        }
        for (Passive p : passives) {
            s.append("passif=").append(p.slot().code).append(' ').append(p.effect()).append(' ')
                    .append(p.amplifier()).append('\n');
        }
        for (Action a : actions) {
            // Clic droit sous la clé d'origine « action » : même texte qu'avant la 0.4 pour les items existants.
            s.append(a.trigger() == Trigger.CLIC_DROIT ? "action" : "action." + a.trigger().code).append('=')
                    .append(a.type().code).append(' ').append(a.value()).append('\n');
        }
        return s.toString();
    }

    /**
     * Relit le texte enregistré ; null s'il n'est pas reconnu. Lecture tolérante (lignes inconnues ignorées, valeurs
     * bornées) : ce texte a été signé par le serveur, mais peut venir d'une version plus ancienne ou plus récente du
     * plugin.
     */
    public static ItemBehavior decode(String raw) {
        if (raw == null) return null;
        String[] lines = raw.split("\n");
        if (lines.length == 0 || !lines[0].equals(HEADER)) return null;
        String id = null;
        double cooldown = 0;
        int maxUses = 0;
        boolean blockUse = true;
        List<Action> actions = new ArrayList<>();
        Set<Protection> protections = EnumSet.noneOf(Protection.class);
        List<Passive> passives = new ArrayList<>();
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i];
            int eq = line.indexOf('=');
            if (eq < 0) continue;
            String key = line.substring(0, eq), value = line.substring(eq + 1);
            try {
                switch (key) {
                    case "id" -> id = value.matches("[0-9a-f]{1,64}") ? value : null;
                    case "recharge" -> cooldown = Math.clamp(Double.parseDouble(value), 0, 86_400);
                    case "utilisations" -> maxUses = Math.clamp(Integer.parseInt(value), 0, 1_000_000);
                    case "bloquer" -> blockUse = Boolean.parseBoolean(value);
                    case "protections" -> {
                        for (String code : value.split(",")) {
                            Protection p = Protection.of(code.strip());
                            if (p != null) protections.add(p);
                        }
                    }
                    case "passif" -> {
                        Passive p = passive(value);
                        if (p != null && passives.size() < MAX_PASSIVES) passives.add(p);
                    }
                    default -> {
                        Trigger trigger = key.equals("action") ? Trigger.CLIC_DROIT
                                : key.startsWith("action.") ? Trigger.of(key.substring("action.".length())) : null;
                        Action a = trigger == null ? null : action(trigger, value);
                        if (a != null && actions.size() < MAX_ACTIONS) actions.add(a);
                    }
                }
            } catch (NumberFormatException e) {
                // valeur illisible : on garde la valeur par défaut
            }
        }
        if (id == null || !Double.isFinite(cooldown)) return null;
        return new ItemBehavior(id, cooldown, maxUses, blockUse, actions, protections, passives);
    }

    private static Action action(Trigger trigger, String value) {
        int sp = value.indexOf(' ');
        if (sp <= 0) return null;
        Type type = Type.of(value.substring(0, sp).toLowerCase(Locale.ROOT));
        return type == null ? null : new Action(trigger, type, value.substring(sp + 1));
    }

    /** « emplacement effet niveau » ; null si une partie est illisible. */
    private static Passive passive(String value) {
        String[] parts = value.strip().split(" ");
        if (parts.length != 3) return null;
        Slot slot = Slot.of(parts[0]);
        Key effect = Values.key(parts[1]);
        int amplifier = Integer.parseInt(parts[2]);
        if (slot == null || effect == null) return null;
        return new Passive(slot, effect.asString(), Math.clamp(amplifier, 0, Values.MAX_EFFECT_LEVEL - 1));
    }
}
