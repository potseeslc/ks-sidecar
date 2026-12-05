// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.LongSupplier;

/** Lifecycle owner. HA calls remain on the plugin worker, never the socket callback. */
final class DirectSidecar implements Closeable, FirmwareSetup.Target {
    interface Transport extends Closeable {
        void connect(String address,String pin,String credential)throws Exception;
        boolean send(String text);
        void close();
    }
    interface Factory {Transport create(PanelConnection.Listener listener);}
    private final String address,pin,credential;
    private final Factory factory;private final LongSupplier clock;
    private final ExecutorService connector=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"sidecar-connect");t.setDaemon(true);return t;});
    private Transport connection;
    // One unacknowledged tap; no disconnected queue and no retries.
    static final class PendingIntent {
        final SidecarIntent intent;final long generation,receivedAt;
        PendingIntent(SidecarIntent intent,long generation,long receivedAt){this.intent=intent;this.generation=generation;this.receivedAt=receivedAt;}
    }
    private PendingIntent pendingIntent;
    private boolean intentClaimed;
    private String intentResult;
    synchronized PendingIntent pollIntent(){
        if(!ready||pendingIntent==null||intentClaimed)return null;
        intentClaimed=true;return pendingIntent;
    }
    synchronized boolean currentIntent(PendingIntent request){
        return ready&&!closed&&intentResult==null&&pendingIntent==request&&request.generation==generation&&clock.getAsLong()-request.receivedAt<5000;
    }
    synchronized void completeIntent(PendingIntent request,String result){
        if(pendingIntent!=request||request.generation!=generation||!ready)return;
        if(!Arrays.asList("accepted","failed","unavailable").contains(result))throw new IllegalArgumentException("Invalid result");
        intentResult=clock.getAsLong()-request.receivedAt>=5000?"unavailable":result;
    }
    private void clearIntent(){pendingIntent=null;intentClaimed=false;intentResult=null;}
    private SidecarMenu menu=SidecarMenu.parse(null);
    private boolean layoutV2,confirmTiles;
    synchronized boolean confirmTilesReady(){return ready&&configAcked&&confirmTiles;}
    synchronized boolean layoutV2Ready(){return ready&&configAcked&&layoutV2;}
    private boolean menuSupported,configSent,configAcked,ackSupported,levelSupported,musicSupported,artSupported,clockSupported;
    private FirmwareUpload upload;
    private long uploadGeneration;
    private boolean updateSupported;
    public synchronized void startUpdate(byte[] image,String digest)throws IOException {
        if(!canUpdate())
            throw new IOException("Panel is not ready for a firmware update");
        upload=new FirmwareUpload(image,digest);uploadGeneration=generation;
        artwork=null;lastStates="";lastMusic="";lastVoice="";
    }
    public synchronized boolean canUpdate(){
        return !closed&&ready&&configAcked&&ackSupported&&updateSupported&&pendingIntent==null&&
            (upload==null||upload.phase()==FirmwareUpload.Phase.FAILED||upload.phase()==FirmwareUpload.Phase.VERIFIED);
    }
    public synchronized FirmwareUpload.Phase updatePhase(){return upload==null?null:upload.phase();}
    public synchronized String updateStatus(){return upload==null?"No firmware update":upload.status();}
    public boolean cancelUpdate(){
        Transport old;
        synchronized(this){
            if(upload==null||!upload.active())return false;
            // Once finish is sent the panel may already have committed. Keep monitoring/rebooting.
            if(upload.phase()==FirmwareUpload.Phase.FINISH||upload.phase()==FirmwareUpload.Phase.REBOOT)return false;
            old=detach(clock.getAsLong(),"Firmware transfer canceled");
        }
        if(old!=null)old.close();return true;
    }
    private boolean uploadOwnsTransport(){
        return upload!=null&&uploadGeneration==generation&&upload.phase()!=FirmwareUpload.Phase.FAILED&&upload.phase()!=FirmwareUpload.Phase.VERIFIED;
    }
    private ArtworkWorker.Image image;
    private ArtworkFrames artwork;
    private long lastArt,artStarted,configAt,lastClock;
    private SidecarClock clockSettings=new SidecarClock(Collections.emptyMap());
    synchronized void clockSettings(SidecarClock settings){clockSettings=settings;lastClock=0;}
    private Map<String,Object> music=Collections.emptyMap();
    private String lastMusic="";
    synchronized void music(Map<String,Object> snapshot){music(snapshot,null);}
    synchronized void music(Map<String,Object> snapshot,ArtworkWorker.Image next){
        music=new HashMap<>(snapshot);
        if(image!=next){image=next;artwork=next==null?null:next.frames();artStarted=0;lastArt=0;}
        if(artwork!=null)music.put("art_id",artwork.id());
    }
    private long lastLevel;
    private String lastStates="";
    private long generation,sequence,lastReply,lastHeartbeat,started,retryAt,readyAt,replySequence=-1;
    private int backoff=1000;private boolean closed,opened,ready;
    // Bounded, process-local history; retain only our fixed diagnostic strings.
    private long transportResets,lastResetAt;
    private String lastResetReason="";
    private String session="",blockedTurn="",lastVoice="",status="Connecting to paired panel";
    DirectSidecar(String address,String pin,String credential){this(address,pin,credential,PanelConnection::new,()->System.nanoTime()/1000000);}
    DirectSidecar(String address,String pin,String credential,Factory factory,LongSupplier clock){
        PanelProbe.privateAddress(address);PanelTls.decodePin(pin);
        if(!PanelConnection.validCredential(credential))throw new IllegalArgumentException("Pair the panel first");
        this.address=address;this.pin=pin;this.credential=credential;this.factory=factory;this.clock=clock;
    }
    DirectSidecar(String address,String pin,String credential,SidecarMenu menu){this(address,pin,credential);this.menu=menu;}
    private Map<String,Long> diagnostics=Collections.emptyMap();
    private long diagnosticsAt;
    private long negotiatedMinor;
    private static final class IncompatiblePanel extends IOException {}
    synchronized String status(){
        String detail=status+(ready?"; protocol 1."+negotiatedMinor:"");
        if(transportResets>0)detail+="; transport resets "+transportResets+"; last: "+lastResetReason+
            " ("+Math.max(0,(clock.getAsLong()-lastResetAt)/1000)+"s ago)";
        if(upload!=null)return detail+"; "+upload.status();
        if(diagnostics.isEmpty())return detail;
        if(!ready||clock.getAsLong()-diagnosticsAt>15000)return detail+"; diagnostics stale";
        return detail+"; internal "+diagnostics.get("internal_free")/1024+" KiB free (min "+diagnostics.get("internal_min")/1024+
          ", largest "+diagnostics.get("internal_largest")/1024+"); PSRAM "+diagnostics.get("psram_free")/1024+
          " KiB free; connections "+diagnostics.get("connections")+"; loop gap max "+diagnostics.get("max_loop_gap_ms")+" ms";
    }
    synchronized boolean ready(){return ready;}
    synchronized boolean statusError(){return !ready||(upload!=null&&upload.phase()==FirmwareUpload.Phase.FAILED);}
    void tick(String turn,long turnStartedAt,Map<String,Object> view){tick(turn,turnStartedAt,view,Collections.emptyList());}
    void tick(String turn,long turnStartedAt,Map<String,Object> view,List<Map<String,Object>> states){tick(turn,turnStartedAt,view,states,null);}
    void tick(String turn,long turnStartedAt,Map<String,Object> view,List<Map<String,Object>> states,Double level){
        Transport toStart=null,toClose=null;long attempt=0;
        synchronized(this){
            if(closed)return;long now=clock.getAsLong();
            if(upload!=null&&upload.phase()==FirmwareUpload.Phase.AWAITING_BOOT)upload.tick(now);
            if(uploadOwnsTransport()){
                upload.tick(now);
                if(upload.phase()==FirmwareUpload.Phase.FAILED)toClose=detach(now,"Firmware transfer stopped");
            }
            if(!ready)blockedTurn=turn;
            if(connection!=null&&((!ready&&now-started>=12000)||(ready&&(now-lastReply>=10000||(configSent&&!configAcked&&now-configAt>=5000))))){
                toClose=detach(now,configSent&&!configAcked&&now-configAt>=5000?"Panel layout confirmation timed out":"Panel connection timed out");
            }
            if(connection==null&&now>=retryAt){
                final long g=++generation;attempt=g;
                session=UUID.randomUUID().toString().replace("-","");sequence=0;replySequence=-1;
                opened=ready=false;configSent=configAcked=ackSupported=false;menuSupported=levelSupported=musicSupported=artSupported=clockSupported=updateSupported=false;lastClock=0;artwork=image==null?null:image.frames();lastMusic="";lastLevel=0;lastStates="";lastVoice="";started=now;
                connection=factory.create(new PanelConnection.Listener(){
                    public void opened(){synchronized(DirectSidecar.this){if(!closed&&g==generation)opened=true;}}
                    public void message(String text){received(g,text);}
                    public void closed(){lost(g);}
                    public void closed(PanelConnection.CloseKind kind){lost(g,kind);}
                });toStart=connection;status="Connecting to paired panel";
            }else if(connection!=null&&opened){
                try{
                    if(sequence==0){if(connection.send(SidecarWire.hello(session)))sequence=1;}
                    else if(ready){
                        if(pendingIntent!=null&&now-pendingIntent.receivedAt>=5000&&intentResult==null)intentResult="unavailable";
                        if(intentResult!=null){
                            if(sequence>=SidecarWire.MAX_SEQUENCE)throw new IOException("Sequence exhausted");
                            if(connection.send(SidecarWire.result(session,sequence,pendingIntent.intent.sequence,intentResult))){sequence++;clearIntent();}
                        }else if(now-lastHeartbeat>=3000){
                            if(sequence>=SidecarWire.MAX_SEQUENCE)throw new IOException("Sequence exhausted");
                            if(connection.send(SidecarWire.heartbeat(session,sequence))){sequence++;lastHeartbeat=now;}
                        }else if(uploadOwnsTransport()){
                            if(sequence>=SidecarWire.MAX_SEQUENCE)throw new IOException("Sequence exhausted");
                            String frame=upload.frame(session,sequence,now);
                            if(frame!=null&&connection.send(frame)){upload.sent(sequence,now);sequence++;}
                        }else if(menuSupported&&!configSent){
                            if(sequence>=SidecarWire.MAX_SEQUENCE)throw new IOException("Sequence exhausted");
                            if(connection.send(SidecarWire.config(session,sequence,menu))){sequence++;configSent=true;configAt=now;configAcked=!ackSupported;if(ackSupported)status="Applying room layout";}
                        }else{
                            boolean voicePending=false;
                            if(!turn.isEmpty()&&!turn.equals(blockedTurn)&&turnStartedAt>=readyAt){
                                String candidate=SidecarWire.voice(session,0,turn,view);
                                if(!candidate.equals(lastVoice)){
                                    voicePending=true;
                                    if(sequence>=SidecarWire.MAX_SEQUENCE)throw new IOException("Sequence exhausted");
                                    if(connection.send(SidecarWire.voice(session,sequence,turn,view))){sequence++;lastVoice=candidate;}
                                }
                            }
                            boolean statePending=false;
                            if(!voicePending&&menuSupported&&configAcked){
                                String candidate=SidecarWire.states(session,0,states);
                                if(!candidate.equals(lastStates)){
                                    statePending=true;
                                    if(sequence>=SidecarWire.MAX_SEQUENCE)throw new IOException("Sequence exhausted");
                                    if(connection.send(SidecarWire.states(session,sequence,states))){sequence++;lastStates=candidate;}
                                }
                            }
                            boolean musicPending=false;
                            if(!voicePending&&!statePending&&musicSupported){
                                String candidate=SidecarWire.music(session,0,music);
                                if(!candidate.equals(lastMusic)){
                                    musicPending=true;
                                    if(sequence>=SidecarWire.MAX_SEQUENCE)throw new IOException("Sequence exhausted");
                                    if(connection.send(SidecarWire.music(session,sequence,music))){sequence++;lastMusic=candidate;}
                                }
                            }
                            boolean artPending=false;
                            if(!voicePending&&!statePending&&!musicPending&&artSupported&&artwork!=null&&!artwork.done()&&now-lastArt>=250){
                                artPending=true;
                                if(artStarted!=0&&now-artStarted>=10000){artwork=image.frames();artStarted=0;}
                                if(sequence>=SidecarWire.MAX_SEQUENCE)throw new IOException("Sequence exhausted");
                                if(connection.send(artwork.frame(session,sequence))){sequence++;artwork.advance();lastArt=now;if(artStarted==0)artStarted=now;}
                            }
                            if(!voicePending&&!statePending&&!musicPending&&!artPending&&levelSupported&&level!=null&&
                               !turn.isEmpty()&&!turn.equals(blockedTurn)&&turnStartedAt>=readyAt&&
                               !"hidden".equals(view.get("phase"))&&now-lastLevel>=125){
                                if(sequence>=SidecarWire.MAX_SEQUENCE)throw new IOException("Sequence exhausted");
                                if(connection.send(SidecarWire.level(session,sequence,turn,level))){sequence++;lastLevel=now;}
                            }else if(!voicePending&&!statePending&&!musicPending&&!artPending&&clockSupported&&(lastClock==0||now-lastClock>=30000)){
                                if(sequence>=SidecarWire.MAX_SEQUENCE)throw new IOException("Sequence exhausted");
                                if(connection.send(SidecarWire.clock(session,sequence,clockSettings.snapshot(System.currentTimeMillis())))){sequence++;lastClock=now;}
                            }
                        }
                    }
                }catch(IOException|RuntimeException error){toClose=detach(now,"Panel delivery unavailable");}
            }
        }
        // Avoid transport callbacks while holding this object's monitor.
        if(toClose!=null)toClose.close();
        if(toStart!=null){final Transport task=toStart;final long g=attempt;
            try{connector.execute(()->{
                try{task.connect(address,pin,credential);}catch(Exception error){task.close();lost(g);}
            });}catch(RejectedExecutionException stopped){task.close();}
        }
    }
    private Transport detach(long now,String message){
        if(connection!=null){if(transportResets<Long.MAX_VALUE)transportResets++;lastResetAt=now;lastResetReason=message;}
        if(upload!=null&&upload.active())upload.disconnected();
        Transport old=connection;connection=null;++generation;ready=opened=false;
        clearIntent();lastVoice="";blockedTurn="";status=message;retryAt=now+backoff;backoff=Math.min(30000,backoff*2);return old;
    }
    private void lost(long g,PanelConnection.CloseKind kind){synchronized(this){if(!closed&&g==generation)detach(clock.getAsLong(),"Panel disconnected ("+kind.name()+"); reconnecting");}}
    private void lost(long g){synchronized(this){if(!closed&&g==generation)detach(clock.getAsLong(),"Panel disconnected; reconnecting");}}
    private void received(long g,String text){
        Transport rejected=null;
        synchronized(this){
            if(closed||g!=generation)return;
            try{
                // Intent parsing is strict and separate from hello/heartbeat parsing.
                SidecarIntent tap=null;
                try{tap=SidecarIntent.parse(text);}catch(IOException|RuntimeException notIntent){}
                if(tap!=null){
                    if(uploadOwnsTransport()||!ready||!configAcked||!session.equals(tap.session)||tap.sequence<=replySequence||tap.revision!=1||pendingIntent!=null)
                        throw new IOException("Unexpected intent");
                    replySequence=tap.sequence;lastReply=clock.getAsLong();
                    pendingIntent=new PendingIntent(tap,generation,lastReply);intentClaimed=false;return;
                }
                SidecarWire.Reply reply=SidecarWire.reply(text);
                if(!session.equals(reply.session)||reply.sequence<=replySequence)throw new IOException("Stale reply");
                if(!ready){
                    if(sequence==0||!"hello".equals(reply.type)||reply.protocol!=SidecarWire.PROTOCOL_MAJOR||reply.minor>SidecarWire.PROTOCOL_MINOR||reply.width!=480||reply.height!=480||!reply.capabilities.contains("voice"))throw new IncompatiblePanel();
                    negotiatedMinor=reply.minor;
                    updateSupported=reply.capabilities.contains("signed_ota");
                    levelSupported=reply.capabilities.contains("levels");
                    musicSupported=reply.capabilities.contains("music_text");
                    clockSupported=reply.capabilities.contains("clock");
                    artSupported=musicSupported&&reply.capabilities.contains("art_rgb565");
                    ackSupported=reply.capabilities.contains("config_ack");
                    layoutV2=reply.capabilities.contains("layout_v2");confirmTiles=reply.capabilities.contains("confirm_tiles");
                    for(Map<String,Object> page:menu.pages())for(Object tile:(List<?>)page.get("tiles"))if(((Map<?,?>)tile).containsKey("confirm")&&!confirmTiles)throw new IncompatiblePanel();
                    if(menu.custom()&&!layoutV2)throw new IncompatiblePanel();
                    menuSupported=reply.capabilities.contains("menus")&&reply.capabilities.contains("states");
                    diagnostics=Collections.emptyMap();ready=true;readyAt=clock.getAsLong();backoff=1000;status=menuSupported?"Paired panel connected (voice and room display)":"Paired panel connected (voice)";
                }else if("update_status".equals(reply.type)){
                    if(!uploadOwnsTransport()||!upload.active())throw new IOException("Unexpected update acknowledgement");
                    upload.acknowledged(reply.requestSequence,reply.updateStatus,reply.received,clock.getAsLong());
                }else if("config_ack".equals(reply.type)){
                    if(!ackSupported||!configSent||configAcked||reply.revision!=1)throw new IOException("Unexpected configuration acknowledgement");
                    configAcked=true;status="Paired panel connected (voice and room display)";
                }else if(!"heartbeat".equals(reply.type))throw new IOException("Unexpected reply");
                if(reply.elfDigest!=null&&upload!=null&&upload.phase()==FirmwareUpload.Phase.AWAITING_BOOT&&
                   generation!=uploadGeneration&&configAcked)
                    upload.observeBoot(reply.elfDigest,reply.bootState,clock.getAsLong());
                if(!reply.diagnostics.isEmpty()){
                    diagnostics=reply.diagnostics;diagnosticsAt=clock.getAsLong();
                }
                replySequence=reply.sequence;lastReply=clock.getAsLong();
            }catch(IOException|RuntimeException invalid){rejected=detach(clock.getAsLong(),invalid instanceof IncompatiblePanel?"Panel version or display incompatible; check firmware":"Panel protocol unavailable");}
        }
        if(rejected!=null)rejected.close();
    }
    @Override public void close(){
        Transport old;
        synchronized(this){if(closed)return;if(upload!=null&&upload.active())upload.disconnected();closed=true;++generation;old=connection;connection=null;ready=false;clearIntent();lastVoice="";}
        if(old!=null)old.close();connector.shutdownNow();
    }
}
