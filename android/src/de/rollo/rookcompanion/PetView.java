package de.rollo.rookcompanion;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
final class PetView extends View {
 private Bitmap atlas;
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG),pillPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final TextPaint labelPaint=new TextPaint(Paint.ANTI_ALIAS_FLAG);
 private String caption="";
 private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
 static int captionHeight(Context c){return Math.round(21*c.getResources().getDisplayMetrics().density);}
 static float captionTextSize(Context c){return Math.min(12f*c.getResources().getDisplayMetrics().density,10.5f*c.getResources().getDisplayMetrics().scaledDensity);}
 static int captionWidth(Context c,String label){
  float density=c.getResources().getDisplayMetrics().density;
  TextPaint p=new TextPaint();p.setTextSize(captionTextSize(c));p.setTypeface(Typeface.DEFAULT);
  return Math.round(Math.min(148*density,p.measureText(label)+14*density));
 }
 void setCaption(String value){String v=value==null?"":value;if(!caption.equals(v)){caption=v;setContentDescription(v.isEmpty()?"Animated companion pet":"Animated companion pet, "+v);invalidate();}}
 private void drawCaption(Canvas c,float top){
  if(caption.isEmpty())return;
  labelPaint.setTextSize(captionTextSize(getContext()));labelPaint.setTypeface(Typeface.DEFAULT);labelPaint.setColor(0xffe6edff);
  String text=TextUtils.ellipsize(caption,labelPaint,Math.max(1,getWidth()-dp(14)),TextUtils.TruncateAt.END).toString();
  float width=Math.min(getWidth(),labelPaint.measureText(text)+dp(12)),left=(getWidth()-width)/2f;
  float y=top+dp(1),height=dp(18);
  pillPaint.setColor(0xea20242c);c.drawRoundRect(left,y,left+width,y+height,dp(9),dp(9),pillPaint);
  labelPaint.setTextAlign(Paint.Align.CENTER);Paint.FontMetrics fm=labelPaint.getFontMetrics();
  c.drawText(text,getWidth()/2f,y+height/2f-(fm.ascent+fm.descent)/2f,labelPaint);
 }
 private final Rect src=new Rect();private final RectF dst=new RectF();
 private PetModel.State base=PetModel.State.IDLE,temporary;private long baseAt=SystemClock.uptimeMillis(),tempAt,tempEnd;
 private boolean animate=true,enabled=true;
 PetView(Context c){super(c);reload();setContentDescription("Animated companion pet");}
 void reload(){atlas=SpriteAtlas.get(getContext());invalidate();}
 void setAnimate(boolean value){animate=value;invalidate();}
 void setRenderEnabled(boolean value){enabled=value;invalidate();}
 void setBase(PetModel.State state){if(state!=base){base=state;baseAt=SystemClock.uptimeMillis();invalidate();}}
 void play(PetModel.State state,int repeat){temporary=state;tempAt=SystemClock.uptimeMillis();tempEnd=tempAt+PetModel.duration(state)*Math.max(1,repeat);invalidate();}
 void clearTemporary(){temporary=null;invalidate();}
 @Override protected void onDraw(Canvas c){
  super.onDraw(c);if(atlas==null||!enabled)return;
  long now=SystemClock.uptimeMillis();if(temporary!=null&&now>=tempEnd)temporary=null;
  PetModel.State state=temporary==null?base:temporary;long clock=temporary==null?baseAt:tempAt;
  boolean extra=!PetModel.hasRow(state,atlas.getHeight());
  PetModel.State sprite=extra?PetModel.fallback(state):state;
  int i=animate?PetModel.frame(sprite,now-clock):0;
  src.set(i*PetModel.CELL_W,sprite.row*PetModel.CELL_H,(i+1)*PetModel.CELL_W,(sprite.row+1)*PetModel.CELL_H);
  float spriteHeight=Math.max(1,getHeight()-(caption.isEmpty()?0:captionHeight(getContext())));
  float scale=Math.min(getWidth()/(float)PetModel.CELL_W,spriteHeight/(float)PetModel.CELL_H);
  float w=scale*PetModel.CELL_W,h=scale*PetModel.CELL_H;dst.set((getWidth()-w)/2,(spriteHeight-h)/2,(getWidth()+w)/2,(spriteHeight+h)/2);
  paint.setFilterBitmap(false);if(extra)PetEffects.draw(c,atlas,src,dst,paint,state,animate?PetModel.frame(state,now-clock):0);else c.drawBitmap(atlas,src,dst,paint);drawCaption(c,spriteHeight);
  if(enabled&&isShown()&&getWindowVisibility()==VISIBLE){
   long delay=PetModel.redrawDelay(state,animate,temporary==null?0:tempEnd-now);
   if(delay>=0)postInvalidateDelayed(delay);
  }
 }
 @Override protected void onWindowVisibilityChanged(int v){super.onWindowVisibilityChanged(v);if(v==VISIBLE)invalidate();}
}
