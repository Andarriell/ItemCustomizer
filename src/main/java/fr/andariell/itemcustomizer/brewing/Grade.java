package fr.andariell.itemcustomizer.brewing;

/**
 * Qualité d'une boisson. L'ordre est celui des fichiers de TheBrewingProject (« ratée/bonne/excellente ») ;
 * {@code prefix} marque une ligne de liste (description, effet) réservée à cette qualité.
 */
public enum Grade {
    BAD("Ratée", "+", "red"),
    GOOD("Bonne", "++", "yellow"),
    EXCELLENT("Excellente", "+++", "green");

    public final String label, prefix;
    /** Couleur (MiniMessage) de cette qualité dans les menus. */
    public final String color;

    Grade(String label, String prefix, String color) {
        this.label = label;
        this.prefix = prefix;
        this.color = color;
    }

    /** « Ratée » dans sa couleur ; {@code grade} null = toutes les qualités. */
    public static String show(Grade grade) {
        return grade == null ? "<white>Toutes" : "<" + grade.color + ">" + grade.label;
    }
}
