// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

import java.util.*;

/** Media feature bits follow Home Assistant components/media_player/const.py.
 * Pure intent validator. Call only after authenticated transport validation.
 * New instance per connection/config revision; never persist or replay intents. */
final class SidecarActions {
    private final SidecarMenu menu;
    private final String session,player;
    private final long revision;
    private long lastSequence=-1;
    SidecarActions(SidecarMenu menu,String session,long revision) {this(menu,session,revision,"");}
    SidecarActions(SidecarMenu menu,String session,long revision,String player) {
        if(session==null||session.isEmpty())throw new IllegalArgumentException("Missing session");
        this.menu=menu;this.session=session;this.revision=revision;this.player=player;
    }
    synchronized Map<String,Object> accept(String session,long revision,long sequence,
            String tile,String action,Double value,String state,long features,boolean dryRun) {
        if(!this.session.equals(session)||this.revision!=revision||sequence<0||sequence<=lastSequence)
            throw new IllegalArgumentException("Stale intent");
        // Consume even rejected intents: retransmission must never execute later.
        lastSequence=sequence;
        String entity=entityFor(menu,tile,player);
        if(entity==null)throw new IllegalArgumentException("Unknown tile");
        if(dryRun||state==null||state.isEmpty()||(state.equals("unknown")&&!entity.matches("(scene|button|input_button)\\..+"))||state.equals("unavailable"))
            throw new IllegalStateException("Control unavailable");
        if(action==null)throw new IllegalArgumentException("Missing action");
        String domain=entity.substring(0,entity.indexOf('.')),service=null;
        Map<String,Object> data=new LinkedHashMap<>();
        if(Arrays.asList("light","switch","input_boolean","fan").contains(domain)) {
            if(action.equals("on"))service="turn_on";
            else if(action.equals("off"))service="turn_off";
            // No blind toggle: explicit desired state avoids retry surprises.
            else if(domain.equals("light")&&action.equals("brightness")) {
                range(value,0,100);service="turn_on";data.put("brightness_pct",value);
            }
        } else if((domain.equals("scene")||domain.equals("script"))&&action.equals("activate"))service="turn_on";
        else if((domain.equals("button")||domain.equals("input_button"))&&action.equals("activate"))service="press";
        else if(domain.equals("automation")&&action.equals("activate")){service="trigger";data.put("skip_condition",false);}
        else if(domain.equals("media_player")) {
            if(action.equals("play")&&(features&16384)!=0)service="media_play";
            else if(action.equals("pause")&&(features&1)!=0)service="media_pause";
            else if(action.equals("previous")&&(features&16)!=0)service="media_previous_track";
            else if(action.equals("next")&&(features&32)!=0)service="media_next_track";
            else if(action.equals("volume")&&(features&4)!=0){range(value,0,1);service="volume_set";data.put("volume_level",value);}
        }
        if(service==null)throw new IllegalArgumentException("Unsupported action");
        Map<String,Object> target=new LinkedHashMap<>();target.put("entity_id",entity);
        Map<String,Object> call=new LinkedHashMap<>();call.put("type","call_service");call.put("domain",domain);
        call.put("service",service);call.put("target",Collections.unmodifiableMap(target));
        call.put("service_data",Collections.unmodifiableMap(data));return Collections.unmodifiableMap(call);
    }
    static String entityFor(SidecarMenu menu,String tile,String player){
        if(!"music".equals(tile))return menu.entityFor(tile);
        return player!=null&&player.length()<=255&&player.matches("media_player\\.[a-z0-9_]+")?player:null;
    }
    static boolean dimmable(Object modes){
        if(!(modes instanceof List)||((List<?>)modes).size()>16)return false;
        for(Object mode:(List<?>)modes)if(Arrays.asList("brightness","color_temp","hs","xy","rgb","rgbw","rgbww","white").contains(mode))return true;
        return false;
    }
    private static void range(Double value,double low,double high) {
        if(value==null||!Double.isFinite(value)||value<low||value>high)throw new IllegalArgumentException("Invalid value");
    }
}
