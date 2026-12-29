package de.rollo.rookcompanion;

/** Process-wide update state, independent of the Activity lifecycle. Main-thread only. */
final class UpdateSession<T> {
 enum Phase { IDLE, CHECKING, AVAILABLE, UP_TO_DATE, DOWNLOADING, READY, FAILED }
 private Phase phase=Phase.IDLE;
 private T release;
 private String error="";
 Phase phase(){return phase;}
 T release(){return release;}
 String error(){return error;}
 boolean busy(){return phase==Phase.CHECKING||phase==Phase.DOWNLOADING;}
 boolean beginCheck(){
  if(phase!=Phase.IDLE)return false;
  phase=Phase.CHECKING;return true;
 }
 boolean beginDownload(T candidate){
  if(phase!=Phase.AVAILABLE||release!=candidate||candidate==null)return false;
  phase=Phase.DOWNLOADING;return true;
 }
 void checked(T candidate){
  if(phase!=Phase.CHECKING)return;
  release=candidate;phase=candidate==null?Phase.UP_TO_DATE:Phase.AVAILABLE;
 }
 void downloaded(){if(phase==Phase.DOWNLOADING)phase=Phase.READY;}
 void failed(String reason){if(busy()){error=reason==null?"Try again later.":reason;phase=Phase.FAILED;}}
 void clear(){if(!busy()){release=null;error="";phase=Phase.IDLE;}}
}
