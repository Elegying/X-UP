package io.github.jared.xlowerseek;

import android.os.Looper;
import android.util.Log;
import java.lang.reflect.*;
import java.util.Map;
import java.util.WeakHashMap;
import org.luckypray.dexkit.query.matchers.MethodMatcher;

/** Gives eligible list/quote presenters the current host's native translation state. */
final class PostTranslationBridge {
    private final Map<Object,Object[]> arguments=java.util.Collections.synchronizedMap(new WeakHashMap<>());
    private final ThreadLocal<Object> eligibleModel=new ThreadLocal<>();
    private final RemoteSettings settings;
    private final NativeTranslationTargets targets;
    private final Class<?> scribe;
    private final Method scope,startGroup,endGroup,remembered,remember,language,listRender;
    private final Constructor<?> listConstructor;
    private final int[] mapping;
    private final Field[] fields;
    private boolean warned;

    private PostTranslationBridge(TargetResolver resolver,RemoteSettings settings)throws Exception {
        this.settings=settings;targets=new NativeTranslationTargets(resolver);
        scope=ComposeTargets.rememberedScope(resolver);
        Class<?>[] nativeParams=targets.nativeConstructor.getParameterTypes();scribe=nativeParams[3];
        Class<?> composer=Class.forName("androidx.compose.runtime.Composer",false,resolver.loader);
        listRender=resolver.method("translation.listPresenter",MethodMatcher.create().returnType(targets.grokRender.getReturnType())
            .paramCount(1,2).usingEqStrings("grok_translations_poll_translation_is_enabled","grok_translations_post_auto_translation_is_enabled"),
            method->NativeTranslationTargets.presenterSignature(method,composer)&&method.getDeclaringClass()!=targets.grokRender.getDeclaringClass()&&listConstructor(method.getDeclaringClass(),nativeParams)!=null);
        listConstructor=listConstructor(listRender.getDeclaringClass(),nativeParams);
        if(listConstructor==null)throw new NoSuchMethodException("List translation constructor");
        mapping=NativeTranslationTargets.listMapping(nativeParams.length);
        // Read live fields as before. Capture only dependencies that X consumes during construction.
        Class<?>[] listTypes=listConstructor.getParameterTypes();
        fields=new Field[listTypes.length];
        for(int i=0;i<fields.length;i++){
            if(i==fields.length-2||nativeParams.length==12&&(i==6||i==7))continue;
            fields[i]=ContentTargets.onlyField(listRender.getDeclaringClass(),listTypes[i]);
        }
        startGroup=NativeTranslationTargets.composerCall(resolver,targets.grokRender,void.class,int.class);
        endGroup=NativeTranslationTargets.composerCall(resolver,targets.grokRender,void.class,boolean.class);
        remembered=NativeTranslationTargets.composerCall(resolver,targets.grokRender,Object.class);
        remember=NativeTranslationTargets.composerCall(resolver,targets.grokRender,void.class,Object.class);
        ContentDataClass canonical=ContentTargets.data(resolver,"CanonicalPost(id=");
        Method canonicalLanguage=ContentTargets.getter(resolver,"postLanguage",canonical.type,canonical.field("language",String.class));
        language=nativeParams[1].getMethod(canonicalLanguage.getName());
        if(language.getReturnType()!=String.class)throw new NoSuchMethodException("Post language");
        Method translatable=ContentTargets.getter(resolver,"postTranslatable",canonical.type,canonical.field("isTranslatable",boolean.class));
        Class<?> contextual=ContentTargets.model(resolver,"ContextualPost(canonicalPost=");
        for(Class<?> type:new Class<?>[]{canonical.type,contextual}){
            Method method=type.getMethod(translatable.getName());
            if(method.getReturnType()!=boolean.class)throw new NoSuchMethodException("Post translation eligibility");
            Hooks.hookMethod(method,new HookCallback(){
                @Override protected void afterHookedMethod(HookParam p){if(!p.hasThrowable()&&eligibleModel.get()==p.thisObject)p.setResult(true);}
            });
        }
    }
    private static Constructor<?> listConstructor(Class<?> type,Class<?>[] nativeParams){
        Constructor<?> result=null;
        for(Constructor<?> constructor:type.getDeclaredConstructors()){
            Class<?>[] p=constructor.getParameterTypes();
            if(NativeTranslationTargets.listParametersMatch(p,nativeParams)){
                if(result!=null)return null;result=constructor;
            }
        }
        return result;
    }
    static void install(TargetResolver resolver,RemoteSettings settings)throws Exception {
        PostTranslationBridge bridge=new PostTranslationBridge(resolver,settings);
        Hooks.hookMethod(bridge.listConstructor,new HookCallback(){
            @Override protected void afterHookedMethod(HookParam p){
                // Some 12.50 dependencies are consumed in the constructor without a backing field.
                if(p.hasThrowable())return;
                Object[] captured=new Object[bridge.fields.length];
                for(int i=0;i<captured.length;i++)if(bridge.fields[i]==null)captured[i]=p.args[i];
                bridge.arguments.put(p.thisObject,captured);
            }
        });
        Hooks.hookMethod(bridge.listRender,new HookCallback(){
            @Override protected void afterHookedMethod(HookParam p)throws Throwable {
                if(p.hasThrowable()||p.getResult()!=null||Looper.myLooper()!=Looper.getMainLooper())return;
                bridge.render(p);
            }
        });
    }
    private void render(HookCallback.HookParam p)throws Throwable {
        if(!settings.translate||settings.feature(Feature.LOCAL_TEXT)||!settings.feature(Feature.NATIVE_TRANSLATE))return;
        Object[] list=arguments.get(p.thisObject);
        if(list==null||!scribe.isInstance(fields[2].get(p.thisObject)))return;
        Object model=fields[1].get(p.thisObject);
        if(!PostTranslationPolicy.eligible((String)language.invoke(model),(String)Reflect.callMethod(model,"getText")))return;
        Object composer=p.args[0];startGroup.invoke(composer,0x58555031);Object previous=eligibleModel.get();
        try{
            Object coroutineScope=scope.invoke(null,composer);
            Object presenter=remembered.invoke(composer);
            if(!targets.grokRender.getDeclaringClass().isInstance(presenter)){
                Class<?>[] types=targets.nativeConstructor.getParameterTypes();
                Object[] args=new Object[types.length];
                for(int i=0;i<mapping.length;i++)args[mapping[i]]=fields[i]==null?list[i]:fields[i].get(p.thisObject);
                args[2]=NativeTranslationTargets.adaptScope(types[2],scope.getReturnType(),coroutineScope);
                presenter=targets.nativeConstructor.newInstance(args);remember.invoke(composer,presenter);
            }
            eligibleModel.set(model);
            Object state=targets.grokRender.getParameterCount()==1
                ?targets.grokRender.invoke(presenter,composer):targets.grokRender.invoke(presenter,composer,0);
            if(settings.translate)p.setResult(state);
        }catch(Throwable error){
            if(!warned){warned=true;Log.w("XLowerSeek","List translation bridge unavailable; original retained",error);}
        }finally{
            if(previous==null)eligibleModel.remove();else eligibleModel.set(previous);endGroup.invoke(composer,false);
        }
    }
}
