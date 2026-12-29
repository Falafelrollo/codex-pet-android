package de.rollo.rookcompanion;
import android.graphics.*;
/** Pixel-aligned animated props drawn around the user's own imported sprite. No bundled pet art. */
final class PetEffects {
 private static final int DARK=0xff16233e,BLUE=0xff6489de,LIGHT=0xffc7e4ff,WHITE=0xffeef7ff,MINT=0xff86e8c2;
 private static void box(Canvas c,Paint p,int color,float x,float y,float w,float h){p.setColor(color);c.drawRect(x,y,x+w,y+h,p);}
 private static void panel(Canvas c,Paint p,float x,float y,float w,float h){box(c,p,DARK,x,y,w,h);box(c,p,BLUE,x+3,y+3,w-6,h-6);box(c,p,DARK,x+6,y+6,w-12,h-12);}
 private static void z(Canvas c,Paint p,int x,int y,int size){box(c,p,LIGHT,x,y,size,3);box(c,p,LIGHT,x,y+size-3,size,3);int n=size/3;for(int k=0;k<n;k++)box(c,p,LIGHT,x+size-3-3*k,y+3*k,3,3);}
 static void draw(Canvas c,Bitmap atlas,Rect source,RectF target,Paint bitmap,PetModel.State state,int frame){
  c.save();c.translate(target.left,target.top);c.scale(target.width()/192f,target.height()/208f);
  Paint p=new Paint();p.setAntiAlias(false);p.setFilterBitmap(false);
  RectF body=new RectF(15,22,177,198);
  if(state==PetModel.State.SLEEPING){body.set(24,38,168,194);c.save();c.rotate(-12,96,132);c.drawBitmap(atlas,source,body,bitmap);c.restore();}
  else c.drawBitmap(atlas,source,body,bitmap);
  switch(state){
   case THINKING:{
    panel(c,p,111,8,72,34);box(c,p,BLUE,107,39,9,8);box(c,p,LIGHT,102,49,6,6);
    for(int k=0;k<3;k++)box(c,p,k<=frame/2?WHITE:BLUE,124+k*15,21,8,8);break;
   }
   case RESEARCHING:{
    int x=118+(frame<3?frame:5-frame)*5,y=23+(frame%3)*3;
    panel(c,p,x,y,40,40);box(c,p,LIGHT,x+9,y+8,22,3);box(c,p,LIGHT,x+8,y+12,3,14);box(c,p,BLUE,x+30,y+35,10,9);box(c,p,DARK,x+34,y+42,13,16);box(c,p,LIGHT,x+34,y+42,5,13);break;
   }
   case CODING:{
    panel(c,p,99,19,85,49);box(c,p,BLUE,105,25,73,6);
    box(c,p,MINT,111,39,9,4);box(c,p,MINT,117,43,9,4);box(c,p,MINT,111,47,9,4);
    int end=132+frame*6;box(c,p,LIGHT,132,46,end-132+4,4);if(frame%2==0)box(c,p,MINT,end,43,4,9);break;
   }
   case SUBAGENTS:{
    Rect mini=new Rect(0,0,192,208);
    for(int n=0;n<3;n++){int x=26+n*57,y=4+((frame+n)%3)*5;c.drawBitmap(atlas,mini,new RectF(x,y,x+44,y+48),bitmap);}
    break;
   }
   case COMPACTING:{
    for(int k=0;k<3;k++){int y=14+13*k-(frame>=3?Math.min(frame-2,k)*5:0);box(c,p,DARK,120+k*3,y,56,30);box(c,p,WHITE,123+k*3,y+3,50,24);box(c,p,BLUE,128+k*3,y+8,35,3);box(c,p,BLUE,128+k*3,y+15,27,3);}
    break;
   }
   case SLEEPING:{
    z(c,p,113,52-frame*3,12);z(c,p,137,31-frame*3,18);if(frame>=2)z(c,p,164,9+(5-frame)*2,18);break;
   }
   case UPDATE_AVAILABLE:{
    int y=19-(frame<3?frame:5-frame)*5;panel(c,p,120,8,63,59);
    box(c,p,MINT,148,y,8,29);box(c,p,MINT,143,y+5,18,8);box(c,p,MINT,138,y+10,28,5);
    box(c,p,LIGHT,134,54,34,4);break;
   }
   case FINISHED:{
    panel(c,p,123,8,61,44);int a=frame/2;
    box(c,p,MINT,134,27,6,6);if(a>=1){box(c,p,MINT,140,33,6,6);box(c,p,MINT,146,27,6,6);}
    if(a>=2){box(c,p,MINT,152,21,6,6);box(c,p,MINT,158,15,6,6);}break;
   }
   case CELEBRATE:{
    for(int k=0;k<8;k++){int x=14+(k*29)%164;int y=9+((frame*11+k*13)%58);int color=k%3==0?MINT:k%3==1?0xffffd168:LIGHT;box(c,p,color,x+(frame%2)*2,y,4+(k%2)*2,4);}
    break;
   }
   default:break;
  }
  c.restore();
 }
}
