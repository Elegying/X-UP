package io.github.jared.xlowerseek;

import java.util.Collection;
import java.util.function.Predicate;

/** A renamed implementation is acceptable; an ambiguous implementation is never guessed. */
final class CompatibilitySelection {
    static <T> T unique(String id, Collection<T> candidates, Predicate<T> valid) {
        T match = null;
        int count = 0;
        for (T candidate : candidates) {
            if (valid.test(candidate)) { match = candidate; count++; }
        }
        if (count != 1) throw new CompatibilityFailure(id, count);
        return match;
    }
    /** Check the last successful strategy first. Ambiguity is final, even on a cache hit. */
    static <T> T alternative(String id, int count, int saved, java.util.function.IntFunction<T> search) {
        boolean hasSaved = saved >= 0 && saved < count;
        for (int i = hasSaved ? -1 : 0; i < count; i++) {
            if (i == saved) continue;
            try {
                return search.apply(i < 0 ? saved : i);
            } catch (CompatibilityFailure absent) {
                if (absent.matches != 0) throw absent;
            }
        }
        throw new CompatibilityFailure(id, 0);
    }

    private CompatibilitySelection() {}
}
