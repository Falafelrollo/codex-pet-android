package de.rollo.rookcompanion;
final class PetVisibilityPolicy {
 static final String IDLE_SECONDS="idle_sleep_seconds",HIDE_SECONDS="sleep_hide_seconds";
 static final int DEFAULT_IDLE_SECONDS=120,DEFAULT_HIDE_SECONDS=600,MIN_SECONDS=5,MAX_SECONDS=120*60;
 static final long HIDE_AFTER_SLEEP_MS=DEFAULT_HIDE_SECONDS*1000L;
 static final long HIDE_AFTER_IDLE_MS=PetModel.SLEEP_AFTER_MS+HIDE_AFTER_SLEEP_MS;
 static boolean validSeconds(int seconds){return seconds>=MIN_SECONDS&&seconds<=MAX_SECONDS;}
 static int boundedSeconds(int seconds){return Math.max(MIN_SECONDS,Math.min(MAX_SECONDS,seconds));}
 static long millis(int seconds){return boundedSeconds(seconds)*1000L;}
 static String durationLabel(int seconds){
  int value=boundedSeconds(seconds),minutes=value/60,remainder=value%60;
  return minutes==0?remainder+" sec":minutes+" min"+(remainder==0?"":" "+remainder+" sec");
 }
 static boolean isTimerKey(String key){return IDLE_SECONDS.equals(key)||HIDE_SECONDS.equals(key);}
 static boolean hideDue(boolean enabled,long idleMs){return hideDue(enabled,idleMs,DEFAULT_IDLE_SECONDS,DEFAULT_HIDE_SECONDS);}
 static boolean hideDue(boolean enabled,long idleMs,int idleSeconds,int hideSeconds){
  return enabled&&idleMs>=millis(idleSeconds)+millis(hideSeconds);
 }
 static long nextDelay(boolean enabled,long idleMs){return nextDelay(enabled,idleMs,DEFAULT_IDLE_SECONDS,DEFAULT_HIDE_SECONDS);}
 static long nextDelay(boolean enabled,long idleMs,int idleSeconds,int hideSeconds){
  long elapsed=Math.max(0,idleMs),sleep=millis(idleSeconds);
  if(elapsed<sleep)return sleep-elapsed;
  return enabled?Math.max(1,sleep+millis(hideSeconds)-elapsed):-1;
 }
 static boolean statusWakes(boolean connected,PetModel.State current,PetModel.State previous,boolean hidden){
  return connected&&current!=null&&current!=PetModel.State.IDLE&&(current!=previous||(hidden&&current!=PetModel.State.FINISHED));
 }
}
