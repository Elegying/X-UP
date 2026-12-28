package io.github.jared.xlowerseek;

import static org.junit.Assert.*;
import java.util.Arrays;
import org.junit.Test;

public final class VideoScreenContractTest {
    enum State { DESTROYED, STARTED, RESUMED }
    enum Orientation { PORTRAIT, LANDSCAPE }
    enum Alias {
        DESTROYED, ACTIVE;
        static final Alias RESUMED = ACTIVE;
    }
    interface Original { State a(); }
    interface Extended { Orientation a(); State b(); State c(int index); }
    interface Ambiguous { State a(); State b(); }
    interface Wrong { Alias a(); }
    static class Gallery { Original getLifecycle(){return null;} }
    static class NewGallery { Extended getLifecycle(){return null;} }
    static class MultipleStates { Ambiguous getLifecycle(){return null;} }
    static class WrongStates { Wrong getLifecycle(){return null;} }
    static class Global { static Original getLifecycle(){return null;} }
    abstract static class Base extends Gallery {}

    @Test public void acceptsExistingAndExtendedLifecycleContracts() {
        assertTrue(VideoTargets.screenContract(Gallery.class));
        assertTrue(VideoTargets.screenContract(NewGallery.class));
    }

    @Test public void requiresConcreteScreenAndSingleRealStateReader() {
        assertFalse(VideoTargets.screenContract(Base.class));
        assertFalse(VideoTargets.screenContract(Global.class));
        assertFalse(VideoTargets.screenContract(WrongStates.class));
        assertFalse(VideoTargets.screenContract(MultipleStates.class));
        assertFalse(VideoTargets.screenContract(Object.class));
    }

    @Test public void doesNotChooseBetweenTwoValidScreens() {
        assertThrows(CompatibilityFailure.class,()->CompatibilitySelection.unique("gallery",
            Arrays.asList(Gallery.class,NewGallery.class),VideoTargets::screenContract));
    }
}
