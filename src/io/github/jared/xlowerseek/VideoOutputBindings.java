package io.github.jared.xlowerseek;

import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;
import org.luckypray.dexkit.query.enums.StringMatchType;
import org.luckypray.dexkit.query.matchers.ClassMatcher;
import org.luckypray.dexkit.query.matchers.MethodMatcher;

/** X 12.50 can bind a raw Surface without calling the ExoPlayer view setters.
 * Read the current owner on each visible sample because X recycles output views. */
final class VideoOutputBindings {
    private final Map<View,Method> views=Collections.synchronizedMap(new WeakHashMap<>());
    private final Map<Class<?>,Optional<Field>> owners=new HashMap<>();
    private final Class<?> exo;

    VideoOutputBindings(TargetResolver resolver,Class<?> exo)throws Exception {
        this.exo=exo;
        track(resolver,TextureView.class,"getVideoSurface");
        track(resolver,SurfaceView.class,"getVideoOutput");
        track(resolver,FrameLayout.class,"getActiveSurfaceView");
    }

    private void track(TargetResolver resolver,Class<?> base,String getter)throws Exception {
        Class<?> type;
        try {
            ClassMatcher matcher=ClassMatcher.create()
                .className("com.x.media.playback.videooutput.",StringMatchType.StartsWith)
                .addMethod(MethodMatcher.create().name(getter).paramCount(0));
            if(base==FrameLayout.class)matcher.addFieldForType(exo);
            type=resolver.type("video.output."+getter,matcher,base::isAssignableFrom);
        } catch(CompatibilityFailure absent){
            if(absent.matches!=0)throw absent;
            return; // Older X uses the original ExoPlayer setters.
        }
        Method read=type.getDeclaredMethod(getter);
        read.setAccessible(true);
        Hooks.hookAllConstructors(type,new HookCallback(){
            @Override protected void afterHookedMethod(HookParam p){
                if(!p.hasThrowable())views.put((View)p.thisObject,read);
            }
        });
    }

    private Optional<Field> owner(Class<?> type){
        try{return Optional.of(VideoMembers.field(type,exo));}
        catch(CompatibilityFailure unsupported){return Optional.empty();}
    }

    void collect(List<Map.Entry<Object,WeakReference<View>>> out){
        Map<View,Method> snapshot;
        synchronized(views){snapshot=new HashMap<>(views);}
        for(Map.Entry<View,Method> entry:snapshot.entrySet()){
            View view=entry.getKey();
            if(!view.isAttachedToWindow()||!view.isShown())continue;
            try {
                Object output=entry.getValue().invoke(view);
                if(output==null)continue;
                if(view instanceof FrameLayout){
                    if(!(output instanceof SurfaceView))continue;
                    Object container=view;view=(View)output;output=container;
                }
                Field field=owners.computeIfAbsent(output.getClass(),this::owner).orElse(null);
                Object player=field==null?null:field.get(output);
                if(player!=null)out.add(new AbstractMap.SimpleImmutableEntry<>(player,new WeakReference<>(view)));
            } catch(ReflectiveOperationException|RuntimeException ignored){
                // A detached or unsupported output must not suppress other visible surfaces.
            }
        }
    }
}
