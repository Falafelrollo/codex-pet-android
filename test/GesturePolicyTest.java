package de.rollo.rookcompanion;
final class GesturePolicyTest {
 public static void main(String[] args)throws Exception{
  assert GesturePolicy.hold(true,false,false);
  assert !GesturePolicy.hold(false,false,false);
  assert !GesturePolicy.hold(true,true,false);
  assert !GesturePolicy.hold(true,false,true);
  assert GesturePolicy.tap(true,false,false);
  assert !GesturePolicy.tap(true,true,false);
  assert !GesturePolicy.tap(true,false,true);
  assert !GesturePolicy.tap(false,false,false);
  assert GesturePolicy.move(true,false);
  assert !GesturePolicy.move(true,true);
  assert !GesturePolicy.move(false,false);
  assert GesturePolicy.doubleTap(100,300,300);
  assert !GesturePolicy.doubleTap(100,401,300);
  assert !GesturePolicy.doubleTap(-1,200,300);
  assert !GesturePolicy.doubleTap(200,100,300);
  assert PingFeedback.label("sent").equals("Ping sent to your Dot");
  assert PingFeedback.label("draft_present").contains("draft");
  assert !PingFeedback.label("PRIVATE").contains("PRIVATE");
  long[] time={0}; int[] reads={0};
  String slow=PingWaitPolicy.await(()->{reads[0]++; if(reads[0]==2)throw new java.io.IOException("temporary"); return time[0]>=22000?"sent":"processing";},()->time[0],ms->time[0]+=ms);
  assert slow.equals("sent") && time[0]>=22000 && reads[0]>2;
  time[0]=0;
  assert PingWaitPolicy.await(()->"processing",()->time[0],ms->time[0]+=ms).equals("unconfirmed");
  assert time[0]==PingWaitPolicy.WAIT_MS;
  time[0]=0;
  assert PingWaitPolicy.await(()->"draft_present",()->time[0],ms->time[0]+=ms).equals("draft_present");
  assert time[0]==PingWaitPolicy.POLL_MS;
  System.out.println("Long-press, tap and drag exclusivity checks passed");
 }
}
