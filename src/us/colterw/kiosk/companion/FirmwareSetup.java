// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import me.jxl.kiosk.plugins.PluginHost;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.LongSupplier;

/** Settings callbacks and tick run on the plugin owner; network work is isolated. */
final class FirmwareSetup implements Closeable {
    interface Target {
        boolean canUpdate();
        void startUpdate(byte[] image,String digest)throws IOException;
        FirmwareUpload.Phase updatePhase();
        String updateStatus();
        boolean cancelUpdate();
    }
    interface DownloadSource extends Closeable {FirmwareSource.Download fetch(String tag)throws IOException;}
    interface Factory {DownloadSource create();}
    private enum Stage {IDLE,DOWNLOADING,CONFIRM,INSTALLING}
    private final PluginHost host;private final Target target;private final String tag;
    private final Factory factory;private final LongSupplier clock;
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"sidecar-release");t.setDaemon(true);return t;});
    private Stage stage=Stage.IDLE;private String run="";private boolean closed;
    private DownloadSource source;private Future<FirmwareSource.Download> future;
    private FirmwareSource.Download candidate;private long lastProgress,confirmationAt;
    FirmwareSetup(PluginHost host,Target target,String tag){this(host,target,tag,FirmwareSource::new,()->System.nanoTime()/1000000);}
    FirmwareSetup(PluginHost host,Target target,String tag,Factory factory,LongSupplier clock){this.host=host;this.target=target;this.tag=tag;this.factory=factory;this.clock=clock;}
    boolean event(String event,Map<String,Object> payload){
        if(closed)return false;
        String incoming=Conversation.text(payload.get("run"),128);
        if(event.equals("settings.button")&&"updatePanel".equals(payload.get("id"))){
            if(stage!=Stage.IDLE){host.setupResult(incoming,"error","A firmware operation is already running");return true;}
            if(target==null||!target.canUpdate()){host.setupResult(incoming,"error","Panel needs signed-update firmware, a confirmed layout, and an idle connection");return true;}
            try{FirmwareSource.asset(tag,false);}catch(IOException invalid){host.setupResult(incoming,"error","Choose a published firmware version tag first");return true;}
            run=incoming;
            if(!host.setupResult(run,"running","Downloading firmware release "+tag))return true;
            source=factory.create();final DownloadSource task=source;
            future=worker.submit(()->task.fetch(tag));stage=Stage.DOWNLOADING;lastProgress=clock.getAsLong();return true;
        }
        if(stage==Stage.IDLE||!run.equals(incoming))return false;
        if(event.equals("settings.cancel")){cancel();return true;}
        if(event.equals("settings.confirm")&&stage==Stage.CONFIRM){
            if(!Boolean.TRUE.equals(payload.get("accepted"))){cancel();return true;}
            try{
                if(clock.getAsLong()-confirmationAt>=120000||!target.canUpdate())throw new IOException("Panel unavailable");
                target.startUpdate(candidate.image,candidate.release.sha256);candidate=null;stage=Stage.INSTALLING;lastProgress=0;
            }catch(IOException failed){finish("error","Panel changed or confirmation expired; check it before retrying");}
            return true;
        }
        return false;
    }
    void tick(){
        if(closed||stage==Stage.IDLE)return;
        long now=clock.getAsLong();
        if(stage==Stage.DOWNLOADING&&future.isDone()){
            try{
                candidate=future.get();releaseSource();stage=Stage.CONFIRM;confirmationAt=now;
                String details="Install "+tag+" ("+candidate.release.size+" bytes)?\nThe screen restarts and its controls pause during the update.\nSHA-256: "+candidate.release.sha256;
                if(!host.confirmSetup(run,"Update KS Sidecar",details,"Install"))cancel();
            }catch(Exception failed){finish("error","Release download or verification failed; no firmware was sent");}
        }
        if(stage==Stage.CONFIRM&&(now<confirmationAt||now-confirmationAt>=120000)){finish("error","Update confirmation expired; no firmware was sent");return;}
        if(stage==Stage.INSTALLING){
            FirmwareUpload.Phase phase=target.updatePhase();
            if(phase==FirmwareUpload.Phase.VERIFIED){finish("success",target.updateStatus());return;}
            if(phase==null||phase==FirmwareUpload.Phase.FAILED){finish("error",target.updateStatus());return;}
        }
        if(stage!=Stage.IDLE&&now-lastProgress>=3000){
            lastProgress=now;
            String message=stage==Stage.DOWNLOADING?"Downloading firmware release":stage==Stage.CONFIRM?"Waiting for install confirmation":target.updateStatus();
            if(!host.setupResult(run,"running",message))cancel();
        }
    }
    private void releaseSource(){if(source!=null){try{source.close();}catch(IOException ignored){}source=null;}future=null;}
    private void cancel(){
        if(stage==Stage.INSTALLING)target.cancelUpdate();
        if(future!=null)future.cancel(true);releaseSource();candidate=null;stage=Stage.IDLE;
    }
    private void finish(String state,String message){releaseSource();candidate=null;stage=Stage.IDLE;host.setupResult(run,state,message);}
    public void close(){if(closed)return;cancel();closed=true;worker.shutdownNow();}
}
