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
  for(PetModel.State current:PetModel.State.values()){
   check(!PetVisibilityPolicy.statusWakes(false,current,PetModel.State.IDLE,true));
   check(PetVisibilityPolicy.statusWakes(true,current,PetModel.State.IDLE,true)==(current!=PetModel.State.IDLE));
   check(PetVisibilityPolicy.statusWakes(true,current,current,true)==(current!=PetModel.State.IDLE&&current!=PetModel.State.FINISHED));
   check(!PetVisibilityPolicy.statusWakes(true,current,current,false));
  }
  check(!PetVisibilityPolicy.statusWakes(true,null,PetModel.State.IDLE,true));
  check(!PetVisibilityPolicy.statusWakes(true,PetModel.State.IDLE,PetModel.State.WORKING,true));
  System.out.println("Automatic hiding and genuine activity wake policy passed");
 }
}
