// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

import me.jxl.kiosk.plugins.KioskPlugin;
import me.jxl.kiosk.plugins.PluginHost;
import java.util.*;
import java.util.concurrent.*;

/** Headless SDK bridge. The ESP32, not this plugin, renders the interface. */
public final class Esp32CompanionPlugin implements KioskPlugin {
    private PluginHost host;
    private EditorServer editor;
    private String editorRevision=UUID.randomUUID().toString();
    private PairingSetup pairing;
    private DiscoverySetup discovery;
    private PagePresetSetup presets;
    private Map<String,Object> currentSettings=Collections.emptyMap();
    private DirectSidecar direct;
    private FirmwareSetup firmwareSetup;
    private ArtworkWorker artwork;
    private String artworkBase="";
    private SidecarExecutor actions;
    private boolean directMode;
    private String directStatus="";
    private String panelAddress="";
    private SidecarMenu menu=SidecarMenu.parse(null);
    private SidecarStates tileStates=new SidecarStates(menu);
    private String stateSubscription="",musicPlayer="";
    private PanelProbe probe;
    private Thread probeThread;
    private volatile String probeStatus="";
    private boolean probeError;
    private ScheduledExecutorService worker;
    private final Conversation conversation = new Conversation();
    private String viewService = "", levelService = "";
    private boolean dryRun = true, levels = true, running, inFlight;
    private long epoch, lastView, lastLevel, retryAfter, previewUntil;
    private Map<String, Object> sentView;
    private double sentLevel = -1;
    private static final Map<String, Object> EMPTY = Collections.emptyMap();
    private static long now() { return System.nanoTime()/1000000; }

    @Override public synchronized void start(PluginHost h, Map<String, Object> settings) {
        host = h; artwork=new ArtworkWorker((base,picture,player)->ArtworkDecoder.decode(ArtworkSource.fetch(base,picture,player))); actions=new SidecarExecutor(h); pairing=new PairingSetup(h); discovery=new DiscoverySetup(h); presets=new PagePresetSetup(h,this::applyPreset,this::canApplyPreset); running = true; configure(settings);
        for (String e : Arrays.asList("voice.state", "voice.overlay", "voice.text", "voice.level")) host.subscribe(e);
        // Start hidden; don't replay a conversation that began before the plugin started.
        worker = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "esp32-companion"); t.setDaemon(true); return t;
        });
        worker.scheduleWithFixedDelay(this::tick, 0, 125, TimeUnit.MILLISECONDS);
    }
    private boolean canApplyPreset(){
        FirmwareUpload.Phase phase=direct==null?null:direct.updatePhase();
        return phase==null||phase==FirmwareUpload.Phase.VERIFIED||phase==FirmwareUpload.Phase.FAILED;
    }
    private void applyPreset(List<Object> pages){
        Map<String,Object> next=new HashMap<>(currentSettings);next.put("pages",pages);configure(next);
    }
    private void configureEditor(){
        boolean enabled=Boolean.TRUE.equals(currentSettings.get("editorEnabled"));
        if(!enabled&&editor!=null){editor.close();editor=null;}
        if(enabled&&editor==null)try{editor=new EditorServer(host,new EditorServer.Backend(){
            public Object read(){return editorRead();}
            public Object apply(Map<String,Object> request){return editorApply(request);}
            public Object entities()throws Exception{return editorEntities();}
        });}catch(java.io.IOException failed){host.status("Editor port 2325 unavailable",true);}
    }
    private synchronized Map<String,Object> editorRead(){
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("layout",EditorLayout.fromSettings(currentSettings));
        result.put("legacyPages",currentSettings.getOrDefault("pages",Collections.emptyList()));result.put("musicPlayer",musicPlayer);
        result.put("revision",editorRevision);result.put("ready",direct!=null&&direct.layoutV2Ready());
        result.put("capabilities",new LinkedHashMap<String,Object>(){{put("layoutVersion",2);put("tileTypes",EditorLayout.TYPES);put("tileOptions",direct!=null&&direct.confirmTilesReady()?EditorLayout.OPTIONS:Collections.singletonMap("media",Arrays.asList("media_mode")));Map<String,String> domains=new LinkedHashMap<>();for(String type:EditorLayout.TYPES)domains.put(type,EditorLayout.domains(type));put("tileDomains",domains);}});
        return result;
    }
    private synchronized Object editorApply(Map<String,Object> request){
        if(!running||direct==null||!direct.layoutV2Ready()||!canApplyPreset())throw new IllegalArgumentException("Connect updated panel firmware before applying");
        if(!editorRevision.equals(request.get("revision")))throw new IllegalArgumentException("Layout changed in another session; sign in again to reload");
        String encoded=EditorLayout.JSON.toJson(request.get("layout"));
        SidecarMenu candidate=EditorLayout.menu(encoded,musicPlayer);
        for(Map<String,Object> page:candidate.pages())for(Object tile:(List<?>)page.get("tiles"))if(((Map<?,?>)tile).containsKey("confirm")&&!direct.confirmTilesReady())throw new IllegalArgumentException("Update panel firmware for confirmations");
        try{SidecarWire.config("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",1,candidate);}catch(java.io.IOException e){throw new IllegalArgumentException("Layout exceeds panel transport limit");}
        Map<String,Object> patch=EditorLayout.settings(EditorLayout.parse(encoded,musicPlayer));host.updateSettings(patch);
        Map<String,Object> next=new HashMap<>(currentSettings);next.putAll(patch);configure(next);
        return editorRead();
    }
    private Object editorEntities()throws Exception{
        CompletableFuture<Object> result=new CompletableFuture<>();
        host.haCall(Collections.<String,Object>singletonMap("type","get_states"),(ok,data,error)->{
            if(!ok){result.completeExceptionally(new IllegalStateException("HA entity list unavailable"));return;}
            List<Map<String,Object>> choices=new ArrayList<>();
            if(data instanceof List)for(Object raw:(List<?>)data){
                if(!(raw instanceof Map))continue;Map<?,?> state=(Map<?,?>)raw;
                String id=String.valueOf(state.get("entity_id"));
                if(!id.matches("(light|switch|scene|script|sensor|binary_sensor|media_player)\\.[a-z0-9_]+"))continue;
                Object attrs=state.get("attributes");Object name=attrs instanceof Map?((Map<?,?>)attrs).get("friendly_name"):null;
                Map<String,Object> choice=new LinkedHashMap<>();choice.put("entity_id",id);choice.put("name",name instanceof String?name:id);choices.add(choice);
            }
            result.complete(choices);
        });return result.get(8,TimeUnit.SECONDS);
    }
    static String service(Object value, String suffix) {
        String s = Conversation.text(value, 255);
        return s.matches("[a-z][a-z0-9_]*" + suffix) ? s : "";
    }
    @Override public synchronized void configure(Map<String, Object> settings) {
        SidecarClock nextClock=new SidecarClock(settings);
        String nextPlayer=Conversation.text(settings.get("musicPlayer"),255);
        Map<String,Object> document=EditorLayout.fromSettings(settings);
        String layout=document==null?"":EditorLayout.JSON.toJson(document);
        SidecarMenu nextMenu=layout.isEmpty()?SidecarMenu.parse(settings.get("pages")):EditorLayout.menu(layout,nextPlayer);
        SidecarStates nextStates=new SidecarStates(nextMenu,nextPlayer);
        currentSettings=new HashMap<>(settings);editorRevision=UUID.randomUUID().toString();
        configureEditor();
        presets.configure(settings);
        // Destination changes never replay the previous room's conversation.
        epoch++; inFlight = false;
        artworkBase="";
        if(artwork!=null)artwork.update("","","","");
        if(actions!=null)actions.cancel();
        if(probe!=null)probe.close();
        panelAddress=PanelDiscovery.effectiveAddress(settings);
        pairing.configure(panelAddress);
        if(!stateSubscription.isEmpty())host.haUnsubscribe(stateSubscription);
        stateSubscription="";
        menu=nextMenu;musicPlayer=nextPlayer;tileStates=nextStates;
        if(!tileStates.entities().isEmpty()) {
            final long generation=epoch;
            stateSubscription="sidecar_states_"+generation;
            Map<String,Object> subscription=new HashMap<>();
            subscription.put("type","subscribe_entities");
            subscription.put("entity_ids",new ArrayList<>(tileStates.entities()));
            host.haSubscribe(stateSubscription,subscription,(ok,data,error)-> {
                synchronized(Esp32CompanionPlugin.this) {
                    if(running&&generation==epoch&&!ok)host.status("Room state subscription unavailable",true);
                }
            });
        }
        probeStatus=""; probeError=false; sentView = null; sentLevel = -1;
        viewService = service(settings.get("viewService"), "_companion_view");
        levelService = service(settings.get("levelService"), "_companion_level");
        dryRun = !Boolean.FALSE.equals(settings.get("dryRun"));
        if(firmwareSetup!=null){firmwareSetup.close();firmwareSetup=null;}
        if(direct!=null){direct.close();direct=null;}
        directMode=Boolean.TRUE.equals(settings.get("directMode"));directStatus="";
        if(directMode&&!dryRun){
            try{direct=new DirectSidecar(panelAddress,Conversation.text(settings.get("panelPin"),64),Conversation.text(settings.get("panelCredential"),64),menu);}
            catch(IllegalArgumentException invalid){directStatus="Pair the panel and save settings to connect";}
        }
        firmwareSetup=new FirmwareSetup(host,direct,Conversation.text(settings.get("firmwareVersion"),80));
        if(direct!=null)direct.clockSettings(nextClock);
        if(direct!=null&&!musicPlayer.isEmpty()){
            final long generation=epoch;
            host.executeCommand("getDashboardState",EMPTY,(ok,data,error)->{
                synchronized(Esp32CompanionPlugin.this){
                    if(running&&generation==epoch&&ok&&data instanceof Map)
                        artworkBase=Conversation.text(((Map<?,?>)data).get("homeAssistantUrl"),2048);
                }
            });
        }
        levels = !Boolean.FALSE.equals(settings.get("levels"));
        conversation.clear(now()); previewUntil = 0; retryAfter = 0;
        host.status(dryRun ? "Dry run: no screen writes" : viewService.isEmpty()
            ? "Set the panel's ESPHome view action" : "Waiting for a voice turn", false);
    }
    @Override public synchronized void onEvent(String event, Map<String, Object> payload) {
        if (!running) return;
        if(actions!=null&&actions.event(event,payload))return;
        if(event.startsWith("settings.")){if(presets!=null&&presets.event(event,payload))return;if(discovery!=null&&discovery.event(event,payload))return;if(firmwareSetup==null||!firmwareSetup.event(event,payload))pairing.event(event,payload);return;}
        if(!stateSubscription.isEmpty() && event.equals("ks.ha.subscription."+stateSubscription)) {
            tileStates.envelope(payload);
            host.publishStatusTile("sidecar_states","Sidecar room data",tileStates.size()>0?"on":"warn",tileStates.size()+" configured entities received");
            return;
        }
        if (previewUntil != 0) {
            Object state = payload.get("state");
            boolean newTurn = event.equals("ks.voice.state") &&
                ("listening".equals(state) || "processing".equals(state) || "responding".equals(state));
            if (!newTurn) return; // Background level/idle events must not cancel the preview timer.
            previewUntil = 0;
        }
        conversation.event(event, payload, now());
    }
    @Override public synchronized void execute(String command, Map<String, Object> arguments) {
        if ("probepanel".equals(command)) { startProbe(); return; }
        if ("clear".equals(command)) { conversation.clear(now()); previewUntil = 0; sentView = null; }
        else if ("preview".equals(command)) {
            conversation.turnStartedAt=now();
            conversation.turn=java.util.UUID.randomUUID().toString().replace("-", "");
            conversation.phase = "speaking";
            conversation.command = "What is the weather?";
            conversation.answer = "Display preview only. Your normal controls and album art return when this closes.";
            conversation.changedAt = now(); previewUntil = now()+10000;
        }
    }
    private synchronized void startProbe() {
        if(!running || (probeThread!=null && probeThread.isAlive())) return;
        final long generation=epoch;final String address=panelAddress;
        final PanelProbe task=new PanelProbe();probe=task;
        probeThread=new Thread(() -> {
            String result;boolean failed=false;
            try {result=task.run(address);} catch(Exception error){result="Direct connection failed; check private IP and panel connectivity";failed=true;}
            synchronized(Esp32CompanionPlugin.this) {
                if(running && generation==epoch) {probeStatus=result;probeError=failed;host.status(result,failed);}
            }
        },"sidecar-probe");probeThread.setDaemon(true);probeThread.start();
    }
    private synchronized void tick() {
        if (!running) return;
        try {
            if(presets!=null)presets.tick();
            if(discovery!=null)discovery.tick();
            long t = now();
            if ((previewUntil != 0 && t >= previewUntil) ||
                (!conversation.phase.equals("hidden") && t-conversation.changedAt > 120000)) {
                conversation.clear(t); previewUntil = 0;
            }
            if(directMode){
                if(direct!=null){
                    actions.tick();
                    Map<String,Object> music=tileStates.music(musicPlayer);
                    boolean hasMedia=Boolean.TRUE.equals(music.get("active"));
                    ArtworkWorker.Image image=artwork.update(artworkBase,
                        hasMedia?Conversation.text(tileStates.get(musicPlayer).get("entity_picture"),2048):"",
                        musicPlayer,music.get("title")+"\n"+music.get("artist"));
                    direct.music(music,image);
                    direct.tick(conversation.turn,conversation.turnStartedAt,conversation.view(),tileStates.screen(menu),levels?conversation.currentLevel(t):null);
                    final DirectSidecar source=direct;
                    final DirectSidecar.PendingIntent tap=source.pollIntent();
                    if(tap!=null)actions.begin(tap.intent,menu,musicPlayer,()->source.currentIntent(tap),result->source.completeIntent(tap,result));
                    if(firmwareSetup!=null)firmwareSetup.tick();
                    String status=direct.status();
                    if(!status.equals(directStatus)){directStatus=status;host.status(status,direct.statusError());}
                }else if(!directStatus.isEmpty()){host.status(directStatus,true);directStatus="";}
                return;
            }
            if (dryRun || viewService.isEmpty() || inFlight || t < retryAfter) return;
            Map<String, Object> view = conversation.view();
            if (!view.equals(sentView) || (!conversation.phase.equals("hidden") && t-lastView >= 20000)) {
                send(viewService, view, true, t); return;
            }
            if (levels && !levelService.isEmpty() && !conversation.phase.equals("hidden")) {
                double level = conversation.currentLevel(t);
                if (level != sentLevel || t-lastLevel >= 500) {
                    Map<String, Object> data = new HashMap<>(); data.put("level", level);
                    send(levelService, data, false, t);
                }
            }
        } catch (RuntimeException error) {
            // Never include transcript, raw HA error, credentials or URLs in logs.
            inFlight = false; retryAfter = now()+2000;
            try { host.status("Panel delivery unavailable; will retry", true); } catch (RuntimeException ignored) { }
        }
    }
    private void send(String service, Map<String, Object> data, boolean view, long t) {
        Map<String, Object> message = new HashMap<>();
        message.put("type", "call_service"); message.put("domain", "esphome");
        message.put("service", service); message.put("service_data", data);
        inFlight = true; final long generation = epoch;
        host.haCall(message, (ok, result, error) -> {
            synchronized (Esp32CompanionPlugin.this) {
                if (!running || generation != epoch) return;
                inFlight = false;
                if (ok) {
                    if (view) { sentView = data; lastView = t; }
                    else { sentLevel = ((Number)data.get("level")).doubleValue(); lastLevel = t; }
                    host.status(probeStatus.isEmpty()?"Connected to panel actions":probeStatus, !probeStatus.isEmpty() && probeError);
                } else {
                    retryAfter = now()+2000;
                    host.status("Panel action failed; check HA connection and action names", true);
                }
            }
        });
    }
    @Override public void stop() {
        Thread pending;
        ScheduledExecutorService executor;
        synchronized(this) {
            running=false;epoch++;
            if(editor!=null){editor.close();editor=null;}
            if(presets!=null){presets.close();presets=null;}
            currentSettings=Collections.emptyMap();
            if(discovery!=null){discovery.close();discovery=null;}
            if(artwork!=null){artwork.close();artwork=null;}
            if(actions!=null)actions.cancel();
            if(firmwareSetup!=null){firmwareSetup.close();firmwareSetup=null;}
        if(direct!=null){direct.close();direct=null;}
            if(probe!=null)probe.close();
            pending=probeThread;
            if(pending!=null)pending.interrupt();
            executor=worker;worker=null;
            if(executor!=null)executor.shutdownNow();
            conversation.clear(now());sentView=null;
        }
        if(pairing!=null)pairing.close();
        // Release the monitor before waiting: completion callbacks also acquire it.
        try {
            if(pending!=null && pending!=Thread.currentThread())pending.join(500);
            if(executor!=null)executor.awaitTermination(500,TimeUnit.MILLISECONDS);
        } catch(InterruptedException interrupted) {Thread.currentThread().interrupt();}
    }
}
