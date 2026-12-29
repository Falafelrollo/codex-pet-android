package de.rollo.rookcompanion;
final class PcUpdateWaitPolicy {
 interface Poll<T>{T read()throws Exception;}
 interface Clock{long now();}
 interface Sleep{void waitFor(long ms)throws InterruptedException;}
 interface Terminal<T>{boolean done(T value);}
 static <T> T await(Poll<T> poll,Clock clock,Sleep sleep,Terminal<T> terminal,long waitMs)throws InterruptedException{
  long start=clock.now();while(clock.now()-start<waitMs){
   sleep.waitFor(Math.min(1000,Math.max(1,waitMs-(clock.now()-start))));
   try{T next=poll.read();if(terminal.done(next))return next;}
   catch(InterruptedException e){throw e;}catch(Exception ignored){/* status reads only, never repeat a submission */}
  }
  return null;
 }
}
