package io.github.jared.xlowerseek;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class CompatibilitySelectionTest {
    @Test public void renamedUniqueImplementationIsAccepted() {
        assertEquals("new-obfuscated-name", CompatibilitySelection.unique("display",
                Arrays.asList("unrelated", "new-obfuscated-name"), value -> value.endsWith("name")));
    }
    @Test public void ambiguousStructureIsRejected() {
        assertThrows(IllegalStateException.class, () -> CompatibilitySelection.unique("display",
                Arrays.asList("first-name", "second-name"), value -> value.endsWith("name")));
    }
    @Test public void missingStructureIsRejected() {
        assertThrows(IllegalStateException.class, () -> CompatibilitySelection.unique("display", Collections.emptyList(), value -> true));
    }
    @Test public void invalidCandidateDoesNotHideValidCandidate() {
        assertEquals(Integer.valueOf(42), CompatibilitySelection.unique("model", Arrays.asList(0,42), n -> n > 0));
    }

    @Test public void missingStrategyFallsBackAndMemoizedChoiceRunsOnlyOnce() {
        var tried = new java.util.ArrayList<Integer>();
        int selected = CompatibilitySelection.alternative("list", 3, 2, i -> {
            tried.add(i);
            if (i != 1) throw new CompatibilityFailure("list", 0);
            return i;
        });
        assertEquals(1, selected);
        assertEquals(Arrays.asList(2, 0, 1), tried);
        tried.clear();
        CompatibilitySelection.alternative("list", 3, 1, i -> tried.add(i));
        assertEquals(Collections.singletonList(1), tried);
    }

    @Test public void invalidCacheAndAllAbsentTryEachStrategyOnlyOnce() {
        for (int saved : new int[]{-1, 0, 1, 9}) {
            var tried = new java.util.ArrayList<Integer>();
            var failure = assertThrows(CompatibilityFailure.class, () ->
                CompatibilitySelection.alternative("list", 2, saved, i -> {
                    tried.add(i);
                    throw new CompatibilityFailure("list", 0);
                }));
            assertEquals(0, failure.matches);
            assertEquals(saved == 1 ? Arrays.asList(1, 0) : Arrays.asList(0, 1), tried);
        }
    }

    @Test public void ambiguousOrBrokenStrategyCannotBeBypassed() {
        for (int saved : new int[]{-1, 1}) {
            var tried = new java.util.ArrayList<Integer>();
            var failure = assertThrows(CompatibilityFailure.class, () ->
                CompatibilitySelection.alternative("list", 2, saved, i -> {
                    tried.add(i);
                    throw new CompatibilityFailure("list", 2);
                }));
            assertEquals(2, failure.matches);
            assertEquals(1, tried.size());
        }
        assertThrows(IllegalStateException.class, () ->
            CompatibilitySelection.alternative("list", 2, 0, i -> {
                if (i == 0) throw new IllegalStateException();
                return i;
            }));
    }
}
