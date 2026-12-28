package io.github.jared.xlowerseek;

import android.os.*;
import java.lang.reflect.*;
import java.util.*;
import org.luckypray.dexkit.query.matchers.ClassMatcher;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.query.enums.StringMatchType;

/** Filter the common URT list boundary, while X retains layout, pagination and click handling. */
final class AdBlockHook {
    static void install(TargetResolver resolver,RemoteSettings settings)throws Exception {
        AdTimelineFilter filter=new AdTimelineFilter(new ContentTargets.Ads(resolver));
        Class<?> vector=resolver.type("ads.smallImmutableList",ClassMatcher.create()
            .className("kotlinx.collections.immutable.implementations.immutableList.",StringMatchType.StartsWith)
            .addMethod(MethodMatcher.create().name("<init>").paramTypes(Object[].class)),
            type->List.class.isAssignableFrom(type));
        AdImmutableList lists=new AdImmutableList(vector);
        AdPresentation presentation=new AdPresentation(source->{List<?> out=filter.filter((List<?>)source);return out==source?source:lists.copy(out);});
        Class<?> ui=resolver.type("ads.timelineUi",ClassMatcher.create().usingEqStrings(" module=","(entryId=",", sortIndex="));
        MethodMatcher direct=MethodMatcher.create().declaredClass(ui).returnType(void.class);
        Method helper=AdRenderSignature.timelineTransform(ui,vector);
        MethodMatcher[] variants=helper==null?new MethodMatcher[]{direct}:new MethodMatcher[]{
            direct,MethodMatcher.create().returnType(void.class).addInvoke(MethodMatcher.create(helper))
        };
        Method render=resolver.methodAlternatives("ads.timelineRender",
            m->AdRenderSignature.composerIndex(m,helper)>=0,variants);
        int composer=AdRenderSignature.composerIndex(render,helper);
        int list=AdRenderSignature.listIndex(render.getParameterTypes());
        Method mutable=ComposeTargets.mutableState(resolver);
        Object revision=mutable.invoke(null,0);Handler main=new Handler(Looper.getMainLooper());
        boolean[] enabled={settings.feature(Feature.AD_BLOCK)};int[] version={0};
        final int flags=composer+1;
        Hooks.hookMethod(render,new HookCallback(){
            @Override protected void beforeHookedMethod(HookParam p)throws Exception{
                if(Looper.myLooper()!=Looper.getMainLooper()||!(p.args[list] instanceof List))return;
                Reflect.callMethod(revision,"getValue"); // subscribe the active Compose scope to the switch
                Object original=p.args[list],result=presentation.render(original,settings.feature(Feature.AD_BLOCK));
                if(result!=original){p.args[list]=result;p.args[flags]=AdRenderSignature.changedFlags((Integer)p.args[flags],list);}
            }
        });
        settings.addListener(()->main.post(()->{
            boolean next=settings.feature(Feature.AD_BLOCK);
            if(next==enabled[0])return;
            try {
                Reflect.callMethod(revision,"setValue",++version[0]);
                enabled[0]=next;
            } catch(RuntimeException|LinkageError failure) {
                Hooks.logFailure("ad_block",failure);
            }
        }));
    }
}
