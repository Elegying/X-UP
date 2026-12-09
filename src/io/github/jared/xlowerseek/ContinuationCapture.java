package io.github.jared.xlowerseek;

/** Validate typed captures even when R8 erases their constructor parameter declarations. */
final class ContinuationCapture {
    static Object state(Object[] args,Class<?> state,Class<?> function1,Class<?> function0) {
        Object result=null;int states=0,actions=0,fallbacks=0;
        for(Object value:args) {
            if(state.isInstance(value)){result=value;states++;}
            if(function1.isInstance(value))actions++;
            if(function0.isInstance(value))fallbacks++;
        }
        return states==1&&actions==1&&fallbacks==1?result:null;
    }
    // Only the verified gesture constructor in 12.50 captures two Function1 callbacks.
    // Keep the stricter runtime count for erased R8 constructors on earlier versions.
    static Object state(Class<?>[] signature,Object[] args,Class<?> state,Class<?> action,Class<?> fallback) {
        if(java.util.Arrays.equals(signature,new Class<?>[]{float.class,action,action,fallback,state}))
            return args.length==5&&action.isInstance(args[1])&&(args[2]==null||action.isInstance(args[2]))
                &&fallback.isInstance(args[3])&&state.isInstance(args[4])?args[4]:null;
        return state(args,state,action,fallback);
    }
    private ContinuationCapture(){}
}
