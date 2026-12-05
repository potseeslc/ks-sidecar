// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

import java.util.*;

/** Bounded declarative menu; only the host owns entity bindings. No executable payloads. */
public final class SidecarMenu {
    public static final int MAX_PAGES=3, MAX_TILES=6;
    private final List<Map<String,Object>> pages;
    private final Map<String,String> entities;
    private final boolean custom;
    SidecarMenu(List<Map<String,Object>> p,Map<String,String> e,boolean custom){pages=Collections.unmodifiableList(p);entities=Collections.unmodifiableMap(e);this.custom=custom;}
    boolean custom(){return custom;}
    private SidecarMenu(List<Map<String,Object>> p, Map<String,String> e) {
        custom=false;pages=Collections.unmodifiableList(p); entities=Collections.unmodifiableMap(e);
    }
    public static SidecarMenu parse(Object input) {
        List<Map<String,Object>> pages=new ArrayList<>();Map<String,String> bindings=new LinkedHashMap<>();
        if (input==null) return new SidecarMenu(pages,bindings);
        if (!(input instanceof List)) throw new IllegalArgumentException("Invalid pages");
        List<?> rows=(List<?>)input;
        if(rows.size()>MAX_PAGES)throw new IllegalArgumentException("At most three pages");
        for(int i=0;i<rows.size();i++) {
            if(!(rows.get(i) instanceof Map))throw new IllegalArgumentException("Invalid page");
            Map<?,?> row=(Map<?,?>)rows.get(i);String title=label(row.get("title"),"Room");
            Object tiles=row.get("tiles");if(!(tiles instanceof List))throw new IllegalArgumentException("Invalid tiles");
            if(((List<?>)tiles).size()>MAX_TILES)throw new IllegalArgumentException("At most six tiles per page");
            List<Map<String,Object>> result=new ArrayList<>();int j=0;
            for(Object raw:(List<?>)tiles) {
                if(!(raw instanceof Map))throw new IllegalArgumentException("Invalid tile");
                Map<?,?> tile=(Map<?,?>)raw;
                String entity=String.valueOf(tile.get("entity"));
                if(!entity.matches("(light|switch|scene|script|sensor|binary_sensor|media_player)\\.[a-z0-9_]+")||entity.length()>255)
                    throw new IllegalArgumentException("Choose a supported entity");
                String id="p"+i+"t"+j++;bindings.put(id,entity);
                Map<String,Object> view=new LinkedHashMap<>();view.put("id",id);
                view.put("label",label(tile.get("label"),"Device"));
                String domain=entity.substring(0,entity.indexOf('.'));
                view.put("kind",Arrays.asList("light","switch").contains(domain)?"toggle":
                    Arrays.asList("scene","script").contains(domain)?"action":domain.equals("media_player")?"media":"status");
                result.add(Collections.unmodifiableMap(view));
            }
            Map<String,Object> page=new LinkedHashMap<>();page.put("id","p"+i);page.put("title",title);
            page.put("tiles",Collections.unmodifiableList(result));pages.add(Collections.unmodifiableMap(page));
        }
        return new SidecarMenu(pages,bindings);
    }
    private static String label(Object x,String fallback){String s=SidecarWire.clean(x,32).trim();return s.isEmpty()?fallback:s;}
    public List<Map<String,Object>> pages(){return pages;}
    public Map<String,String> bindings(){return entities;}
    public String entityFor(String tile){return entities.get(tile);}
}
