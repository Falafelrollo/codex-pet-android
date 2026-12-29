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
  System.out.println("Long-press, tap and drag exclusivity checks passed");
 }
}
