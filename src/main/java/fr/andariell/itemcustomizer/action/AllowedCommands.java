package fr.andariell.itemcustomizer.action;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Commandes que les items ont le droit de lancer : la liste « commandes-permises » de config.yml, modifiable sur le
 * serveur seulement, jamais en jeu. Sans elle, qui peut créer un item a les pleins pouvoirs : c'est la console qui lance
 * la commande, et elle n'a aucune limite.
 * <p>
 * C'est une liste de ce qui est permis, pas de ce qui est interdit : une liste d'interdits oublierait toujours un
 * détour. Une ligne est soit un nom (« give » : la commande, avec ce qu'on veut derrière), soit une commande complète
 * (« lp user {joueur} parent addtemp vip 1d » : celle-là et pas une autre).
 */
public final class AllowedCommands {

    public static final String PATH = "commandes-permises";
    static final int MAX_LINES = 100;

    private static final Set<String> OPERATORS = Set.of("op", "deop");
    /** Permises par leur seul nom, elles lancent n'importe quelle commande, donnent tous les droits ou arrêtent le serveur. */
    private static final Set<String> TOO_POWERFUL = Set.of("execute", "function", "return", "schedule", "data", "sudo",
            "cmi", "lp", "luckperms", "perm", "perms", "permission", "permissions", "pex", "manuadd", "manuaddp", "authme",
            "ex", "denizen", "sk", "skript", "plugman", "plugmanx", "stop", "restart", "reload", "rl",
            "itemcustomizer", "icustom", "ic");

    private static final String MINECRAFT = "minecraft:";
    private static final Pattern SPACES = Pattern.compile("\\s+");
    /**
     * Derrière un nom permis, que des mots simples : les données entre crochets ou accolades savent contenir un bloc de
     * commande, une balise un clic piégé, et « @ » vise tout le monde.
     */
    private static final Pattern UNSAFE = Pattern.compile("[\\[\\]{}<>@\\\\]");
    /** Pseudo ou UUID mis à la place d'une variable ; « . » et « * » : préfixes des joueurs Bedrock. */
    private static final Pattern NAME = Pattern.compile("[\\w.*+-]{1,40}");

    private final Set<String> names;
    private final Set<List<String>> complete;
    private final List<String> lines;

    private AllowedCommands(Set<String> names, Set<List<String>> complete, List<String> lines) {
        this.names = names;
        this.complete = complete;
        this.lines = lines;
    }

    /** Une ligne refusée est signalée en console et ignorée : dans le doute, la commande reste interdite. */
    public static AllowedCommands of(List<String> raw, Logger log) {
        Set<String> names = new HashSet<>();
        Set<List<String>> complete = new HashSet<>();
        List<String> lines = new ArrayList<>();
        for (String text : raw) {
            if (lines.size() >= MAX_LINES) {
                log.warning(PATH + " : plus de " + MAX_LINES + " commandes, la suite est ignorée.");
                break;
            }
            List<String> words = words(text == null ? "" : text);
            String problem = problem(words);
            if (problem != null) {
                log.warning(PATH + " : « " + text + " » ignorée, " + problem + ".");
            } else if (words.size() == 1 ? names.add(name(words)) : complete.add(words)) {
                lines.add(String.join(" ", words));
            }
        }
        return new AllowedCommands(Set.copyOf(names), Set.copyOf(complete), List.copyOf(lines));
    }

    /** Garde-fou contre une ligne qui rouvrirait tout ; null si elle est acceptable. */
    private static String problem(List<String> words) {
        if (words.isEmpty()) return "la ligne est vide";
        if (words.stream().anyMatch(w -> OPERATORS.contains(bare(w)))) return "un item ne peut pas toucher aux opérateurs";
        if (words.size() == 1 && TOO_POWERFUL.contains(bare(words.getFirst()))) {
            return "trop puissante pour être permise par son seul nom : écrire la commande complète";
        }
        return null;
    }

    /** Nom de commande sans son préfixe ni « / » (« minecraft:op », « essentials:sudo », « cmi sudo Bob /op »). */
    private static String bare(String word) {
        return word.substring(Math.max(word.lastIndexOf(':'), word.lastIndexOf('/')) + 1).toLowerCase(Locale.ROOT);
    }

    /** Nom de la commande ; « minecraft:give » est « give », en plus sûr. */
    private static String name(List<String> words) {
        String name = words.getFirst();
        return name.startsWith(MINECRAFT) ? name.substring(MINECRAFT.length()) : name;
    }

    /** Mots de la commande, sans « / » ; son nom en minuscules, comme le serveur le cherchera. */
    private static List<String> words(String command) {
        String c = command.strip();
        if (c.startsWith("/")) c = c.substring(1).strip();
        if (c.isEmpty()) return List.of();
        List<String> words = new ArrayList<>(List.of(SPACES.split(c)));
        words.set(0, words.getFirst().toLowerCase(Locale.ROOT));
        return List.copyOf(words);
    }

    /** Pourquoi cette action ne peut pas se lancer, en une phrase ; null si elle le peut. */
    public String problem(ItemBehavior.Action a) {
        if (!a.type().command) return null;
        if (a.type() == ItemBehavior.Type.COMMANDE_JOUEUR) {
            return "les commandes du joueur n'existent plus, à refaire en commande console avec {joueur}";
        }
        List<String> words = words(a.value());
        if (words.isEmpty()) return "la commande est vide";
        if (complete.contains(words)) return null;
        if (!names.contains(name(words))) return "/" + words.getFirst() + " n'est pas permise dans un item";
        // Remplacées par une espace, pas par rien : « {cib{joueur}le} » deviendrait une variable valable.
        boolean unsafe = words.stream().skip(1).anyMatch(w ->
                UNSAFE.matcher(w.replace("{joueur}", " ").replace("{cible}", " ")).find());
        return unsafe ? "pas de @, ni de [ ] { } < > dans la commande d'un item (sauf {joueur} et {cible})" : null;
    }

    public boolean allows(ItemBehavior.Action a) {
        return problem(a) == null;
    }

    /** Les actions que la liste ne permet pas (ou plus : elle a pu changer depuis la création de l'item). */
    public List<ItemBehavior.Action> refused(List<ItemBehavior.Action> actions) {
        return actions.stream().filter(a -> !allows(a)).toList();
    }

    /** Lignes retenues de config.yml. */
    public List<String> list() {
        return lines;
    }

    /**
     * Commande à lancer, variables remplacées. Construite à partir des mêmes mots que ceux vérifiés par
     * {@link #problem} : ce qui part est ce qui a été contrôlé.
     *
     * @throws IllegalArgumentException si un nom contient de quoi ajouter un argument ou un sélecteur
     */
    static String resolve(String value, String player, String target) {
        List<String> words = words(value);
        String command = String.join(" ", words);
        // CMI remplace /effect par le sien, qui ne connaît pas « effect give » : demander celui de Minecraft.
        if (words.size() > 1 && words.getFirst().equals("effect") && Set.of("give", "clear").contains(words.get(1))) {
            command = MINECRAFT + command;
        }
        return fill(fill(command, "{joueur}", player), "{cible}", target);
    }

    private static String fill(String command, String variable, String name) {
        if (!command.contains(variable)) return command;
        if (name.isEmpty()) throw new IllegalArgumentException(variable + " : personne n'est visé par ce déclencheur");
        if (!NAME.matcher(name).matches()) {
            throw new IllegalArgumentException(variable + " = « " + name + " » ne peut pas servir dans une commande");
        }
        return command.replace(variable, name);
    }
}
