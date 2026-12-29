package de.rollo.rookcompanion;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One authenticated PC update request at a time; survives settings rotation. */
final class PcUpdateCoordinator {
 static final UpdateSession<PcUpdateClient.Offer> session=new UpdateSession<>();
 static int reportedVersion;
 private static final Handler main=new Handler(Looper.getMainLooper());
 private static final ExecutorService io=Executors.newSingleThreadExecutor();
 private static final Set<Runnable> listeners=new LinkedHashSet<>();
 static void listen(Runnable callback){listeners.add(callback);callback.run();}
 static void unlisten(Runnable callback){listeners.remove(callback);}
 private static void changed(){for(Runnable listener:new ArrayList<>(listeners))if(listeners.contains(listener))listener.run();}
 static void clear(){session.clear();changed();}
 static void check(String url,String token){
  if(!session.beginCheck())return;reportedVersion=0;changed();
  io.submit(()->{try{
   PcUpdateClient.Result result=PcUpdateClient.check(url,token);
   main.post(()->{reportedVersion=result.version;
    if("available".equals(result.state)&&result.offer!=null)session.checked(result.offer);
    else if("up_to_date".equals(result.state))session.checked(null);
    else session.failed(PcUpdateClient.failure(result.state));changed();});
  }catch(Exception e){failure();}});
 }
 static void install(PcUpdateClient.Offer offer){
  if(!session.beginDownload(offer))return;changed();
  io.submit(()->{try{
   PcUpdateClient.Result result=PcUpdateClient.install(offer);
   main.post(()->{reportedVersion=result.version;
    if("installed".equals(result.state)&&result.version==offer.version)session.downloaded();
    else session.failed(PcUpdateClient.failure(result.state));changed();});
  }catch(Exception e){failure();}});
 }
 private static void failure(){main.post(()->{session.failed(PcUpdateClient.failure("unconfirmed"));changed();});}
}
