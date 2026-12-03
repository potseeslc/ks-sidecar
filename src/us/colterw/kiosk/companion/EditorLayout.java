// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import java.util.*;
import com.google.gson.*;
/** Version-2 host validation. Catalog entries are not permissions to execute HA services. */
final class EditorLayout {
 static final List<String> TYPES=Collections.unmodifiableList(Arrays.asList("default_switch","light_brightness","action","sensor","presence","door_window","media","subpage"));
 static final Gson JSON=new Gson();
 static final Map<String,List<String>> OPTIONS=new LinkedHashMap<>();
 static {OPTIONS.put("default_switch",Arrays.asList("confirmation_mode","confirm_message","confirm_yes","confirm_no"));OPTIONS.put("action",Arrays.asList("confirmation_required","confirm_message","confirm_yes","confirm_no"));OPTIONS.put("media",Arrays.asList("media_mode"));}
 static String domains(String type){return type.equals("default_switch")?"light|switch|input_boolean|fan":type.equals("light_brightness")?"light":type.equals("action")?"scene|script|automation|button|input_button":type.equals("media")?"media_player":type.equals("sensor")||type.equals("presence")||type.equals("door_window")?"sensor|binary_sensor":"";}
 static boolean selectableEntity(String entity){
  for(String type:TYPES){String allowed=domains(type);if(!allowed.isEmpty()&&entity.matches("("+allowed+")\\.[a-z0-9_]+"))return true;}
  return false;
 }
 static Map<String,Object> options(Map<String,Object> tile){return tile.get("options")==null?Collections.emptyMap():object(tile.get("options"));}
 static void validateOptions(String type,Map<String,Object> tile){
  Map<String,Object> options=options(tile);
  for(Map.Entry<String,Object> entry:options.entrySet()){
   String key=entry.getKey();Object value=entry.getValue();if(!OPTIONS.getOrDefault(type,Collections.emptyList()).contains(key))throw new IllegalArgumentException("Option not supported yet: "+key);
   if(key.equals("media_mode")){if(!Arrays.asList("cover_art","control_modal","now_playing").contains(value))throw new IllegalArgumentException("Media mode");}
   else if(key.equals("confirmation_mode")){if(!Arrays.asList("","on","off","both").contains(value))throw new IllegalArgumentException("Confirmation mode");}
   else if(key.equals("confirmation_required")){if(!(value instanceof Boolean))throw new IllegalArgumentException("Confirmation flag");}
   else text(value,key.equals("confirm_message")?64:16);
  }
  if(JSON.toJson(options).length()>512)throw new IllegalArgumentException("Tile options exceed saved setting limit");
 }

 static Map<String,Object> object(Object x){if(!(x instanceof Map))throw new IllegalArgumentException("Expected object");return (Map<String,Object>)x;}
 static String text(Object x,int n){if(!(x instanceof String)||((String)x).isEmpty()||((String)x).codePointCount(0,((String)x).length())>n||((String)x).matches("(?s).*[\\x00-\\x1f].*"))throw new IllegalArgumentException("Invalid text");return (String)x;}
 static int integer(Object x,int min,int max){if(!(x instanceof Number))throw new IllegalArgumentException("Expected number");double v=((Number)x).doubleValue();if(!Double.isFinite(v)||v!=Math.floor(v)||v<min||v>max)throw new IllegalArgumentException("Number out of range");return (int)v;}
 static int color(Object x,int fallback){if(x==null)return fallback;if(!(x instanceof String)||!((String)x).matches("#[a-fA-F0-9]{6}"))throw new IllegalArgumentException("Invalid color");return Integer.parseInt(((String)x).substring(1),16);}
 static Map<String,Object> parse(String json,String player){
  if(json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>32768)throw new IllegalArgumentException("Layout too large");
  Map<String,Object> doc=object(JSON.fromJson(json,Object.class));
  if(integer(doc.get("version"),2,2)!=2)throw new IllegalArgumentException("Layout version");
  Object p=doc.get("pages");if(!(p instanceof List)||((List<?>)p).isEmpty()||((List<?>)p).size()>3)throw new IllegalArgumentException("Choose one to three pages");
  List<?> pages=(List<?>)p;Set<String> ids=new HashSet<>();
  for(Object raw:pages){Map<String,Object> page=object(raw);String id=text(page.get("id"),32);if(!id.matches("[a-z][a-z0-9_-]*")||!ids.add(id))throw new IllegalArgumentException("Invalid page ID");}
  if(!ids.contains(doc.get("home")))throw new IllegalArgumentException("Home page missing");
  Map<String,Object> saver=object(doc.get("screensaver"));if(!Arrays.asList("none","clock","music","clock_music").contains(saver.get("mode")))throw new IllegalArgumentException("Invalid screensaver");integer(saver.get("timeoutSeconds"),10,3600);
  for(Object raw:pages){Map<String,Object> page=object(raw);text(page.get("title"),32);int grid=integer(page.get("grid"),6,9);if(grid!=6&&grid!=9)throw new IllegalArgumentException("Choose six or nine tiles");
   if(!(page.get("tiles") instanceof List)||((List<?>)page.get("tiles")).size()!=grid)throw new IllegalArgumentException("Tile count mismatch");
   for(Object item:(List<?>)page.get("tiles")){if(item==null)continue;Map<String,Object> tile=object(item);String type=text(tile.get("type"),32);if(!TYPES.contains(type))throw new IllegalArgumentException("Tile type not supported on this panel: "+type);text(tile.get("label"),32);
    validateOptions(type,tile);
    if(tile.get("icon")!=null&&!"Auto".equals(tile.get("icon")))throw new IllegalArgumentException("Only Auto icons are supported in this firmware");color(tile.get("color"),0x313131);color(tile.get("activeColor"),0xFF8C00);
    if(type.equals("subpage")){if(!ids.contains(tile.get("page"))||page.get("id").equals(tile.get("page")))throw new IllegalArgumentException("Invalid submenu");continue;}
    String entity=text(tile.get("entity"),255);String domains=domains(type);
    if(!entity.matches("("+domains+")\\.[a-z0-9_]+"))throw new IllegalArgumentException("Entity does not match tile type");
    if(type.equals("media")&&!entity.equals(player)&&tile.get("options") instanceof Map&&!"now_playing".equals(object(tile.get("options")).get("media_mode")))throw new IllegalArgumentException("Artwork and controls need the selected music player; choose Status for other players");
   }
  }return doc;
 }
 static Map<String,Object> fromSettings(Map<String,Object> settings){
  if(!Boolean.TRUE.equals(settings.get("hasLayout")))return null;
  Map<String,Object> doc=new LinkedHashMap<>();doc.put("version",2);doc.put("home",settings.get("layoutHome"));
  Map<String,Object> saver=new LinkedHashMap<>();saver.put("mode",settings.get("layoutMode"));saver.put("timeoutSeconds",settings.get("layoutTimeout"));doc.put("screensaver",saver);
  List<Map<String,Object>> pages=new ArrayList<>();Object source=settings.get("layoutPages");if(!(source instanceof List))throw new IllegalArgumentException("Saved layout pages missing");
  for(Object raw:(List<?>)source){Map<String,Object> page=new LinkedHashMap<>(object(raw));List<Object> tiles=new ArrayList<>();
   for(Object item:(List<?>)page.get("tiles")){Map<String,Object> saved=object(item);if("empty".equals(saved.get("type"))){tiles.add(null);continue;}
    Map<String,Object> tile=new LinkedHashMap<>();for(String key:Arrays.asList("type","label","entity","icon","color","activeColor"))if(saved.get(key) instanceof String&&!((String)saved.get(key)).isEmpty())tile.put(key,saved.get(key));
    if("subpage".equals(saved.get("type")))tile.put("page",saved.get("target"));
    if("media".equals(saved.get("type"))&&saved.get("mediaMode") instanceof String&&!((String)saved.get("mediaMode")).isEmpty())tile.put("options",Collections.singletonMap("media_mode",saved.get("mediaMode")));
    if(saved.get("optionsJson") instanceof String&&!((String)saved.get("optionsJson")).isEmpty())tile.put("options",object(JSON.fromJson((String)saved.get("optionsJson"),Object.class)));
    tiles.add(tile);
   }page.put("tiles",tiles);pages.add(page);
  }doc.put("pages",pages);return doc;
 }
 static Map<String,Object> settings(Map<String,Object> doc){
  Map<String,Object> patch=new LinkedHashMap<>();patch.put("hasLayout",true);patch.put("layoutHome",doc.get("home"));Map<String,Object> saver=object(doc.get("screensaver"));patch.put("layoutMode",saver.get("mode"));patch.put("layoutTimeout",saver.get("timeoutSeconds"));
  List<Map<String,Object>> pages=new ArrayList<>();
  for(Object raw:(List<?>)doc.get("pages")){Map<String,Object> page=new LinkedHashMap<>(object(raw));List<Map<String,Object>> tiles=new ArrayList<>();
   for(Object item:(List<?>)page.get("tiles")){Map<String,Object> tile=new LinkedHashMap<>();if(item==null)tile.put("type","empty");else{Map<String,Object> source=object(item);for(String key:Arrays.asList("type","label","entity","icon","color","activeColor"))if(source.containsKey(key))tile.put(key,source.get(key));if(source.containsKey("page"))tile.put("target",source.get("page"));if(source.get("options") instanceof Map)tile.put("optionsJson",JSON.toJson(source.get("options")));}tiles.add(tile);
   }page.put("tiles",tiles);pages.add(page);
  }patch.put("layoutPages",pages);return patch;
 }
 static SidecarMenu menu(String json,String player){
  Map<String,Object> doc=parse(json,player);List<Map<String,Object>> input=new ArrayList<>();for(Object p:(List<?>)doc.get("pages"))input.add(object(p));
  input.sort(Comparator.comparingInt(p->p.get("id").equals(doc.get("home"))?0:1));
  Map<String,String> pageIds=new HashMap<>();for(int i=0;i<input.size();i++)pageIds.put((String)input.get(i).get("id"),"p"+i);
  List<Map<String,Object>> pages=new ArrayList<>();Map<String,String> bindings=new LinkedHashMap<>();Map<String,Object> saver=object(doc.get("screensaver"));
  for(int i=0;i<input.size();i++){Map<String,Object> p=input.get(i),out=new LinkedHashMap<>();String pid="p"+i;out.put("id",pid);out.put("title",p.get("title"));out.put("grid",p.get("grid"));out.put("saver",Arrays.asList("none","clock","music","clock_music").indexOf(saver.get("mode")));out.put("timeout",saver.get("timeoutSeconds"));List<Map<String,Object>> tiles=new ArrayList<>();int n=0;
   for(Object raw:(List<?>)p.get("tiles")){Map<String,Object> t=raw==null?Collections.emptyMap():object(raw),v=new LinkedHashMap<>();String id=pid+"t"+n++;String type=(String)t.get("type");v.put("id",id);v.put("label",t.getOrDefault("label","Empty"));
    String kind=raw==null?"empty":type.equals("subpage")?"subpage":type.equals("media")?"media":type.equals("action")?"action":type.equals("default_switch")||type.equals("light_brightness")?"toggle":"status";
    if(type!=null&&type.equals("media")&&t.get("options") instanceof Map&&"control_modal".equals(object(t.get("options")).get("media_mode")))kind="playback";
    if("media".equals(type)&&(!player.equals(t.get("entity"))||(t.get("options") instanceof Map&&"now_playing".equals(object(t.get("options")).get("media_mode")))))kind="status";
    Map<String,Object> opts=options(t);int confirm=0;
    if(type!=null&&type.equals("default_switch")){Object mode=opts.get("confirmation_mode");confirm="on".equals(mode)?1:"off".equals(mode)?2:"both".equals(mode)?3:0;}
    if(type!=null&&type.equals("action")&&Boolean.TRUE.equals(opts.get("confirmation_required")))confirm=3;
    if(confirm!=0){v.put("confirm",confirm);v.put("confirm_message",opts.getOrDefault("confirm_message",type.equals("action")?"Run this action?":confirm==1?"Turn on this device?":confirm==2?"Turn off this device?":"Toggle this device?"));v.put("confirm_yes",opts.getOrDefault("confirm_yes","Yes"));v.put("confirm_no",opts.getOrDefault("confirm_no","No"));}
    v.put("kind",kind);v.put("target",kind.equals("subpage")?pageIds.get(t.get("page")):"");v.put("icon","");v.put("color",color(t.get("color"),0x313131));v.put("active_color",color(t.get("activeColor"),0xFF8C00));tiles.add(v);if(t.get("entity")!=null)bindings.put(id,(String)t.get("entity"));
   }out.put("tiles",tiles);pages.add(out);
  }return new SidecarMenu(pages,bindings,true);
 }
}
