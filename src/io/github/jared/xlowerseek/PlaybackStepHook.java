package io.github.jared.xlowerseek;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import org.luckypray.dexkit.query.matchers.ClassMatcher;
import org.luckypray.dexkit.query.matchers.MethodMatcher;

/** Adjust X's native seek executor, including taps inside its current seek burst. */
final class PlaybackStepHook {
    static void install(TargetResolver resolver, RemoteSettings settings) throws Exception {
        Class<?> skipping=resolver.type("video.skip-state",ClassMatcher.create().usingStrings("Skipping(direction=",", skippedSeconds="));
        Class<?> step=resolver.type("video.skip-step",ClassMatcher.create().usingStrings("DoubleTapSkipStep(amount="));
        Class<?> direction=VideoMembers.field(skipping,f->f.getType().isEnum()).getType();
        Object forward=Enum.valueOf(direction.asSubclass(Enum.class),"FORWARD");
        Constructor<?> stateConstructor=VideoMembers.constructor(skipping,direction,int.class);
        Constructor<?> stepConstructor=VideoMembers.constructor(step,long.class,skipping);
        // Locate the direction/step pair by type. X 12.52 added a haptics dependency.
        // On new layouts require a call to the step's duration accessor as a second witness.
        Method execute=resolver.methodAlternatives("video.skip-executor",
            m -> Modifier.isStatic(m.getModifiers()) && m.getReturnType()==boolean.class
                && SeekStepAdapter.stepIndex(m.getParameterTypes(),direction,step)>=0,
            MethodMatcher.create().paramCount(8).returnType(boolean.class).modifiers(Modifier.STATIC),
            MethodMatcher.create().paramCount(6,16).returnType(boolean.class).modifiers(Modifier.STATIC)
                .addInvoke(MethodMatcher.create().declaredClass(step).paramCount(0).returnType(long.class)));
        int stepIndex=SeekStepAdapter.stepIndex(execute.getParameterTypes(),direction,step);
        Class<?> unit=Reflect.findClass("kotlin.time.DurationUnit",resolver.loader);
        Class<?> durationKt=Reflect.findClass("kotlin.time.DurationKt",resolver.loader);
        Class<?> duration=Reflect.findClass("kotlin.time.Duration",resolver.loader);
        Method encode=VideoMembers.method(durationKt,long.class,int.class,unit);
        Method decode=resolver.method("video.duration-seconds",MethodMatcher.create().declaredClass(duration)
            .paramTypes(long.class,unit).returnType(long.class).usingNumbers(Long.MAX_VALUE,Long.MIN_VALUE));
        Object secondsUnit=Enum.valueOf(unit.asSubclass(Enum.class),"SECONDS");
        long probe=((Number)encode.invoke(null,10,secondsUnit)).longValue();
        if(((Number)decode.invoke(null,probe,secondsUnit)).longValue()!=10)throw new IllegalStateException("Duration contract changed");
        Hooks.hookMethod(execute,SeekStepAdapter.callback(()->{
            settings.refresh();return settings.feature(Feature.SEEK_STEP)?settings.seconds:10;
        },stepIndex,forward,stateConstructor,stepConstructor,encode,decode,secondsUnit));
    }
}
