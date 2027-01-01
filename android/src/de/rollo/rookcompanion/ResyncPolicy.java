package de.rollo.rookcompanion;
import java.io.IOException;

final class ResyncPolicy {
 // Only GET result reads are retried; the single POST is never repeated.
 static final long WAIT_MS=4000,POLL_MS=350;
 interface Poll { String read()throws Exception; }
 interface Clock { long now(); }
 interface Sleep { void pause(long ms)throws InterruptedException; }
 static String await(Poll poll,Clock clock,Sleep sleep)throws Exception{
  long start=clock.now();
  while(clock.now()-start<WAIT_MS){
   sleep.pause(Math.min(POLL_MS,Math.max(1,WAIT_MS-(clock.now()-start))));
   try{
    String state=poll.read();
    if("sampled".equals(state)||"no_activity".equals(state)||"target_missing".equals(state)||"ambiguous".equals(state)||"header_unrecognized".equals(state)||"uia_error".equals(state)||"sample_error".equals(state))return state;
    if(!"queued".equals(state))return "unavailable";
   }catch(IOException transientRead){/* Read-only retry; do not resend request. */}
  }
  return "unavailable";
 }
 // UI-thread request coalescing while a periodic status fetch is in progress.
 static final class Pending {
  private boolean pending,inFlight;
  void request(){if(!inFlight)pending=true;}
  boolean begin(){boolean take=pending;pending=false;if(take)inFlight=true;return take;}
  void finish(){inFlight=false;}
  void reset(){pending=false;inFlight=false;}
  boolean waiting(){return pending;}
 }
 static String label(PetModel.State state,String result){
  String status=PetModel.pcCheckLabel(state);
  if(state==null)return status;
  if("sampled".equals(result))return status+" (refreshed)";
  if("no_activity".equals(result))return state==PetModel.State.IDLE?status+" (no live activity)":status+" (watcher checked)";
  if("target_missing".equals(result))return status+" (open Dot on PC)";
  if("ambiguous".equals(result))return status+" (multiple Dot views)";
  if("header_unrecognized".equals(result))return status+" (activity unrecognized)";
  if("uia_error".equals(result)||"sample_error".equals(result))return status+" (watcher check failed)";
  if("unsupported".equals(result))return status+" (PC update needed)";
  return status+" (resync not confirmed)";
 }
}
