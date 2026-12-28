package io.github.jared.xlowerseek;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;

/** Known URT list boundaries; Compose may omit the default-argument mask. */
final class AdRenderSignature {
    static int composerIndex(Method method) {
        return composerIndex(method.getModifiers(),method.getReturnType(),method.getParameterTypes());
    }

    static int composerIndex(int modifiers,Class<?> result,Class<?>[] p) {
        int list=listIndex(p);
        if(list<0||p[list+3]!=boolean.class)return -1;
        return composerTail(modifiers,result,p,list);
    }

    // X 12.52 split the renderer from the URT helpers. Follow the unique list transform,
    // whose input and output share the list interface implemented by our replacement.
    static Method timelineTransform(Class<?> ui,Class<?> vector) {
        List<Method> methods=Arrays.asList(ui.getDeclaredMethods());
        // Leave both unique and ambiguous legacy matches to the original resolver.
        if(methods.stream().anyMatch(m->composerIndex(m)>=0))return null;
        return CompatibilitySelection.unique("ads.timelineTransform",methods,method->{
            Class<?>[] p=method.getParameterTypes();
            return Modifier.isStatic(method.getModifiers())&&p.length==2&&p[1].isEnum()
                &&List.class.isAssignableFrom(p[0])&&p[0].isAssignableFrom(vector)
                &&method.getReturnType()==p[0];
        });
    }

    static int composerIndex(Method method,Method transform) {
        if(transform==null||method.getDeclaringClass()==transform.getDeclaringClass())return composerIndex(method);
        Class<?>[] p=method.getParameterTypes(),inputs=transform.getParameterTypes();
        int list=listIndex(p);
        // Only a proven caller of the transform may omit the second boolean.
        if(list<0||p[list]!=inputs[0]||p[list+1]!=inputs[1])return -1;
        return composerTail(method.getModifiers(),method.getReturnType(),p,list);
    }

    private static int composerTail(int modifiers,Class<?> result,Class<?>[] p,int list) {
        if(!Modifier.isStatic(modifiers)||result!=void.class||list<0)return -1;
        // The Lazy-prefixed 12.42 boundary has one changed mask after R8 optimization.
        int minMasks=list==1?1:2;
        for(int masks=minMasks;masks<=3;masks++) {
            int composer=p.length-masks-1;
            if(composer<=list+3||!p[composer].getName().equals("androidx.compose.runtime.Composer"))continue;
            boolean valid=true;
            for(int i=composer+1;i<p.length;i++)if(p[i]!=int.class)valid=false;
            if(valid)return composer;
        }
        return -1;
    }

    static int listIndex(Class<?>[] p) {
        if(p.length<=8)return -1;
        int index=p[0].getName().equals("kotlin.Lazy")?1:0;
        return List.class.isAssignableFrom(p[index])&&p[index+1].isEnum()
            &&p[index+2]==boolean.class?index:-1;
    }
    static int changedFlags(int flags,int listIndex) {
        int shift=3*listIndex;
        // The force bit always stays at bit zero, even when Lazy occupies slot zero.
        return (flags&~(14<<shift))|(4<<shift)|1;
    }
}
