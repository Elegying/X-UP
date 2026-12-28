package io.github.jared.xlowerseek;

import androidx.compose.runtime.Composer;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class AdRenderSignatureTest {
    enum Timeline { HOME }
    private Class<?>[] shape(int masks) {
        Class<?>[] p=new Class<?>[23+masks];
        Arrays.fill(p,Object.class);
        p[0]=List.class;p[1]=Timeline.class;p[2]=boolean.class;p[3]=boolean.class;
        p[22]=Composer.class;
        for(int i=23;i<p.length;i++)p[i]=int.class;
        return p;
    }
    private int match(Class<?>[] p) {return AdRenderSignature.composerIndex(Modifier.STATIC,void.class,p);}
    @Test public void acceptsOldDefaultMaskAndNewTwoMaskBoundary() {
        assertEquals(22,match(shape(3)));
        assertEquals(22,match(shape(2)));
    }
    @Test public void rejectsUnknownComposeTails() {
        assertEquals(-1,match(shape(1)));
        assertEquals(-1,match(shape(4)));
        Class<?>[] p=shape(2);p[24]=Integer.class;assertEquals(-1,match(p));
        p=shape(3);p[23]=long.class;assertEquals(-1,match(p));
        p=shape(2);p[22]=Object.class;assertEquals(-1,match(p));
    }
    @Test public void acceptsLazyPrefixedBoundaryAndChangesOnlyListSlot() {
        Class<?>[] old=shape(1),p=new Class<?>[old.length+1];
        p[0]=kotlin.Lazy.class;System.arraycopy(old,0,p,1,old.length);
        assertEquals(23,match(p));assertEquals(1,AdRenderSignature.listIndex(p));
        assertEquals((0x12345678&~112)|33,AdRenderSignature.changedFlags(0x12345678,1));
        assertEquals(33,AdRenderSignature.changedFlags(0,1));
        assertEquals((0x12345678&~14)|5,AdRenderSignature.changedFlags(0x12345678,0));
        p[0]=Object.class;assertEquals(-1,match(p));
    }
    @Test public void preservesListBoundaryConstraints() {
        for(int index=0;index<4;index++) {
            Class<?>[] p=shape(2);p[index]=Object.class;assertEquals(-1,match(p));
        }
        assertEquals(-1,AdRenderSignature.composerIndex(0,void.class,shape(2)));
        assertEquals(-1,AdRenderSignature.composerIndex(Modifier.STATIC,Object.class,shape(2)));
        assertEquals(-1,match(new Class<?>[0]));
    }
    enum Other { OTHER }
    static class Legacy {
        static void direct(List<?> list,Timeline timeline,boolean a,boolean b,Object o,Object m,Composer c,int i,int j){}
    }
    static class Helpers {
        static List<?> transform(List<?> list,Timeline timeline){return list;}
        static Object unrelated(List<?> list,Timeline timeline){return list;}
        List<?> instance(List<?> list,Timeline timeline){return list;}
    }
    static class Ambiguous {
        static List<?> a(List<?> list,Timeline timeline){return list;}
        static List<?> b(List<?> list,Timeline timeline){return list;}
    }
    static class Split {
        static void renderer(kotlin.Lazy<?> lazy,List<?> list,Timeline timeline,boolean a,
                             Object paging,Object other,Composer c,int i,int j,int k){Helpers.transform(list,timeline);}
        static void wrongEnum(kotlin.Lazy<?> lazy,List<?> list,Other timeline,boolean a,
                              Object paging,Object other,Composer c,int i,int j,int k){}
        static void wrongList(kotlin.Lazy<?> lazy,ArrayList<?> list,Timeline timeline,boolean a,
                              Object paging,Object other,Composer c,int i,int j,int k){}
    }
    @Test public void legacyRendererDoesNotNeedAListTransform() {
        assertNull(AdRenderSignature.timelineTransform(Legacy.class,ArrayList.class));
    }
    @Test public void splitRendererMustShareTransformParameters() {
        Method helper=AdRenderSignature.timelineTransform(Helpers.class,ArrayList.class);
        assertEquals("transform",helper.getName());
        for(Method m:Split.class.getDeclaredMethods()){
            assertEquals(-1,AdRenderSignature.composerIndex(m));
            assertEquals(m.getName().equals("renderer")?6:-1,AdRenderSignature.composerIndex(m,helper));
        }
    }
    @Test public void rejectsAmbiguousAndIncompatibleListTransforms() {
        assertEquals(2,assertThrows(CompatibilityFailure.class,
            ()->AdRenderSignature.timelineTransform(Ambiguous.class,ArrayList.class)).matches);
        assertEquals(0,assertThrows(CompatibilityFailure.class,
            ()->AdRenderSignature.timelineTransform(Helpers.class,Object.class)).matches);
    }
}
