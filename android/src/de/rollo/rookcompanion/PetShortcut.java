package de.rollo.rookcompanion;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.*;
import android.graphics.drawable.Icon;
import java.util.Collections;
final class PetShortcut {
 static final String ID="imported_pet_home";
 static boolean pin(Context context){return pin(context,false);}
 static boolean pin(Context context,boolean custom){
  ShortcutManager manager=context.getSystemService(ShortcutManager.class);
  if(manager==null||!manager.isRequestPinShortcutSupported())return false;
  Bitmap source=custom?HomeIconStore.get(context):SpriteAtlas.get(context);
  if(source==null)return false;
  Rect bounds;
  if(custom)bounds=new Rect(0,0,source.getWidth(),source.getHeight());else{
  int[] pixels=new int[PetModel.CELL_W*PetModel.CELL_H];
  source.getPixels(pixels,0,PetModel.CELL_W,0,0,PetModel.CELL_W,PetModel.CELL_H);
  int left=PetModel.CELL_W,top=PetModel.CELL_H,right=0,bottom=0;
  for(int y=0;y<PetModel.CELL_H;y++)for(int x=0;x<PetModel.CELL_W;x++){
   if((pixels[y*PetModel.CELL_W+x]>>>24)>16){left=Math.min(left,x);top=Math.min(top,y);right=Math.max(right,x+1);bottom=Math.max(bottom,y+1);}
  }
  if(left>=right||top>=bottom)return false;
  bounds=new Rect(left,top,right,bottom);}
  Bitmap icon=Bitmap.createBitmap(432,432,Bitmap.Config.ARGB_8888);
  Canvas canvas=new Canvas(icon);int background=0xff172345;if(custom&&(source.getPixel(0,0)>>>24)==255)background=source.getPixel(0,0);canvas.drawColor(background);
  float scale=276f/Math.max(bounds.width(),bounds.height());
  float width=bounds.width()*scale,height=bounds.height()*scale;
  RectF target=new RectF((432-width)/2,(432-height)/2,(432+width)/2,(432+height)/2);
  Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setFilterBitmap(custom);canvas.drawBitmap(source,bounds,target,paint);
  ShortcutInfo shortcut=new ShortcutInfo.Builder(context,ID)
    .setShortLabel("My pet").setLongLabel("Codex Pet Companion")
    .setIcon(Icon.createWithAdaptiveBitmap(icon))
    .setIntent(new Intent(context,MainActivity.class).setAction(Intent.ACTION_VIEW))
    .build();
  for(ShortcutInfo pinned:manager.getPinnedShortcuts())if(ID.equals(pinned.getId()))return manager.updateShortcuts(Collections.singletonList(shortcut));
  return manager.requestPinShortcut(shortcut,null);
 }
}
