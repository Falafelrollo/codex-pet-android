package de.rollo.rookcompanion;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import java.io.*;
import java.nio.file.*;
final class SpriteAtlas {
 static final long LIMIT=20L*1024*1024;
 private static Bitmap cached;private static long stamp=-1;
 static File file(Context c){return new File(c.getFilesDir(),"pet-atlas.img");}
 static synchronized Bitmap get(Context c){
  File f=file(c);if(!f.isFile())return null;
  if(cached!=null&&stamp==f.lastModified())return cached;
  try{Bitmap bitmap=decode(f);cached=bitmap;stamp=f.lastModified();return bitmap;}catch(Exception e){return null;}
 }
 private static Bitmap decode(File file)throws IOException{
  BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeFile(file.getPath(),bounds);
  if(!PetModel.dimensions(bounds.outWidth,bounds.outHeight)||!("image/png".equals(bounds.outMimeType)||"image/webp".equals(bounds.outMimeType)))
   throw new IOException("Choose a transparent PNG or WebP, 1536 x 1872, 1536 x 2288, 1536 x 3536 or 1536 x 4160 pixels.");
  BitmapFactory.Options actual=new BitmapFactory.Options();actual.inPreferredConfig=Bitmap.Config.ARGB_8888;
  Bitmap b=BitmapFactory.decodeFile(file.getPath(),actual);if(b==null||!b.hasAlpha())throw new IOException("The sprite sheet needs a transparent background.");
  int w=b.getWidth(),h=b.getHeight();
  if((b.getPixel(0,0)>>>24)>16||(b.getPixel(w-1,0)>>>24)>16||(b.getPixel(0,h-1)>>>24)>16||(b.getPixel(w-1,h-1)>>>24)>16)throw new IOException("The sheet's corners must be transparent.");
  for(PetModel.State state:PetModel.State.values())if(PetModel.hasRow(state,h))for(int x=0;x<state.frames;x++){
   boolean visible=false;for(int y=4;y<PetModel.CELL_H&&!visible;y+=8)for(int col=4;col<PetModel.CELL_W;col+=8)
    if((b.getPixel(x*PetModel.CELL_W+col,state.row*PetModel.CELL_H+y)>>>24)>64){visible=true;break;}
   if(!visible)throw new IOException("Required animation frame is empty: "+state.name()+" "+(x+1));
  }
  return b;
 }
 static void importSheet(Context c,Uri uri)throws Exception{
  File target=file(c),tmp=File.createTempFile("sprite-import-",".tmp",c.getFilesDir());
  try{
   try(InputStream in=c.getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(tmp)){
    if(in==null)throw new IOException("Could not read the selected file.");byte[] buffer=new byte[65536];int n;long size=0;
    while((n=in.read(buffer))!=-1){size+=n;if(size>LIMIT)throw new IOException("Sprite sheet exceeds 20 MB.");out.write(buffer,0,n);}out.getFD().sync();
   }
   Bitmap b=decode(tmp);
   try{Files.move(tmp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
   catch(AtomicMoveNotSupportedException e){Files.move(tmp.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);}
   synchronized(SpriteAtlas.class){cached=b;stamp=target.lastModified();}
  }finally{if(tmp.isFile())tmp.delete();}
 }
}
