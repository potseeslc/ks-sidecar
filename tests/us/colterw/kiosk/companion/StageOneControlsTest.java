package us.colterw.kiosk.companion;
import java.util.*;
import static us.colterw.kiosk.companion.PluginTest.*;
final class StageOneControlsTest {
 static void run()throws Exception{
  String[] entities={"input_boolean.test","fan.test","button.test","input_button.test","automation.test","scene.test","script.test"};
  for(String entity:entities)check(EditorLayout.selectableEntity(entity),"supported entity available in editor picker: "+entity);
  for(String entity:new String[]{"lock.front","climate.test","camera.test","fan.","fan.test/other","unknown.test"})
   check(!EditorLayout.selectableEntity(entity),"unsupported or malformed picker entity excluded");
  String[] services={"turn_on","turn_on","press","press","trigger","turn_on","turn_on"};
  for(int i=0;i<entities.length;i++){
   boolean toggle=i<2;
   Map<String,Object> opts=toggle?m("confirmation_mode","both","confirm_message","Continue?","confirm_yes","Do it","confirm_no","Cancel"):m("confirmation_required",true);
   Map<String,Object> tile=m("type",toggle?"default_switch":"action","label","Test","entity",entities[i],"options",opts);
   List<Object> tiles=new ArrayList<>(Collections.nCopies(9,null));tiles.set(8,tile);
   Map<String,Object> doc=m("version",2,"home","room","pages",Arrays.asList(m("id","room","title","Room","grid",9,"tiles",tiles)),"screensaver",m("mode","none","timeoutSeconds",20));
   check(EditorLayout.fromSettings(EditorLayout.settings(doc)).equals(doc),"options survive structured settings");
   SidecarMenu menu=EditorLayout.menu(EditorLayout.JSON.toJson(doc),"");
   String wire=SidecarWire.config("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",1,menu);
   check(wire.contains("\"confirm\":3")&&!wire.contains(entities[i]),"confirmation goes to panel, entity stays on Dot");
   SidecarActions actions=new SidecarActions(menu,"test",1);
   Map<String,Object> call=actions.accept("test",1,1,"p0t8",toggle?"on":"activate",null,i==2||i==3||i==5?"unknown":"off",0,false);
   check(call.get("service").equals(services[i]),"exact service mapping");
   check(((Map<?,?>)call.get("target")).get("entity_id").equals(entities[i]),"exact selected target");
   if(i==4)check(Boolean.FALSE.equals(((Map<?,?>)call.get("service_data")).get("skip_condition")),"automation conditions preserved");
   try{actions.accept("test",1,2,"p0t8","activate",null,"unavailable",0,false);throw new AssertionError("unavailable action");}catch(IllegalStateException expected){}
   tile.put("options",m("confirmation_mode","invalid"));
   try{EditorLayout.menu(EditorLayout.JSON.toJson(doc),"");throw new AssertionError("invalid options");}catch(IllegalArgumentException expected){}
  }
  System.out.println("Stage-one controls passed");
 }
}
