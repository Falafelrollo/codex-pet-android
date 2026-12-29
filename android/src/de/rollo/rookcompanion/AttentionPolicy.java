package de.rollo.rookcompanion;
final class AttentionPolicy {
 static boolean visible(boolean attached,boolean screen,boolean enabled,boolean connected,boolean waiting,boolean dismissed){return attached&&screen&&enabled&&connected&&waiting&&!dismissed;}
 static int x(int petX,int petWidth,int bubbleWidth,int screenWidth){return Math.max(0,Math.min(petX+petWidth/2-bubbleWidth/2,Math.max(0,screenWidth-bubbleWidth)));}
 static int y(int petY,int petHeight,int bubbleHeight,int screenHeight,int gap){
  int candidate=petY-gap-bubbleHeight;
  if(candidate<0)candidate=petY+petHeight+gap;
  return Math.max(0,Math.min(candidate,Math.max(0,screenHeight-bubbleHeight)));
 }
}
