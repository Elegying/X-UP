package io.github.jared.xlowerseek;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.*;import java.util.*;import java.util.concurrent.atomic.AtomicInteger;
public final class SeekStepAdapterTest {
 enum Direction{FORWARD,BACKWARD}
 public static class State{public Direction renamedDirection;public int cumulative;public State(Direction d,int total){renamedDirection=d;cumulative=total;}}
 public static class Step{public long duration;public State state;public Step(long amount,State state){duration=amount;this.state=state;}}
 public static long encode(int seconds,String unit){return seconds*2000000000L;}
 public static long decode(long raw,String unit){return raw/2000000000L;}
 static int checks;static void check(boolean ok){checks++;if(!ok)throw new AssertionError("seek step "+checks);}
 static class Chain implements XposedInterface.Chain {
  Object[] args=new Object[8];int calls;Step result;
  Chain(Direction d,int increment,int nativeTotal){this(d,increment,nativeTotal,8);}
  Chain(Direction d,int increment,int nativeTotal,int count){args=new Object[count];args[count-2]=d;args[count-1]=new Step(encode(increment,"s"),new State(d,nativeTotal));}
  public Executable getExecutable(){try{return SeekStepAdapterTest.class.getDeclaredMethod("check",boolean.class);}catch(Exception e){throw new RuntimeException(e);}}
  public Object getThisObject(){return null;}public List<Object> getArgs(){return Arrays.asList(args);}public Object getArg(int i){return args[i];}
  public Object proceed(){return proceed(args);}public Object proceed(Object[] a){calls++;result=(Step)a[a.length-1];return true;}
  public Object proceedWith(Object o){return proceed();}public Object proceedWith(Object o,Object[] a){return proceed(a);}
 }
 static HookCallback hook(AtomicInteger seconds,int index)throws Exception{
  return SeekStepAdapter.callback(seconds::get,index,Direction.FORWARD,State.class.getConstructor(Direction.class,int.class),Step.class.getConstructor(long.class,State.class),SeekStepAdapterTest.class.getMethod("encode",int.class,String.class),SeekStepAdapterTest.class.getMethod("decode",long.class,String.class),"s");
 }
 public static void main(String[] args)throws Throwable{
  AtomicInteger seconds=new AtomicInteger(5);
  HookCallback hook=hook(seconds,7);
  for(int n:new int[]{6,8,9,10,16}){
   Class<?>[] params=new Class<?>[n];Arrays.fill(params,Object.class);params[n-2]=Direction.class;params[n-1]=Step.class;
   int index=SeekStepAdapter.stepIndex(params,Direction.class,Step.class);check(index==n-1);
   Chain chain=new Chain(Direction.FORWARD,10,25,n);chain.args[0]="untouched";Hooks.intercept(chain,hook(seconds,index));
   check(chain.calls==1&&chain.result.state.cumulative==20&&decode(chain.result.duration,"s")==5);
   check(chain.args[0].equals("untouched"));
   params[0]=Direction.class;check(SeekStepAdapter.stepIndex(params,Direction.class,Step.class)==-1);
   params[0]=Step.class;check(SeekStepAdapter.stepIndex(params,Direction.class,Step.class)==-1);
   params[0]=Object.class;params[n-2]=Object.class;check(SeekStepAdapter.stepIndex(params,Direction.class,Step.class)==-1);
  }
  check(SeekStepAdapter.stepIndex(new Class<?>[0],Direction.class,Step.class)==-1);
  int total=0;
  for(int n=1;n<=6;n++){Chain c=new Chain(Direction.FORWARD,10,total+10);Hooks.intercept(c,hook);check(c.calls==1);check(decode(c.result.duration,"s")==5);total=c.result.state.cumulative;check(total==n*5);}
  Chain repeated=new Chain(Direction.FORWARD,20,total+20);Hooks.intercept(repeated,hook);check(decode(repeated.result.duration,"s")==10);check(repeated.result.state.cumulative==total+10);
  seconds.set(10);Chain live=new Chain(Direction.FORWARD,10,total+10);Hooks.intercept(live,hook);check(live.result==live.args[7]);check(live.result.state.cumulative==total+10);
  seconds.set(5);Chain back=new Chain(Direction.BACKWARD,10,20);Hooks.intercept(back,hook);check(back.result==back.args[7]);
  Chain idle=new Chain(Direction.FORWARD,10,10);idle.args[7]=null;Hooks.intercept(idle,hook);check(idle.result==null&&idle.calls==1);
  Chain unknown=new Chain(Direction.FORWARD,7,7);Hooks.intercept(unknown,hook);check(unknown.result==unknown.args[7]);
  Chain fractional=new Chain(Direction.FORWARD,10,10);((Step)fractional.args[7]).duration++;
  Hooks.intercept(fractional,hook);check(fractional.result==fractional.args[7]);
  Chain absent=new Chain(Direction.FORWARD,10,10);((Step)absent.args[7]).state=null;
  Hooks.intercept(absent,hook);check(absent.result==absent.args[7]);
  System.out.println("SeekStepAdapter: "+checks+" assertions passed (initial, continuation, repeated units, live settings, backward, idle)");
 }
}
