package de.rollo.rookcompanion;
final class GesturePolicyTest {
 public static void main(String[] args){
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
  System.out.println("Long-press, tap and drag exclusivity checks passed");
 }
}
