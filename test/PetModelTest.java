package de.rollo.rookcompanion;
public final class PetModelTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args){
  check(PetModel.dimensions(1536,1872));check(PetModel.dimensions(1536,2288));check(!PetModel.dimensions(1536,1800));check(!PetModel.dimensions(500,500));
  int count=0;for(PetModel.State s:PetModel.State.values()){count+=s.frames;for(long x=-5;x<20000;x+=17){int f=PetModel.frame(s,x);check(f>=0&&f<s.frames);check((f+1)*192<=1536);check((s.row+1)*208<=1872);}}
  check(count==57);check(PetModel.frame(PetModel.State.IDLE,0)==0);check(PetModel.frame(PetModel.State.IDLE,1680)==1);
  check(PetModel.fromRatio(.5f,100)==50);check(PetModel.fromRatio(2f,100)==100);check(PetModel.fromRatio(-1f,100)==0);check(PetModel.fromRatio(Float.NaN,100)==0);
  check(PetModel.redrawDelay(PetModel.State.IDLE,false,0)==-1);
  check(PetModel.redrawDelay(PetModel.State.WAVE,false,599)==599);
  check(PetModel.redrawDelay(PetModel.State.JUMP,false,1)==1);
  check(PetModel.redrawDelay(PetModel.State.IDLE,true,0)==100);
  check(PetModel.redrawDelay(PetModel.State.WORKING,true,0)==64);
  check(PetModel.clamp(30,0)==0);check(PetModel.size(10)==48);check(PetModel.size(160)==120);
  check(PetModel.pcCheckLabel(null).equals("PC unavailable"));
  check(PetModel.pcCheckLabel(PetModel.State.IDLE).equals("PC connected: idle"));
  check(PetModel.pcCheckLabel(PetModel.State.WORKING).equals("PC connected: working"));
  check(PetModel.pcCheckLabel(PetModel.State.WAITING).equals("PC connected: waiting for attention"));
  check(PetModel.pcCheckLabel(PetModel.State.WAVE).equals("PC connected: ready"));
  check(PetModel.pcCheckLabel(PetModel.State.FAILED).equals("PC connected: interrupted"));
  check(PetModel.statusCaption(PetModel.State.WORKING,"Using browser").equals("Using browser"));
  check(PetModel.statusCaption(PetModel.State.WORKING,"Using browser","Verifying status text").equals("Verifying status text"));
  check(PetModel.statusCaption(PetModel.State.WORKING,"Using browser","https://private.example").equals("Using browser"));
  check(PetModel.statusCaption(PetModel.State.WORKING,"Using browser","Read C:/private/file").equals("Using browser"));
  check(PetModel.statusCaption(PetModel.State.IDLE,"Using browser","Verifying status text").isEmpty());
  check(PetModel.statusCaption(PetModel.State.WORKING,"Working","Working").isEmpty());
  check(PetModel.statusCaption(PetModel.State.WORKING,"PRIVATE conversation text").isEmpty());
  check(PetModel.statusCaption(PetModel.State.WORKING,"Working").isEmpty());
  check(PetModel.statusCaption(PetModel.State.IDLE,"Using browser").isEmpty());
  check(PetModel.statusCaption(PetModel.State.WAITING,"").isEmpty());
  check(PetModel.statusCaption(PetModel.State.WAVE,"").isEmpty());
  check(PetModel.statusCaption(PetModel.State.FAILED,"").isEmpty());
  check(PetModel.statusCaption(null,"Using browser").equals("PC offline"));
  System.out.println("57-frame layout, timing, position and size checks passed");
 }
}
