// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

import java.io.Closeable;
import java.util.*;
import java.util.concurrent.*;
import me.jxl.kiosk.plugins.PluginHost;

/** Owner-thread settings adapter; cancellation never publishes stale choices. */
final class DiscoverySetup implements Closeable {
    interface Factory {PanelDiscovery create();}
    private final PluginHost host;
    private final Factory factory;
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"sidecar-discovery");t.setDaemon(true);return t;});
    private Future<List<String>> future;
    private PanelDiscovery scan;
    private String run="";
    private boolean canceled,closed;
    private long started;
    DiscoverySetup(PluginHost host){this(host,PanelDiscovery::new);}
    DiscoverySetup(PluginHost host,Factory factory){this.host=host;this.factory=factory;}
    boolean event(String event,Map<String,Object> payload){
        if(closed)return false;
        String current=Conversation.text(payload.get("run"),128);
        if(event.equals("settings.cancel")&&future!=null&&current.equals(run)){cancel();return true;}
        boolean button=event.equals("settings.button")&&"discoverPanels".equals(payload.get("id"));
        boolean refresh=event.equals("settings.choices")&&"discoveredPanel".equals(payload.get("key"));
        if(!button&&!refresh)return false;
        if(future!=null){host.setupResult(current,"error","Discovery is still finishing. Please retry shortly.");return true;}
        run=current;canceled=false;started=System.nanoTime();
        if(!host.setupResult(run,"running","Looking for nearby Sidecar panels"))return true;
        scan=factory.create();final PanelDiscovery active=scan;
        future=worker.submit(active::scan);
        return true;
    }
    void tick(){
        if(closed||future==null)return;
        if(!future.isDone()){
            if(!canceled&&System.nanoTime()-started>20000000000L){
                host.setupResult(run,"error","Discovery timed out. Use the panel's private IPv4 address.");cancel();
            }
            return;
        }
        try{
            List<String> addresses=future.get();
            if(!canceled&&host.setupResult(run,"running","Finishing discovery")){
                String[] ids=addresses.toArray(new String[0]);
                host.setSettingChoices("discoveredPanel",ids,ids);
                host.setupResult(run,"success",ids.length==0?"No compatible panels found. You can enter the panel's private IPv4 address manually.":"Select a discovered panel, leave manual address empty, and save settings. Then verify its fingerprint and pair on the screen.");
            }
        }catch(Exception failed){if(!canceled)host.setupResult(run,"error","Discovery unavailable. Enter the panel's private IPv4 address manually.");}
        finally{scan.close();scan=null;future=null;}
    }
    private void cancel(){canceled=true;if(scan!=null)scan.close();}
    @Override public void close(){
        closed=true;cancel();worker.shutdownNow();
        try{if(!worker.awaitTermination(1500,TimeUnit.MILLISECONDS))throw new IllegalStateException("Discovery worker did not stop");}
        catch(InterruptedException interrupted){Thread.currentThread().interrupt();}
    }
}
