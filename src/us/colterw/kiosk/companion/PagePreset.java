// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import java.util.*;

/** Append-only templates with explicitly selected entities; never discovers or guesses targets. */
final class PagePreset {
    static List<Object> append(Map<String,Object> settings){
        Object existing=settings.get("pages");SidecarMenu.parse(existing);
        List<Object> pages=new ArrayList<>();
        if(existing instanceof List)for(Object page:(List<?>)existing){
            Map<String,Object> copy=new LinkedHashMap<>();
            for(Map.Entry<?,?> e:((Map<?,?>)page).entrySet())copy.put(String.valueOf(e.getKey()),e.getValue());
            List<Object> tiles=new ArrayList<>();
            for(Object tile:(List<?>)copy.get("tiles"))tiles.add(new LinkedHashMap<>((Map<?,?>)tile));
            copy.put("tiles",tiles);pages.add(copy);
        }
        if(pages.size()>=SidecarMenu.MAX_PAGES)throw new IllegalArgumentException("Three pages already exist. Remove a page before adding a preset.");
        String kind=Conversation.text(settings.get("presetKind"),40);
        List<Map<String,Object>> tiles=new ArrayList<>();
        add(tiles,settings,"presetLights","Lights","light|switch");
        if(kind.equals("Room overview")){
            add(tiles,settings,"presetTemperature","Temperature","sensor");
            add(tiles,settings,"presetHumidity","Humidity","sensor");
            add(tiles,settings,"presetPresence","Presence","binary_sensor");
            add(tiles,settings,"presetMedia","Media","media_player");
        }else if(kind.equals("Lights and scenes")){
            add(tiles,settings,"presetSceneOne","Scene 1","scene|script");
            add(tiles,settings,"presetSceneTwo","Scene 2","scene|script");
        }else throw new IllegalArgumentException("Choose a room preset first.");
        if(tiles.isEmpty())throw new IllegalArgumentException("Choose at least one device or scene for this preset.");
        String title=SidecarWire.clean(settings.get("presetTitle"),32).trim();
        if(title.isEmpty())title=kind;
        Map<String,Object> page=new LinkedHashMap<>();page.put("title",title);page.put("tiles",tiles);pages.add(page);
        SidecarMenu.parse(pages);return pages;
    }
    private static void add(List<Map<String,Object>> tiles,Map<String,Object> settings,String key,String label,String domains){
        Object raw=settings.get(key);if(raw==null||"".equals(raw))return;
        if(!(raw instanceof String)||((String)raw).length()>255||!((String)raw).matches("("+domains+")\\.[a-z0-9_]+"))
            throw new IllegalArgumentException("Choose a supported "+label.toLowerCase(Locale.ROOT)+" entity, or clear that field.");
        for(Map<String,Object> tile:tiles)if(raw.equals(tile.get("entity")))throw new IllegalArgumentException("Choose different entities for each preset tile.");
        Map<String,Object> tile=new LinkedHashMap<>();tile.put("label",label);tile.put("entity",raw);tiles.add(tile);
    }
    static String preview(List<Object> pages){
        Map<?,?> page=(Map<?,?>)pages.get(pages.size()-1);
        StringBuilder text=new StringBuilder("Add page \"").append(page.get("title")).append("\" with:\n");
        for(Object raw:(List<?>)page.get("tiles")){
            Map<?,?> tile=(Map<?,?>)raw;String entity=String.valueOf(tile.get("entity"));
            text.append(tile.get("label")).append(": ").append(entity.length()>80?entity.substring(0,77)+"...":entity).append('\n');
        }
        return text.append("Existing pages stay unchanged. You can rename and reorder these tiles afterward.").toString();
    }
}
