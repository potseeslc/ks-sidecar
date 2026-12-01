// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

import java.util.*;

/** Bounded projection of HA subscribe_entities; never retain unselected entities. */
final class SidecarStates {
    private final Set<String> allowed;
    private final Map<String,Map<String,Object>> states=new HashMap<>();
    private static final Set<String> ATTRS=new HashSet<>(Arrays.asList(
        "supported_color_modes","unit_of_measurement","brightness","supported_features","media_title","media_artist",
        "media_content_id","entity_picture","media_album_name","volume_level","media_duration","media_position"));
    SidecarStates(SidecarMenu menu){this(menu,"");}
    SidecarStates(SidecarMenu menu,String player){
        allowed=new HashSet<>(menu.bindings().values());
        if(!player.isEmpty()){
            if(!player.matches("media_player\\.[a-z0-9_]+")||player.length()>255)throw new IllegalArgumentException("Choose a media player");
            allowed.add(player);
        }
    }
    Set<String> entities(){return Collections.unmodifiableSet(allowed);}
    synchronized Map<String,Object> music(String player){
        Map<String,Object> state=get(player),result=new LinkedHashMap<>();
        boolean playing="playing".equals(state.get("state"));
        // Some HA players report idle when their transport is paused. A retained
        // track with resume support still has media to display; off/unavailable
        // and an empty idle player must not retain artwork.
        long features=state.get("supported_features") instanceof Number?((Number)state.get("supported_features")).longValue():0;
        boolean loadedIdle="idle".equals(state.get("state"))&&(features&16384)!=0
            &&!SidecarWire.clean(state.get("media_content_id"),256).isEmpty()
            &&!SidecarWire.clean(state.get("media_title"),128).isEmpty();
        boolean active=playing||"paused".equals(state.get("state"))||loadedIdle;
        boolean available=!state.isEmpty()&&!"unavailable".equals(state.get("state"))&&!"unknown".equals(state.get("state"));
        result.put("playing",playing);result.put("active",active);result.put("available",available);
        result.put("can_play",available&&(features&16384)!=0);result.put("can_pause",available&&(features&1)!=0);
        result.put("can_previous",available&&(features&16)!=0);result.put("can_next",available&&(features&32)!=0);
        Object volume=state.get("volume_level");
        boolean known=volume instanceof Number&&((Number)volume).doubleValue()>=0&&((Number)volume).doubleValue()<=1;
        result.put("can_volume",available&&(features&4)!=0&&known);
        result.put("volume",known?((Number)volume).doubleValue():0.0);
        result.put("title",active?SidecarWire.clean(state.get("media_title"),128):"");
        result.put("artist",active?SidecarWire.clean(state.get("media_artist"),128):"");
        return Collections.unmodifiableMap(result);
    }
    @SuppressWarnings("unchecked")
    synchronized void envelope(Map<String,Object> payload) {
        if("event".equals(payload.get("type")) && payload.get("event") instanceof Map)
            apply((Map<String,Object>)payload.get("event"));
        else states.clear(); // disconnect, resubscribe, overflow, ended or oversized
    }
    synchronized void apply(Map<String,Object> event) {
        Map<?,?> added=map(event.get("a"));
        for(String entity:allowed)if(added.containsKey(entity)) {
            Map<String,Object> state=new HashMap<>();merge(state,map(added.get(entity)));states.put(entity,state);
        }
        Map<?,?> changed=map(event.get("c"));
        for(String entity:allowed)if(changed.containsKey(entity)) {
            // Ignore changes without an initial full snapshot.
            Map<String,Object> state=states.get(entity);if(state==null)continue;
            Map<?,?> diff=map(changed.get(entity));merge(state,map(diff.get("+")));
            Object removed=map(diff.get("-")).get("a");
            if(removed instanceof List)for(Object key:(List<?>)removed)state.remove(key);
        }
        Object removed=event.get("r");if(removed instanceof List)for(Object entity:(List<?>)removed)states.remove(entity);
    }
    private static Map<?,?> map(Object value){return value instanceof Map?(Map<?,?>)value:Collections.emptyMap();}
    private static void merge(Map<String,Object> state,Map<?,?> update) {
        if(update.containsKey("s"))state.put("state",Conversation.text(update.get("s"),128));
        Map<?,?> attrs=map(update.get("a"));
        for(String key:ATTRS)if(attrs.containsKey(key)) {
            Object v=attrs.get(key);
            if(key.equals("supported_color_modes")){
                List<String> modes=new ArrayList<>();
                if(v instanceof List&&((List<?>)v).size()<=16)for(Object mode:(List<?>)v)if(mode instanceof String&&((String)mode).length()<=32)modes.add((String)mode);
                state.put(key,Collections.unmodifiableList(modes));
            }
            else if(v instanceof Number && Double.isFinite(((Number)v).doubleValue()))state.put(key,v);
            else if(v instanceof String)state.put(key,Conversation.text(v,key.equals("entity_picture")?2048:256));
            else state.remove(key);
        }
    }
    synchronized Map<String,Object> get(String entity) {
        Map<String,Object> state=states.get(entity);
        return state==null?Collections.emptyMap():Collections.unmodifiableMap(new HashMap<>(state));
    }
    synchronized List<Map<String,Object>> screen(SidecarMenu menu){
        List<Map<String,Object>> result=new ArrayList<>();
        for(Map.Entry<String,String> binding:menu.bindings().entrySet()){
            Map<String,Object> state=get(binding.getValue());String raw=Conversation.text(state.get("state"),128);
            boolean available=!raw.isEmpty()&&!raw.equals("unavailable")&&(!raw.equals("unknown")||binding.getValue().matches("(scene|button|input_button)\\..+"));
            boolean active=available&&(raw.equals("on")||raw.equals("playing"));
            String domain=binding.getValue().split("\\.",2)[0],value=raw;
            if(!available)value="Unavailable";
            else if(domain.equals("automation"))value=raw.equals("on")?"Enabled":"Disabled";
            else if(Arrays.asList("scene","script","button","input_button").contains(domain))value=raw.equals("on")?"Running":"Ready";
            else if(raw.equals("on")||raw.equals("off"))value=raw.equals("on")?"On":"Off";
            else if(domain.equals("media_player"))value=raw.equals("playing")?"Playing":raw.equals("paused")?"Paused":raw.equals("idle")?"Idle":raw;
            if(available&&domain.equals("light")&&raw.equals("on")&&state.get("brightness") instanceof Number){
                double brightness=((Number)state.get("brightness")).doubleValue();
                value="On · "+Math.round(Math.max(0,Math.min(255,brightness))*100/255)+"%";
            }else if(available&&domain.equals("sensor")){
                String unit=Conversation.text(state.get("unit_of_measurement"),12);
                if(!unit.isEmpty())value+=" "+unit;
            }
            Map<String,Object> tile=new LinkedHashMap<>();tile.put("id",binding.getKey());tile.put("value",SidecarWire.clean(value,32));
            tile.put("available",available);tile.put("active",active);
            tile.put("can_brightness",available&&domain.equals("light")&&SidecarActions.dimmable(state.get("supported_color_modes")));
            Object rawBrightness=state.get("brightness");
            tile.put("brightness",rawBrightness instanceof Number?Math.round(Math.max(0,Math.min(255,((Number)rawBrightness).doubleValue()))*100/255):0);result.add(Collections.unmodifiableMap(tile));
        }
        for(Map<String,Object> page:menu.pages())for(Object raw:(List<?>)page.get("tiles")){
            Map<?,?> t=(Map<?,?>)raw;if(menu.bindings().containsKey(t.get("id")))continue;
            Map<String,Object> state=new LinkedHashMap<>();state.put("id",t.get("id"));state.put("value","");state.put("available",true);state.put("active",false);result.add(state);
        }
        return Collections.unmodifiableList(result);
    }
    synchronized int size(){return states.size();}
}
