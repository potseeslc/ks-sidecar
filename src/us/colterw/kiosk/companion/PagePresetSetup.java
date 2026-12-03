// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import java.io.Closeable;
import java.util.*;
import java.util.function.*;
import me.jxl.kiosk.plugins.PluginHost;

/** Owner-thread confirmation. Any settings change invalidates the proposed page. */
final class PagePresetSetup implements Closeable {
    private final PluginHost host;
    private final Consumer<List<Object>> apply;
    private final BooleanSupplier allowed;
    private final LongSupplier clock;
    private Map<String,Object> settings=Collections.emptyMap();
    private List<Object> pending;
    private String run="";
    private long proposedAt;
    private boolean closed;
    PagePresetSetup(PluginHost host,Consumer<List<Object>> apply,BooleanSupplier allowed){this(host,apply,allowed,()->System.nanoTime()/1000000);}
    PagePresetSetup(PluginHost host,Consumer<List<Object>> apply,BooleanSupplier allowed,LongSupplier clock){this.host=host;this.apply=apply;this.allowed=allowed;this.clock=clock;}
    void configure(Map<String,Object> settings){
        if(pending!=null){pending=null;host.setupResult(run,"error","Settings changed. Review the preset again before adding it.");}
        this.settings=new HashMap<>(settings);
    }
    boolean event(String event,Map<String,Object> payload){
        if(closed)return false;
        String incoming=Conversation.text(payload.get("run"),128);
        if(event.equals("settings.button")&&"addPresetPage".equals(payload.get("id"))){
            if(pending!=null){host.setupResult(incoming,"error","A preset is already awaiting confirmation.");return true;}
            if(!allowed.getAsBoolean()){host.setupResult(incoming,"error","Wait for the firmware update to finish before changing pages.");return true;}
            try{
                List<Object> candidate=PagePreset.append(settings);
                run=incoming;if(!host.setupResult(run,"running","Review the new page"))return true;
                pending=candidate;proposedAt=clock.getAsLong();
                if(!host.confirmSetup(run,"Add room page",PagePreset.preview(candidate),"Add page"))pending=null;
            }catch(IllegalArgumentException invalid){host.setupResult(incoming,"error",invalid.getMessage());}
            return true;
        }
        if(pending==null||!incoming.equals(run))return false;
        if(event.equals("settings.cancel")){pending=null;return true;}
        if(event.equals("settings.confirm")){
            List<Object> candidate=pending;pending=null;
            if(!Boolean.TRUE.equals(payload.get("accepted")))return true;
            long elapsed=clock.getAsLong()-proposedAt;
            if(elapsed<0||elapsed>=120000||!allowed.getAsBoolean()){host.setupResult(run,"error","Preset confirmation expired or an update started. Please review again.");return true;}
            if(!host.setupResult(run,"running","Saving room page"))return true;
            try{
                host.updateSettings(Collections.singletonMap("pages",candidate));
                apply.accept(candidate);
                host.setupResult(run,"success","Room page added. Rename or reorder tiles under Room pages whenever you like.");
            }catch(RuntimeException failed){host.setupResult(run,"error","Could not finish applying the page. Check Room pages before retrying; it may already be saved.");}
            return true;
        }
        return false;
    }
    void tick(){if(pending!=null&&(clock.getAsLong()<proposedAt||clock.getAsLong()-proposedAt>=120000)){pending=null;host.setupResult(run,"error","Preset confirmation expired; no page added.");}}
    public void close(){closed=true;pending=null;settings=Collections.emptyMap();}
}
