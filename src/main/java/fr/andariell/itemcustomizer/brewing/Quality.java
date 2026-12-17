package fr.andariell.itemcustomizer.brewing;

import java.util.Objects;
import java.util.function.Function;

/** Une valeur par qualité de boisson (nom, couleur, taux d'alcool...). */
public record Quality<T>(T bad, T good, T excellent) {

    public static <T> Quality<T> same(T value) {
        return new Quality<>(value, value, value);
    }

    public T get(Grade g) {
        return switch (g) {
            case BAD -> bad;
            case GOOD -> good;
            case EXCELLENT -> excellent;
        };
    }

    /** {@code value} pour cette qualité, ou pour toutes si {@code g} est null. */
    public Quality<T> with(Grade g, T value) {
        return switch (g) {
            case null -> same(value);
            case BAD -> new Quality<>(value, good, excellent);
            case GOOD -> new Quality<>(bad, value, excellent);
            case EXCELLENT -> new Quality<>(bad, good, value);
        };
    }

    public boolean uniform() {
        return Objects.equals(bad, good) && Objects.equals(good, excellent);
    }

    public <U> Quality<U> map(Function<T, U> f) {
        return new Quality<>(f.apply(bad), f.apply(good), f.apply(excellent));
    }
}
