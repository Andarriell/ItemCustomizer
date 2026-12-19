package fr.andariell.itemcustomizer.search;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * Recherche d'un item de Minecraft à partir d'un texte écrit par un joueur : un identifiant exact (minecraft:mace), un groupe
 * du jeu (#swords), ou des mots, anglais ou français (voir {@link SearchWords}). Les items sont désignés par leur identifiant
 * sans « minecraft: ».
 * <p>
 * Ne dépend pas du serveur : il suffit de noms, donc tout se vérifie sans en démarrer un.
 */
public final class ItemSearch {

    /** Longueur gardée ; le plus long identifiant du jeu en fait la moitié. */
    public static final int MAX_LENGTH = 64;
    private static final String NAMESPACE = "minecraft:";
    /** Petits mots d'un nom français (« épée en diamant »), sans rapport avec l'item. */
    private static final Set<String> IGNORED = Set.of("a", "au", "aux", "avec", "d", "dans", "de", "des", "du", "en", "et", "l",
            "la", "le", "les", "pour", "sans", "sur", "un", "une");
    private static final int MAX_HINTS = 5;

    /** Le mot est un mot entier de l'identifiant ; le début de l'un d'eux ; quelque part dedans ; absent. */
    private static final int WHOLE = 0, START = 1, INSIDE = 2, ABSENT = 3;

    /** Les groupes (tags) d'items, relus à chaque recherche : un datapack rechargé les change. */
    public interface Groups {
        /** Noms, sans « minecraft: » pour ceux du jeu. */
        Collection<String> names();

        /** Items du groupe. */
        Collection<String> items(String name);
    }

    public enum Kind {
        /** Identifiant exact : un seul item. */
        EXACT,
        /** Groupe du jeu ; {@link Result#notes} : son nom. */
        GROUP,
        /** Mots ; {@link Result#notes} : les traductions, « epee → sword ». */
        WORDS,
        /** Groupe inconnu ; {@link Result#notes} : ceux qui y ressemblent. */
        UNKNOWN_GROUP,
        /** Rien à chercher. */
        EMPTY
    }

    /** {@code text} : ce qui a été cherché, nettoyé ; {@code items} : du plus proche au plus lointain. */
    public record Result(Kind kind, String text, List<String> items, List<String> notes) {
    }

    private record Hit(String item, boolean exact, int quality, boolean listed, int length) {
    }

    private static final Comparator<Hit> BEST_FIRST = Comparator.comparing((Hit h) -> !h.exact())
            .thenComparing(h -> h.quality() != WHOLE).thenComparing(h -> !h.listed()).thenComparingInt(Hit::quality)
            .thenComparingInt(Hit::length).thenComparing(Hit::item);

    /** Chaque item et les mots de son identifiant. */
    private final TreeMap<String, List<String>> items = new TreeMap<>();
    private final Set<String> listed;
    private final SearchWords words;
    private final Groups groups;

    /** {@code listed} : items à montrer avant les autres. */
    public ItemSearch(Collection<String> items, Set<String> listed, SearchWords words, Groups groups) {
        for (String item : items) this.items.put(item, List.of(item.split("_")));
        this.listed = Set.copyOf(listed);
        this.words = words;
        this.groups = groups;
    }

    /** {@code enabled} : items utilisables dans le monde du joueur. */
    public Result find(String raw, Predicate<String> enabled) {
        String text = clean(raw);
        String query = SearchWords.plain(text);
        if (query.startsWith("#")) return group(text, query.substring(1).strip(), enabled);
        String exact = exact(raw, enabled);
        if (exact != null && query.startsWith(NAMESPACE)) return new Result(Kind.EXACT, text, List.of(exact), List.of());
        List<String> typed = split(query.startsWith(NAMESPACE) ? query.substring(NAMESPACE.length()) : query);
        if (typed.isEmpty()) return new Result(Kind.EMPTY, text, List.of(), List.of());

        List<List<String>> meanings = typed.stream().map(words::translate).toList();
        List<Hit> hits = new ArrayList<>();
        items.forEach((item, parts) -> {
            if (!enabled.test(item)) return;
            int worst = WHOLE;
            for (int i = 0; i < typed.size() && worst < ABSENT; i++) {
                worst = Math.max(worst, quality(item, parts, typed.get(i), meanings.get(i)));
            }
            if (worst < ABSENT) hits.add(new Hit(item, item.equals(exact), worst, listed.contains(item), parts.size()));
        });
        List<String> notes = new ArrayList<>();
        for (int i = 0; i < typed.size(); i++) {
            List<String> to = meanings.get(i);
            if (to.isEmpty() || to.contains(typed.get(i))) continue;
            notes.add(typed.get(i) + " → " + String.join(", ", to.subList(0, Math.min(4, to.size()))) + (to.size() > 4 ? "..." : ""));
        }
        return new Result(Kind.WORDS, text, hits.stream().sorted(BEST_FIRST).map(Hit::item).toList(), notes);
    }

    /** L'item dont {@code raw} est l'identifiant, avec ou sans « minecraft: », ou null. */
    public String exact(String raw, Predicate<String> enabled) {
        String query = SearchWords.plain(clean(raw)).replaceAll("[\\[\\]]", ""); // « minecraft:[mace] », recopié d'un mode d'emploi
        String item = (query.startsWith(NAMESPACE) ? query.substring(NAMESPACE.length()) : query).strip().replaceAll("[\\s-]+", "_");
        return items.containsKey(item) && enabled.test(item) ? item : null;
    }

    /** Ce mot existe-t-il dans un identifiant, ou est-ce un identifiant entier ? */
    public static boolean known(Collection<String> items, String word) {
        return items.stream().anyMatch(item -> item.equals(word) || Arrays.asList(item.split("_")).contains(word));
    }

    private static int quality(String item, List<String> parts, String word, List<String> meanings) {
        if (parts.contains(word)) return WHOLE;
        for (String meaning : meanings) if (parts.contains(meaning) || item.equals(meaning)) return WHOLE;
        // Un mot du dictionnaire a déjà son sens : « or » veut dire gold, il ne cherche ni « orange » ni « sword ».
        boolean translated = !meanings.isEmpty();
        if (word.length() >= (translated ? 3 : 2) && parts.stream().anyMatch(part -> part.startsWith(word))) return START;
        return !translated && word.length() > 2 && item.contains(word) ? INSIDE : ABSENT;
    }

    private Result group(String text, String query, Predicate<String> enabled) {
        String name = query.startsWith(NAMESPACE) ? query.substring(NAMESPACE.length()) : query;
        Collection<String> names = groups.names();
        for (String candidate : List.of(name, name.replaceAll("[\\s-]+", "_"))) {
            if (!names.contains(candidate)) continue;
            List<String> found = groups.items(candidate).stream().filter(item -> items.containsKey(item) && enabled.test(item))
                    .sorted(Comparator.comparing((String item) -> !listed.contains(item)).thenComparing(Comparator.naturalOrder()))
                    .toList();
            return new Result(Kind.GROUP, text, found, List.of(candidate.contains(":") ? candidate : NAMESPACE + candidate));
        }
        List<String> typed = split(name);
        List<String> close = typed.isEmpty() ? List.of() : names.stream()
                .filter(n -> typed.stream().allMatch(w -> n.contains(w) || words.translate(w).stream().anyMatch(n::contains)))
                .sorted(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder())).limit(MAX_HINTS).toList();
        return new Result(Kind.UNKNOWN_GROUP, text, List.of(), close);
    }

    private static List<String> split(String query) {
        return Arrays.stream(query.split("[^a-z0-9]+")).filter(w -> !w.isEmpty() && !IGNORED.contains(w)).distinct().toList();
    }

    /** Texte affichable : sans saut de ligne ni code de couleur, espaces simples, longueur bornée. */
    public static String clean(String raw) {
        if (raw == null) return "";
        String text = raw.replaceAll("§.?|[\\p{Cntrl}\\p{Cs}]+", " ").replaceAll("\\s+", " ").strip();
        if (text.length() <= MAX_LENGTH) return text;
        int end = Character.isHighSurrogate(text.charAt(MAX_LENGTH - 1)) ? MAX_LENGTH - 1 : MAX_LENGTH;
        return text.substring(0, end).strip();
    }
}
