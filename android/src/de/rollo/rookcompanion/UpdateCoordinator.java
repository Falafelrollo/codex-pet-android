package de.rollo.rookcompanion;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A single application-process update job; listeners belong only to resumed Activities. */
final class UpdateCoordinator {
 static final UpdateSession<GitUpdater.Release> session=new UpdateSession<>();
 private static final Handler main=new Handler(Looper.getMainLooper());
 private static final ExecutorService io=Executors.newSingleThreadExecutor();
 private static final Set<Runnable> listeners=new LinkedHashSet<>();
 static void listen(Runnable callback){listeners.add(callback);callback.run();}
 static void unlisten(Runnable callback){listeners.remove(callback);}
 private static void changed(){for(Runnable listener:new ArrayList<>(listeners))if(listeners.contains(listener))listener.run();}
 static void clear(){session.clear();changed();}
 static void check(Context context){
  if(!session.beginCheck())return;
  Context app=context.getApplicationContext();changed();
  io.submit(()->{try{
   GitUpdater.Release result=GitUpdater.check(app);
   main.post(()->{session.checked(result);changed();});
  }catch(Exception e){failure(e);}});
 }
 static void download(Context context,GitUpdater.Release release){
  if(!session.beginDownload(release))return;
  Context app=context.getApplicationContext();changed();
  io.submit(()->{try{
   GitUpdater.download(app,release);
   main.post(()->{session.downloaded();changed();});
  }catch(Exception e){failure(e);}});
 }
 private static void failure(Exception e){main.post(()->{session.failed(e.getMessage());changed();});}
}
