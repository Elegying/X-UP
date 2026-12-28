package io.github.jared.xlowerseek;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.IntSupplier;

/** Shared executor adapter, isolated from Android settings for regression tests. */
final class SeekStepAdapter {
    static int stepIndex(Class<?>[] parameters, Class<?> direction, Class<?> step) {
        int index = parameters.length - 1;
        if (parameters.length < 6 || parameters.length > 16 || parameters[index] != step
                || parameters[index - 1] != direction || direction == step) return -1;
        for (int i = 0; i < index - 1; i++) {
            if (parameters[i] == direction || parameters[i] == step) return -1;
        }
        return index;
    }

    static HookCallback callback(IntSupplier seconds, int index, Object forward, Constructor<?> makeState,
            Constructor<?> makeStep, Method encode, Method decode, Object unit) {
        Field amount = VideoMembers.field(makeStep.getDeclaringClass(), long.class);
        Field state = VideoMembers.field(makeStep.getDeclaringClass(), makeState.getDeclaringClass());
        Field skipped = VideoMembers.field(makeState.getDeclaringClass(), int.class);
        return new HookCallback() {
            @Override protected void beforeHookedMethod(HookParam p) throws ReflectiveOperationException {
                if (p.args[index - 1] != forward || p.args[index] == null || seconds.getAsInt() != 5) return;
                Object oldStep = p.args[index];
                long raw = amount.getLong(oldStep);
                long nativeSeconds = ((Number) decode.invoke(null, raw, unit)).longValue();
                // X uses 10-second units, including multi-unit repeat gestures.
                if (nativeSeconds <= 0 || nativeSeconds > Integer.MAX_VALUE || nativeSeconds % 10 != 0) return;
                // Duration.toLong truncates fractional seconds. Require an exact round trip.
                if (((Number) encode.invoke(null, (int) nativeSeconds, unit)).longValue() != raw) return;
                int adjusted = (int) (nativeSeconds / 2);
                Object oldState = state.get(oldStep);
                if (oldState == null) return;
                int cumulative = Math.toIntExact((long) skipped.getInt(oldState) - nativeSeconds + adjusted);
                long duration = ((Number) encode.invoke(null, adjusted, unit)).longValue();
                p.args[index] = makeStep.newInstance(duration, makeState.newInstance(forward, cumulative));
            }
        };
    }

    private SeekStepAdapter() {}
}
