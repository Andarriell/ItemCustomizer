package fr.andariell.itemcustomizer.brewing;

/**
 * Ligne d'une liste de recette (description, effet), valable pour une qualité ({@code +}, {@code ++}, {@code +++}) ou
 * pour toutes ({@code grade} null).
 */
public record Graded(Grade grade, String text) {

    public static Graded read(String raw) {
        for (Grade g : new Grade[]{Grade.EXCELLENT, Grade.GOOD, Grade.BAD}) { // le préfixe le plus long d'abord
            if (raw.startsWith(g.prefix)) return new Graded(g, raw.substring(g.prefix.length()));
        }
        return new Graded(null, raw);
    }

    /**
     * Ligne à écrire. Un texte qui commence lui-même par « + » changerait de qualité : une balise sans effet (une
     * boisson n'est jamais en italique) l'en sépare.
     */
    public String raw() {
        return (grade == null ? "" : grade.prefix) + (text.startsWith("+") ? "<!italic>" : "") + text;
    }
}
