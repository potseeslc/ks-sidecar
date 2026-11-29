// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

import java.util.*;

/** Bounded projection of HA subscribe_entities; never retain unselected entities. */
final class SidecarStates {
    private final Set<String> allowed;
    private final Map<String,Map<String,Object>> states=new HashMap<>();
    private static final Set<String> ATTRS=new HashSet<>(Arrays.asList(
        "unit_of_measurement","brightness","supported_features","media_title","media_artist",
        "media_album_name","volume_level","media_duration","media_position"));
    SidecarStates(SidecarMenu menu){allowed=new HashSet<>(menu.bindings().values());}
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
            if(v instanceof Number && Double.isFinite(((Number)v).doubleValue()))state.put(key,v);
            else if(v instanceof String)state.put(key,Conversation.text(v,256));
            else state.remove(key);
        }
    }
    synchronized Map<String,Object> get(String entity) {
        Map<String,Object> state=states.get(entity);
        return state==null?Collections.emptyMap():Collections.unmodifiableMap(new HashMap<>(state));
    }
    synchronized int size(){return states.size();}
}
