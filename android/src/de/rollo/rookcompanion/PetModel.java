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
 // Even a non-animated temporary reaction must expire and restore its base frame.
 static long redrawDelay(State state,boolean animate,long remainingTemporaryMs){
  if(animate)return state==State.IDLE?100:64;
  return remainingTemporaryMs>0?remainingTemporaryMs:-1;
 }
 static long duration(State state){if(state==State.IDLE){long n=0;for(int t:IDLE_TIMING)n+=t;return n;}return state.ms*state.frames;}
 static State fromIndex(int i){State[] s=State.values();return i>=0&&i<s.length?s[i]:State.IDLE;}
 static int clamp(int x,int max){return Math.max(0,Math.min(x,Math.max(0,max)));}
 static int fromRatio(float ratio,int max){if(!Float.isFinite(ratio))ratio=0;return clamp(Math.round(Math.min(1,Math.max(0,ratio))*Math.max(0,max)),max);}
 static float ratio(int value,int max){return max<=0?0:clamp(value,max)/(float)max;}
 static String statusCaption(State state,String activity){return statusCaption(state,activity,"");}
 static String statusCaption(State state,String activity,String detail){
  if(state==null)return "PC offline";
  if(state!=State.WORKING)return "";
  boolean known="Using browser".equals(activity)||"Using computer".equals(activity)||"Using tools".equals(activity)||"Thinking".equals(activity)||"Searching the web".equals(activity)||"Working".equals(activity);
  if(!known)return "";
  if(detail!=null){
   String d=detail.trim();
   if(!d.isEmpty()&&d.length()<=80&&!d.matches(".*[\\p{Cntrl}].*")&&!d.contains("/")&&!d.contains("@")&&!d.contains("\\")&&!d.matches(".*[A-Za-z0-9_-]{32,}.*")&&!d.equalsIgnoreCase("Working")&&!d.equalsIgnoreCase("Idle")&&!d.equalsIgnoreCase("Waiting")&&!d.equalsIgnoreCase("Ready")&&!d.equalsIgnoreCase("Interrupted"))return d;
  }
  return "Working".equals(activity)?"":activity;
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
