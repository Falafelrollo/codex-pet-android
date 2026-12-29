package de.rollo.rookcompanion;
import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import java.io.*;
import java.nio.file.*;
final class HomeIconStore {
 static final int LIMIT=5*1024*1024,MAX_SIDE=8192,MAX_PIXELS=32*1024*1024;
 static File file(Context c){return new File(c.getFilesDir(),"custom-home-icon.png");}
 static Bitmap get(Context c){File f=file(c);return f.isFile()?BitmapFactory.decodeFile(f.getPath()):null;}
 static boolean valid(int w,int h,String type){return w>0&&h>0&&w<=MAX_SIDE&&h<=MAX_SIDE&&(long)w*h<=MAX_PIXELS&&("image/png".equals(type)||"image/jpeg".equals(type)||"image/webp".equals(type));}
 static void importIcon(Context c,Uri uri)throws Exception{
  File input=File.createTempFile("icon-input-",".tmp",c.getFilesDir()),output=File.createTempFile("icon-output-",".tmp",c.getFilesDir());
  try{
   try(InputStream in=c.getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(input)){
    if(in==null)throw new IOException("Image not available");
    byte[] buffer=new byte[32768];int total=0,n;while((n=in.read(buffer))!=-1){total+=n;if(total>LIMIT)throw new IOException("Choose a picture under 5 MB");out.write(buffer,0,n);}
   }
   BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;BitmapFactory.decodeFile(input.getPath(),options);
   if(!valid(options.outWidth,options.outHeight,options.outMimeType))throw new IOException("Choose a valid PNG, JPEG or WebP under 32 megapixels");
   options.inJustDecodeBounds=false;options.inSampleSize=1;while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>1024)options.inSampleSize*=2;
   options.inPreferredConfig=Bitmap.Config.ARGB_8888;Bitmap bitmap=BitmapFactory.decodeFile(input.getPath(),options);
   if(bitmap==null)throw new IOException("Could not decode image");
   try(FileOutputStream out=new FileOutputStream(output)){if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("Could not store icon");out.getFD().sync();}
   try{Files.move(output.toPath(),file(c).toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(output.toPath(),file(c).toPath(),StandardCopyOption.REPLACE_EXISTING);}
  }finally{if(input.exists())input.delete();if(output.exists())output.delete();}
 }
}
