// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import me.jxl.kiosk.plugins.PluginHost;
import java.util.*;
import java.util.concurrent.*;
import java.security.SecureRandom;
import java.io.Closeable;
import java.util.regex.*;

/** Cancellable setup, with explicit certificate confirmation and physical approval. */
final class PairingSetup implements Closeable {
    private final PluginHost host;
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(1),r->{Thread t=new Thread(r,"sidecar-setup");t.setDaemon(true);return t;});
    private String address="",run="",pin="",claim="";
    private long epoch,expires;
    private boolean closed,busy,awaitingConfirmation;
    private PanelTls io;
    PairingSetup(PluginHost host){this.host=host;}
    synchronized void configure(String address){
        if(!this.address.equals(address)){cancel();this.address=address;}
    }
    synchronized void event(String event,Map<String,Object> payload){
        if(closed)return;
        String current=Conversation.text(payload.get("run"),128);
        if(event.equals("settings.cancel")&&current.equals(run)){cancel();return;}
        if(event.equals("settings.confirm")&&current.equals(run)&&awaitingConfirmation){
            awaitingConfirmation=false;
            if(!Boolean.TRUE.equals(payload.get("accepted"))){cancel();return;}
            submit(false);return;
        }
        if(!event.equals("settings.button"))return;
        String id=String.valueOf(payload.get("id"));
        if(!id.equals("pairPanel")&&!id.equals("finishPairing"))return;
        if(busy){host.setupResult(current,"error","A setup operation is already running");return;}
        run=current;
        if(id.equals("pairPanel")){
            epoch++;claim="";pin="";awaitingConfirmation=false;busy=true;
            final long generation=epoch;final String target=address;final String active=run;
            host.setupResult(run,"running","Reading the panel certificate");
            worker.execute(()->{
                try {
                    PanelTls connection=new PanelTls();if(!attach(connection,generation))return;
                    String candidate=connection.inspect(target);
                    synchronized(this){if(!valid(generation))return;pin=candidate;busy=false;awaitingConfirmation=true;
                        if(!host.confirmSetup(active,"Verify your panel","Compare this SHA-256 fingerprint with the panel:\n"+candidate+"\nContinue only if every character matches.","Matches"))cancel();}
                }catch(Exception error){fail(generation,"Could not read the panel certificate. Check its address and firmware.");}
            });
        } else {
            if(claim.isEmpty()||System.nanoTime()>expires){host.setupResult(run,"error","Pairing expired. Start again on the panel.");return;}
            submit(true);
        }
    }
    private synchronized void submit(boolean finish){
        if(closed||busy)return;busy=true;
        if(!finish){byte[] random=new byte[32];new SecureRandom().nextBytes(random);StringBuilder h=new StringBuilder();
            for(byte b:random)h.append(String.format(Locale.ROOT,"%02x",b&255));claim=h.toString();expires=System.nanoTime()+120000000000L;}
        final long generation=epoch;final String target=address,expected=pin,nonce=claim,active=run;
        host.setupResult(active,"running",finish?"Completing pairing":"Requesting physical approval");
        worker.execute(()->{
            try {
                PanelTls connection=new PanelTls();if(!attach(connection,generation))return;
                String body=PanelHttp.post(connection,target,expected,finish?"/pair/claim":"/pair/request",nonce);
                Pattern pattern=Pattern.compile(Pattern.quote("{\""+(finish?"credential":"request_code")+"\":\"")+"([a-f0-9]{"+(finish?64:12)+"})"+Pattern.quote("\"}"));
                Matcher match=pattern.matcher(body);if(!match.matches())throw new IllegalArgumentException("Unexpected response");
                synchronized(this){if(!valid(generation))return;busy=false;
                    if(finish){Map<String,Object> saved=new HashMap<>();saved.put("panelPin",expected);saved.put("panelCredential",match.group(1));
                        host.updateSettings(saved);claim="";host.setupResult(active,"success","Panel paired. Save settings with standalone connection enabled and dry run off to connect.");}
                    else host.setupResult(active,"success","Match request "+match.group(1)+" on the panel, tap Approve there, then press Finish pairing here.");
                }
            }catch(Exception error){fail(generation,finish?"Not approved, expired or connection failed. Approve on the panel and retry; if already claimed, forget the host and pair again.":"Could not request pairing. Tap Pair on the panel first, then retry.");}
        });
    }
    private synchronized boolean attach(PanelTls next,long generation){if(!valid(generation)){next.close();return false;}io=next;return true;}
    private boolean valid(long generation){return !closed&&epoch==generation;}
    private synchronized void fail(long generation,String message){if(valid(generation)){busy=false;host.setupResult(run,"error",message);}}
    private synchronized void cancel(){epoch++;worker.getQueue().clear();if(io!=null)io.close();busy=false;awaitingConfirmation=false;claim="";pin="";}
    @Override public void close(){synchronized(this){closed=true;cancel();worker.shutdownNow();}
        try{worker.awaitTermination(1000,TimeUnit.MILLISECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}}
}
