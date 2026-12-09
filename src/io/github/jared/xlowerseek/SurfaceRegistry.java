package io.github.jared.xlowerseek;
import java.lang.ref.WeakReference;
import java.util.*;

/** A recycled surface belongs only to its latest player; never retain either strongly. */
final class SurfaceRegistry<P,V> {
    /** Two bindings may describe the same player. Never choose between tied different players. */
    static final class Visible<P,V> {
        private int largest;
        P player;
        V view;
        void offer(P candidate,V surface,int area){
            if(area>largest){
                largest=area;
                player=candidate;
                view=surface;
            }else if(area==largest&&candidate!=player){
                player=null;
                view=null;
            }
        }
    }

    private final Map<P,WeakReference<V>> owners=new WeakHashMap<>();
    synchronized void set(P player,V view){
        owners.entrySet().removeIf(e->e.getKey()==player||e.getValue().get()==null||view!=null&&e.getValue().get()==view);
        if(view!=null)owners.put(player,new WeakReference<>(view));
    }
    synchronized void remove(P player){owners.remove(player);}
    synchronized Map<P,WeakReference<V>> snapshot(){return new HashMap<>(owners);}
}
