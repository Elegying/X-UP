package io.github.jared.xlowerseek;

import android.os.*;
import android.util.Log;
import java.lang.ref.WeakReference;
import java.lang.reflect.*;
import java.util.*;
import org.luckypray.dexkit.query.enums.StringMatchType;
import org.luckypray.dexkit.query.enums.UsingType;
import org.luckypray.dexkit.query.matchers.*;

/** Defaults new threads to latest; host selection/state is reused for a live switch. */
final class ReplySortHook {
    static boolean repositoryConstructor(Class<?>[] p,Class<?> sort) {
        List<Class<?>> params=Arrays.asList(p);
        int index=params.indexOf(sort);
        if(index<1||index!=params.lastIndexOf(sort)||p[index-1]!=long.class)return false;
        if(p.length==6||p.length==7&&p[6]==boolean.class)return index==3;
        if(p.length==11)return p[0]==boolean.class&&index==6&&p[10]==boolean.class;
        // Expanded repositories can gain injected dependencies and trailing switches.
        // Keep the postId/sort pair, leading flag and both groups of reference parameters.
        if(index<6||p[0]!=boolean.class||p[p.length-1]!=boolean.class)return false;
        int flags=p.length-1;
        while(flags>index+1&&p[flags-1]==boolean.class)flags--;
        if(flags-index-1<3)return false;
        for(int i=1;i<flags;i++)if(i!=index-1&&p[i].isPrimitive())return false;
        return true;
    }
    static Constructor<?> repositoryTarget(Class<?> type,Class<?> sort) {
        return CompatibilitySelection.unique("replies.constructor",Arrays.asList(type.getDeclaredConstructors()),
            c->repositoryConstructor(c.getParameterTypes(),sort));
    }
    // The saveable renderer delegates to a controlled renderer. A post that already
    // owns its sort state can call the latter directly without running the initializer.
    static int controlledActionIndex(Method method,Class<?> sort) {
        if(!Modifier.isStatic(method.getModifiers())||method.getReturnType()!=void.class)return -1;
        Class<?>[] p=method.getParameterTypes();
        if(p.length!=7||p[0]!=String.class||!p[1].getName().equals("kotlin.jvm.functions.Function0")
                ||!p[2].getName().equals("kotlin.jvm.functions.Function1")||p[3]!=sort
                ||!p[4].getName().equals("androidx.compose.ui.Modifier")
                ||!p[5].getName().equals("androidx.compose.runtime.Composer")||p[6]!=int.class)return -1;
        return 2;
    }
    private static Method controlledRenderer(TargetResolver resolver,Method render,Class<?> sort) {
        try {
            return resolver.method("replies.controlledRender",MethodMatcher.create().returnType(void.class)
                .paramCount(7).addCaller(MethodMatcher.create(render)),m->controlledActionIndex(m,sort)>=0);
        }catch(CompatibilityFailure absent){
            if(absent.matches!=0)throw absent;
            return null; // Earlier renderers may own the entire control.
        }
    }
    static void install(TargetResolver resolver,RemoteSettings settings)throws Exception {
        Class<?> sort=resolver.type("replies.sort",ClassMatcher.create().usingEqStrings("Recency","Relevance","Likes"),Class::isEnum);
        Object recency=sort.getField("Recency").get(null),relevance=sort.getField("Relevance").get(null);
        Method initializer=resolver.method("replies.stateInitializer",MethodMatcher.create().name("invoke").paramCount(0).returnType(Object.class)
            .addUsingField(new UsingFieldMatcher(sort.getField("Relevance"),UsingType.Read)),
            method->!Modifier.isStatic(method.getModifiers()));
        Method render=resolver.method("replies.sortRender",MethodMatcher.create().returnType(void.class)
            .paramTypes("int","androidx.compose.runtime.Composer","androidx.compose.ui.Modifier","java.lang.String",
                "kotlin.jvm.functions.Function0","kotlin.jvm.functions.Function1","boolean")
            .addInvoke(MethodMatcher.create().declaredClass(initializer.getDeclaringClass()).name("<init>")),
            method->Modifier.isStatic(method.getModifiers()));
        Method controlled=controlledRenderer(resolver,render,sort);
        Class<?> repository=resolver.type("replies.repository",ClassMatcher.create()
            .className("com.x.repositories.post.",StringMatchType.StartsWith)
            .addMethod(MethodMatcher.create().name("<init>").paramCount(6,255)),type->{
                for(Constructor<?> c:type.getDeclaredConstructors()){
                    Class<?>[] p=c.getParameterTypes();if(repositoryConstructor(p,sort))return true;
                }return false;
            });
        Constructor<?> constructor=repositoryTarget(repository,sort);
        int sortIndex=Arrays.asList(constructor.getParameterTypes()).indexOf(sort);
        Class<?> stateType=ComposeTargets.mutableState(resolver).getReturnType();
        Method read=Reflect.findMethodExact(stateType,"getValue");
        Handler main=new Handler(Looper.getMainLooper());
        ThreadLocal<Object> rendering=new ThreadLocal<>();
        Map<Object,WeakReference<Object>> states=Collections.synchronizedMap(new WeakHashMap<>());
        final WeakReference<?>[] active={new WeakReference<>(null)};
        Hooks.hookMethod(render,new HookCallback(){
            protected void beforeHookedMethod(HookParam p){if(Looper.myLooper()==Looper.getMainLooper()){rendering.set(p.args[5]);active[0]=new WeakReference<>(p.args[5]);}}
            protected void afterHookedMethod(HookParam p){rendering.remove();}
        });
        if(controlled!=null){
            int actionIndex=controlledActionIndex(controlled,sort);
            Hooks.hookMethod(controlled,new HookCallback(){
                protected void afterHookedMethod(HookParam p){
                    // A nested call wraps the same action and writes its own saveable state.
                    if(p.hasThrowable()||Looper.myLooper()!=Looper.getMainLooper()||rendering.get()!=null)return;
                    Object action=p.args[actionIndex];
                    if(action==null||!sort.isInstance(p.args[actionIndex+1]))return;
                    states.remove(action);
                    active[0]=new WeakReference<>(action);
                }
            });
        }
        Hooks.hookMethod(constructor,new HookCallback(){
            protected void beforeHookedMethod(HookParam p){
                settings.refresh();if(!settings.latest)return;
                if(sort.isInstance(p.args[sortIndex])){p.args[sortIndex]=recency;Log.i("XLowerSeek","replySort initial=Recency");}
            }
        });
        Hooks.hookMethod(initializer,new HookCallback(){
            protected void afterHookedMethod(HookParam p){
                if(p.hasThrowable()||rendering.get()==null||!stateType.isInstance(p.getResult()))return;
                Object state=p.getResult();
                // R8 may regroup this lambda; inspect its typed result instead of a case number.
                if(Reflect.callMethod(state,"getValue")!=relevance)return;
                states.put(rendering.get(),new WeakReference<>(state));
                if(settings.latest)Reflect.callMethod(state,"setValue",recency);
            }
        });
        Hooks.hookMethod(read,new HookCallback(){
            protected void afterHookedMethod(HookParam p){
                Object action=rendering.get();
                if(!p.hasThrowable()&&action!=null&&sort.isInstance(p.getResult()))states.put(action,new WeakReference<>(p.thisObject));
            }
        });
        final boolean[] last={settings.latest};
        settings.addListener(()->main.post(()->{
            if(last[0]==settings.latest)return;last[0]=settings.latest;
            Object action=active[0].get();if(action==null)return;
            Object mode=settings.latest?recency:relevance;
            try{
                Reflect.callMethod(action,"invoke",mode);
                WeakReference<Object> ref=states.get(action);Object state=ref==null?null:ref.get();
                if(state!=null)Reflect.callMethod(state,"setValue",mode);
                Log.i("XLowerSeek","replySort live="+mode);
            }catch(RuntimeException|LinkageError failure){Hooks.logFailure("reply_sort",failure);}
        }));
    }
}
