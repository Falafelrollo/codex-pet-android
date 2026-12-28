package de.rollo.rookcompanion;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
public final class UpdateProvider extends ContentProvider {
 static final String AUTH="de.rollo.rookcompanion.update";
 static final Uri APK=Uri.parse("content://"+AUTH+"/Codex-Pet-Companion.apk");
 private File file(){return new File(getContext().getCacheDir(),"verified-update.apk");}
 private void check(Uri uri){if(!APK.equals(uri))throw new SecurityException("Unknown update URI");}
 @Override public boolean onCreate(){return true;}
 @Override public String getType(Uri uri){check(uri);return "application/vnd.android.package-archive";}
 @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{check(uri);if(!"r".equals(mode))throw new SecurityException("Read only");return ParcelFileDescriptor.open(file(),ParcelFileDescriptor.MODE_READ_ONLY);}
 @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){check(uri);String[] cols=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;MatrixCursor c=new MatrixCursor(cols);Object[] row=new Object[cols.length];for(int i=0;i<cols.length;i++){if(OpenableColumns.DISPLAY_NAME.equals(cols[i]))row[i]="Codex-Pet-Companion.apk";if(OpenableColumns.SIZE.equals(cols[i]))row[i]=file().length();}c.addRow(row);return c;}
 @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
 @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
