package de.rollo.rookcompanion;
final class PetModel {
 static final int COLUMNS=8,CELL_W=192,CELL_H=208;
 enum State {
  IDLE(0,6,0), WALK_RIGHT(1,8,105), WALK_LEFT(2,8,105), WAVE(3,4,150), JUMP(4,5,120),
  FAILED(5,8,180), WAITING(6,6,230), WORKING(7,6,160), REVIEW(8,6,240);
  final int row,frames,ms;
  State(int row,int frames,int ms){this.row=row;this.frames=frames;this.ms=ms;}
 }
 private static final int[] IDLE_TIMING={1680,660,660,840,840,1920};
 static boolean dimensions(int w,int h){return w==COLUMNS*CELL_W&&(h==9*CELL_H||h==11*CELL_H);}
 static int frame(State state,long elapsed){
  if(elapsed<0)elapsed=0;
  if(state==State.IDLE){long duration=0;for(int t:IDLE_TIMING)duration+=t;long t=elapsed%duration;
   for(int i=0;i<IDLE_TIMING.length;i++){if(t<IDLE_TIMING[i])return i;t-=IDLE_TIMING[i];}return 0;}
  return (int)((elapsed/state.ms)%state.frames);
 }
 static long duration(State state){if(state==State.IDLE){long n=0;for(int t:IDLE_TIMING)n+=t;return n;}return state.ms*state.frames;}
 static State fromIndex(int i){State[] s=State.values();return i>=0&&i<s.length?s[i]:State.IDLE;}
 static int clamp(int x,int max){return Math.max(0,Math.min(x,Math.max(0,max)));}
 static int fromRatio(float ratio,int max){if(!Float.isFinite(ratio))ratio=0;return clamp(Math.round(Math.min(1,Math.max(0,ratio))*Math.max(0,max)),max);}
 static float ratio(int value,int max){return max<=0?0:clamp(value,max)/(float)max;}
 static String statusCaption(State state,String activity){
  if(state==null)return "PC offline";
  if(state==State.WORKING){
   if("Using browser".equals(activity)||"Using computer".equals(activity)||"Using tools".equals(activity)||"Thinking".equals(activity)||"Searching the web".equals(activity))return activity;
   return "Working";
  }
  switch(state){case WAITING:return "Waiting";case WAVE:return "Ready";case FAILED:return "Interrupted";default:return "Idle";}
 }
 static String pcCheckLabel(State state){
  if(state==null)return "PC unavailable";
  switch(state){
   case WORKING:return "PC connected: working";
   case WAITING:return "PC connected: waiting for attention";
   case WAVE:return "PC connected: ready";
   case FAILED:return "PC connected: interrupted";
   default:return "PC connected: idle";
  }
 }
 static int size(int dp){return Math.max(48,Math.min(dp,120));}
}
