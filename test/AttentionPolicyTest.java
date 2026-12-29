package de.rollo.rookcompanion;
final class AttentionPolicyTest {
 public static void main(String[] args){
  assert AttentionPolicy.visible(true,true,true,true,true,false);
  for(int i=0;i<5;i++){boolean[] flags={true,true,true,true,true};flags[i]=false;assert !AttentionPolicy.visible(flags[0],flags[1],flags[2],flags[3],flags[4],false);}
  assert !AttentionPolicy.visible(true,true,true,true,true,true);
  assert AttentionPolicy.x(0,80,180,360)==0;
  assert AttentionPolicy.x(280,80,180,360)==180;
  assert AttentionPolicy.y(0,80,55,600,6)==86;
  assert AttentionPolicy.y(200,80,55,600,6)==139;
  assert AttentionPolicy.y(520,80,55,600,6)==459;
  assert AttentionPolicy.y(0,80,55,100,6)==45;
  System.out.println("Attention visibility, dismissal and positioning checks passed");
 }
}
