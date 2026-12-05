package us.colterw.kiosk.companion;
import java.util.*;
import static us.colterw.kiosk.companion.PluginTest.*;
final class EditorLayoutTest {
 static void run()throws Exception{
  List<Object> tiles=new ArrayList<>(Collections.nCopies(9,null));tiles.set(8,m("type","default_switch","label","Lamp","entity","switch.lamp","color","#123456"));
  Map<String,Object> doc=m("version",2,"home","room","pages",Arrays.asList(m("id","room","title","Room","grid",9,"tiles",tiles)),"screensaver",m("mode","none","timeoutSeconds",20));
  check(EditorLayout.fromSettings(EditorLayout.settings(doc)).equals(doc),"structured settings preserve layout");
  String json=EditorLayout.JSON.toJson(doc);SidecarMenu menu=EditorLayout.menu(json,"");
  check(menu.custom()&&menu.entityFor("p0t8").equals("switch.lamp"),"ninth slot bound");
  String wire=SidecarWire.config("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",1,menu);
  check(wire.contains("\"grid\":9")&&wire.contains("\"saver\":0")&&!wire.contains("switch.lamp"),"bounded layout projection");
  check(new SidecarStates(menu).screen(menu).size()==9,"snapshot includes empty positions");
  for(String bad:Arrays.asList(json.replace("switch.lamp","lock.door"),json.replace("default_switch","webhook"),json.replace("123456","zzzzzz"),json.replace("\"grid\":9","\"grid\":6"))){try{EditorLayout.menu(bad,"");throw new AssertionError("invalid layout accepted");}catch(IllegalArgumentException expected){}}
  Map<String,Object> tile=(Map<String,Object>)tiles.get(8);tile.put("options",m("confirm","both"));
  try{EditorLayout.menu(EditorLayout.JSON.toJson(doc),"");throw new AssertionError("unsupported options accepted");}catch(IllegalArgumentException expected){}
  SidecarIntent intent=SidecarIntent.parse("{\"type\":\"intent\",\"session\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\",\"sequence\":2,\"revision\":1,\"tile\":\"p0t8\",\"action\":\"on\"}");
  check(intent.tile.equals("p0t8"),"ninth slot action is accepted");
  System.out.println("Editor layout validation passed");
 }
}
