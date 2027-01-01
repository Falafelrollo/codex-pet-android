package de.rollo.rookcompanion;
public final class PetVisibilityPolicyTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  long sleep=PetModel.SLEEP_AFTER_MS,hide=PetVisibilityPolicy.HIDE_AFTER_IDLE_MS;
  check(hide==720000);
  check(PetVisibilityPolicy.nextDelay(true,0)==sleep);
  check(PetVisibilityPolicy.nextDelay(true,sleep-1)==1);
  check(PetVisibilityPolicy.nextDelay(true,sleep)==600000);
  check(PetVisibilityPolicy.nextDelay(false,sleep)==-1);
  check(!PetVisibilityPolicy.hideDue(true,sleep));
  check(!PetVisibilityPolicy.hideDue(true,hide-1));
  check(PetVisibilityPolicy.hideDue(true,hide));
  check(!PetVisibilityPolicy.hideDue(false,hide+10000));
  check(PetVisibilityPolicy.nextDelay(true,hide)==1);
  check(PetVisibilityPolicy.DEFAULT_IDLE_SECONDS==120&&PetVisibilityPolicy.DEFAULT_HIDE_SECONDS==600);
  check(PetVisibilityPolicy.validSeconds(5)&&PetVisibilityPolicy.validSeconds(7200));
  check(!PetVisibilityPolicy.validSeconds(4)&&!PetVisibilityPolicy.validSeconds(7201));
  check(PetVisibilityPolicy.millis(Integer.MIN_VALUE)==5000&&PetVisibilityPolicy.millis(Integer.MAX_VALUE)==7200000);
  check(PetVisibilityPolicy.durationLabel(5).equals("5 sec"));
  check(PetVisibilityPolicy.durationLabel(60).equals("1 min"));
  check(PetVisibilityPolicy.durationLabel(125).equals("2 min 5 sec"));
  check(PetVisibilityPolicy.isTimerKey("idle_sleep_seconds")&&PetVisibilityPolicy.isTimerKey("sleep_hide_seconds")&&!PetVisibilityPolicy.isTimerKey("pet_sleep"));
  for(int idle:new int[]{5,30,120,7200})for(int asleep:new int[]{5,45,600,7200}){
   long a=PetVisibilityPolicy.millis(idle),b=PetVisibilityPolicy.millis(asleep);
   check(!PetModel.shouldSleep(true,true,true,a-1,idle));
   check(PetModel.shouldSleep(true,true,true,a,idle));
   check(!PetModel.shouldSleep(false,true,true,a,idle)&&!PetModel.shouldSleep(true,false,true,a,idle)&&!PetModel.shouldSleep(true,true,false,a,idle));
   check(PetVisibilityPolicy.nextDelay(true,0,idle,asleep)==a);
   check(PetVisibilityPolicy.nextDelay(true,a-1,idle,asleep)==1);
   check(PetVisibilityPolicy.nextDelay(true,a,idle,asleep)==b);
   check(PetVisibilityPolicy.nextDelay(true,a+b-1,idle,asleep)==1);
   check(!PetVisibilityPolicy.hideDue(true,a+b-1,idle,asleep)&&PetVisibilityPolicy.hideDue(true,a+b,idle,asleep));
   check(!PetVisibilityPolicy.hideDue(false,a+b,idle,asleep)&&PetVisibilityPolicy.nextDelay(false,a,idle,asleep)==-1);
  }
  // Existing idle period is re-evaluated, rather than reset, when a duration changes.
  check(PetVisibilityPolicy.nextDelay(true,25000,30,10)==5000);
  check(PetVisibilityPolicy.nextDelay(true,25000,10,10)==1);
  check(PetVisibilityPolicy.hideDue(true,25000,10,10)&&!PetVisibilityPolicy.hideDue(true,25000,30,10));
  for(PetModel.State current:PetModel.State.values()){
   check(!PetVisibilityPolicy.statusWakes(false,current,PetModel.State.IDLE,true));
   check(PetVisibilityPolicy.statusWakes(true,current,PetModel.State.IDLE,true)==(current!=PetModel.State.IDLE));
   check(PetVisibilityPolicy.statusWakes(true,current,current,true)==(current!=PetModel.State.IDLE&&current!=PetModel.State.FINISHED));
   check(!PetVisibilityPolicy.statusWakes(true,current,current,false));
  }
  check(!PetVisibilityPolicy.statusWakes(true,null,PetModel.State.IDLE,true));
  check(!PetVisibilityPolicy.statusWakes(true,PetModel.State.IDLE,PetModel.State.WORKING,true));
  System.out.println("Configurable idle/sleep timing, bounds, auto-hiding and genuine activity wake policy passed");
 }
}
