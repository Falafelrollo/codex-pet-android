package de.rollo.rookcompanion;
import java.io.IOException;
final class PingWaitPolicy {
 // The PC request expires after 20s; allow extra time to retrieve its result.
 static final long WAIT_MS=25000, POLL_MS=900;
 interface Poll { String read() throws Exception; }
 interface Clock { long now(); }
 interface Sleep { void pause(long ms) throws InterruptedException; }
 static String await(Poll poll,Clock clock,Sleep sleep)throws Exception{
  long deadline=clock.now()+WAIT_MS;
  while(true){
   long remaining=deadline-clock.now();if(remaining<=0)break;
   sleep.pause(Math.min(POLL_MS,remaining));
   try{
    String state=poll.read();
    if(!"queued".equals(state)&&!"processing".equals(state))return state;
   }catch(IOException transientRead){
    // A temporary connection failure cannot tell us whether the POST was sent.
    // Retry only the idempotent result read within the same bounded window.
   }
  }
  return "unconfirmed";
 }
}
