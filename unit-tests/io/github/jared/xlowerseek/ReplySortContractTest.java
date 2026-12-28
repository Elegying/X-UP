package io.github.jared.xlowerseek;
import androidx.compose.runtime.Composer;
import androidx.compose.ui.Modifier;
import kotlin.jvm.functions.Function0;
import kotlin.jvm.functions.Function1;
import org.junit.Test;
import static org.junit.Assert.*;
public class ReplySortContractTest {
    enum Sort {Recency,Relevance,Likes}
    @Test public void acceptsOnlyKnownRepositoryLayouts(){
        assertTrue(ReplySortHook.repositoryConstructor(new Class<?>[]{Object.class,Object.class,long.class,Sort.class,Object.class,Object.class},Sort.class));
        assertTrue(ReplySortHook.repositoryConstructor(new Class<?>[]{Object.class,Object.class,long.class,Sort.class,Object.class,Object.class,boolean.class},Sort.class));
        assertFalse(ReplySortHook.repositoryConstructor(new Class<?>[]{Object.class,Object.class,long.class,Sort.class,Object.class,Object.class,String.class},Sort.class));
        assertFalse(ReplySortHook.repositoryConstructor(new Class<?>[]{long.class,Sort.class,Object.class,Object.class},Sort.class));
    }
    @Test public void expandedRepositoryRequiresTheSortAfterThePostId(){
        Class<?>[] p={boolean.class,Object.class,Object.class,Object.class,Object.class,long.class,Sort.class,Object.class,Object.class,Object.class,boolean.class};
        assertTrue(ReplySortHook.repositoryConstructor(p,Sort.class));
        p[5]=int.class;
        assertFalse(ReplySortHook.repositoryConstructor(p,Sort.class));
    }
    @Test public void extraDependenciesAndTrailingSwitchesCanMoveTheSortPair(){
        Class<?>[] current={boolean.class,Object.class,Object.class,Object.class,Object.class,Object.class,
            long.class,Sort.class,Object.class,Object.class,Object.class,boolean.class,boolean.class};
        assertTrue(ReplySortHook.repositoryConstructor(current,Sort.class));
        Class<?>[] more={boolean.class,Object.class,Object.class,Object.class,Object.class,Object.class,Object.class,
            long.class,Sort.class,Object.class,Object.class,Object.class,Object.class,boolean.class};
        assertTrue(ReplySortHook.repositoryConstructor(more,Sort.class));
        current[6]=int.class;
        assertFalse(ReplySortHook.repositoryConstructor(current,Sort.class));
        current[6]=long.class;
        current[9]=Sort.class;
        assertFalse(ReplySortHook.repositoryConstructor(current,Sort.class));
        current[9]=boolean.class;
        assertFalse(ReplySortHook.repositoryConstructor(current,Sort.class));
        current[9]=Object.class;
        current[12]=Object.class;
        assertFalse(ReplySortHook.repositoryConstructor(current,Sort.class));
    }
    static class Overloaded {
        Overloaded(Object a,Object b,long id,Sort sort,Object c,Object d){}
        Overloaded(Object value,Sort sort){}
    }
    static class Ambiguous {
        Ambiguous(Object a,Object b,long id,Sort sort,Object c,Object d){}
        Ambiguous(Object a,Object b,long id,Sort sort,Object c,Object d,boolean flag){}
    }
    @Test public void hookOnlyTheUniqueCompatibleConstructor(){
        assertEquals(6,ReplySortHook.repositoryTarget(Overloaded.class,Sort.class).getParameterCount());
        CompatibilityFailure failure=assertThrows(CompatibilityFailure.class,
            ()->ReplySortHook.repositoryTarget(Ambiguous.class,Sort.class));
        assertEquals(2,failure.matches);
    }
    static class Renderers {
        static void direct(String label,Function0<?> open,Function1<?,?> select,Sort mode,Modifier m,Composer c,int flags){}
        static void legacy(int flags,Composer c,Modifier m,String label,Function0<?> open,Function1<?,?> select,boolean show){}
        static void other(String label,Function0<?> open,Function1<?,?> select,Object mode,Modifier m,Composer c,int flags){}
        void instance(String label,Function0<?> open,Function1<?,?> select,Sort mode,Modifier m,Composer c,int flags){}
    }
    @Test public void onlyControlledRendererExposesTheLiveActionBeforeSort(){
        for(var method:Renderers.class.getDeclaredMethods()){
            assertEquals(method.getName().equals("direct")?2:-1,ReplySortHook.controlledActionIndex(method,Sort.class));
        }
    }
}
