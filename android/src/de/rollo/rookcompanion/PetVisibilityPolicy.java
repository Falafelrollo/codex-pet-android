package de.rollo.rookcompanion;
final class PetVisibilityPolicy {
 static final long HIDE_AFTER_SLEEP_MS=10*60*1000L;
 static final long HIDE_AFTER_IDLE_MS=PetModel.SLEEP_AFTER_MS+HIDE_AFTER_SLEEP_MS;
 static boolean hideDue(boolean enabled,long idleMs){return enabled&&idleMs>=HIDE_AFTER_IDLE_MS;}
 static long nextDelay(boolean enabled,long idleMs){
  if(idleMs<PetModel.SLEEP_AFTER_MS)return Math.max(1,PetModel.SLEEP_AFTER_MS-idleMs);
  return enabled?Math.max(1,HIDE_AFTER_IDLE_MS-idleMs):-1;
 }
 static boolean statusWakes(boolean connected,PetModel.State current,PetModel.State previous,boolean hidden){
  return connected&&current!=null&&current!=PetModel.State.IDLE&&(current!=previous||(hidden&&current!=PetModel.State.FINISHED));
 }
}
