// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import java.util.*;
import static us.colterw.kiosk.companion.PluginTest.*;
final class PagePresetTest {
    static class Host extends PluginTest.Host {
        Map<String,Object> saved;int saves,confirms;boolean active=true;String status;
        public boolean setupResult(String run,String state,String message){status=state;return active;}
        public boolean confirmSetup(String run,String title,String message,String label){confirms++;check(message.length()<=1000,"bounded confirmation");return active;}
        public void updateSettings(Map<String,Object> values){saves++;saved=values;check(values.size()==1&&values.containsKey("pages"),"only pages persisted");}
    }
    static void rejected(Map<String,Object> settings){try{PagePreset.append(settings);throw new AssertionError("invalid preset accepted");}catch(IllegalArgumentException expected){}}
    static void run(){
        Map<String,Object> selected=m("presetKind","Room overview","presetTitle","Game Room","presetLights","switch.game","presetTemperature","sensor.temperature","presetMedia","media_player.game");
        List<Object> first=PagePreset.append(selected);check(first.size()==1,"new page");SidecarMenu parsed=SidecarMenu.parse(first);check(parsed.bindings().size()==3,"only selected targets");
        selected.put("pages",first);List<Object> second=PagePreset.append(selected);check(second.size()==2&&first.size()==1,"append without mutating existing list");
        check(second.get(0).equals(first.get(0))&&second.get(0)!=first.get(0),"existing page preserved in detached copy");
        selected.put("pages",Arrays.asList(first.get(0),first.get(0),first.get(0)));rejected(selected);selected.remove("pages");
        rejected(m("presetKind","Room overview"));rejected(m("presetKind","Unknown","presetLights","switch.game"));rejected(m("presetKind","Room overview","presetLights","lock.front"));
        rejected(m("presetKind","Room overview","presetTemperature","sensor.same","presetHumidity","sensor.same"));
        List<Object> scenes=PagePreset.append(m("presetKind","Lights and scenes","presetSceneOne","scene.movie","presetPresence","not.valid"));check(SidecarMenu.parse(scenes).bindings().size()==1,"hidden other-preset fields ignored");
        long[] now={1};boolean[] allowed={true};int[] applied={0};Host host=new Host();
        PagePresetSetup setup=new PagePresetSetup(host,pages->{applied[0]++;SidecarMenu.parse(pages);},()->allowed[0],()->now[0]);
        setup.configure(selected);setup.event("settings.button",m("id","addPresetPage","run","a"));check(host.confirms==1&&host.saves==0,"no write before confirmation");
        setup.event("settings.confirm",m("run","other","accepted",true));check(host.saves==0,"stale run ignored");
        setup.event("settings.confirm",m("run","a","accepted",true));setup.event("settings.confirm",m("run","a","accepted",true));check(host.saves==1&&applied[0]==1,"exactly one save/apply");
        setup.event("settings.button",m("id","addPresetPage","run","b"));setup.configure(selected);setup.event("settings.confirm",m("run","b","accepted",true));check(host.saves==1,"settings edits invalidate confirmation");
        setup.event("settings.button",m("id","addPresetPage","run","c"));now[0]+=120000;setup.event("settings.confirm",m("run","c","accepted",true));check(host.saves==1,"expired confirmation rejected");
        setup.event("settings.button",m("id","addPresetPage","run","d"));setup.event("settings.cancel",m("run","d"));setup.event("settings.confirm",m("run","d","accepted",true));check(host.saves==1,"cancel rejected");
        setup.event("settings.button",m("id","addPresetPage","run","e"));allowed[0]=false;setup.event("settings.confirm",m("run","e","accepted",true));check(host.saves==1,"update start invalidates pending change");
        allowed[0]=true;setup.event("settings.button",m("id","addPresetPage","run","f"));host.active=false;setup.event("settings.confirm",m("run","f","accepted",true));check(host.saves==1,"host-expired run cannot write");setup.close();
    }
}
