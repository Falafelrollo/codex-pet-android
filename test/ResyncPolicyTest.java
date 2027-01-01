package de.rollo.rookcompanion;
final class ResyncPolicyTest {
 public static void main(String[] args)throws Exception{
  ResyncPolicy.Pending pending=new ResyncPolicy.Pending();
  assert !pending.begin();
  // A tap while a poll is running is remembered until that poll finishes.
  pending.request();pending.request();assert pending.waiting()&&pending.begin();
  // Repeated taps during that refresh coalesce; no duplicate queued POST.
  pending.request();assert !pending.waiting()&&!pending.begin();
  pending.finish();pending.request();assert pending.begin();pending.finish();
  pending.request();pending.reset();assert !pending.begin();
  long[] time={0};int[] reads={0};
  String result=ResyncPolicy.await(()->{reads[0]++;if(reads[0]==1)throw new java.io.IOException("transient");return reads[0]>=3?"sampled":"queued";},()->time[0],ms->time[0]+=ms);
  assert result.equals("sampled")&&reads[0]==3;
  time[0]=0;assert ResyncPolicy.await(()->"queued",()->time[0],ms->time[0]+=ms).equals("unavailable")&&time[0]==ResyncPolicy.WAIT_MS;
  time[0]=0;assert ResyncPolicy.await(()->"no_activity",()->time[0],ms->time[0]+=ms).equals("no_activity");
  assert ResyncPolicy.label(PetModel.State.IDLE,"no_activity").contains("no live activity");
  assert ResyncPolicy.label(PetModel.State.IDLE,"target_missing").contains("open Dot");
  assert ResyncPolicy.label(PetModel.State.IDLE,"uia_error").contains("check failed");
  assert ResyncPolicy.label(PetModel.State.IDLE,"unsupported").contains("PC update needed");
  assert ResyncPolicy.label(PetModel.State.IDLE,"unavailable").contains("resync not confirmed");
  assert ResyncPolicy.label(PetModel.State.WORKING,"sampled").contains("refreshed");
  assert ResyncPolicy.label(null,"sampled").equals(PetModel.pcCheckLabel(null));
  // Existing delayed single/double tap distinction remains the same.
  assert GesturePolicy.doubleTap(100,300,300)&&!GesturePolicy.doubleTap(100,401,300);
  System.out.println("Single-tap resync coalescing, polling, status feedback and double-tap separation passed");
 }
}
