package us.colterw.kiosk.companion;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import me.jxl.kiosk.plugins.PluginHost;
final class SidecarExecutorTest {
    static class Host extends PluginTest.Host {
        String key;Map<String,Object> request;int unsubscribed;
        public void haSubscribe(String key,Map<String,Object> request,PluginHost.CommandCallback callback){this.key=key;this.request=request;callback.onResult(true,Collections.emptyMap(),null);}
        public void haUnsubscribe(String key){unsubscribed++;}
    }
    static void run()throws Exception {
        Host host=new Host();SidecarExecutor executor=new SidecarExecutor(host);
        SidecarMenu menu=SidecarMenu.parse(Arrays.asList(PluginTest.m("title","Room","tiles",Arrays.asList(PluginTest.m("label","Lamp","entity","light.test")))));
        SidecarIntent intent=SidecarIntent.parse("{\"type\":\"intent\",\"session\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\",\"sequence\":1,\"revision\":1,\"tile\":\"p0t0\",\"action\":\"off\"}");
        List<String> results=new ArrayList<>();AtomicBoolean valid=new AtomicBoolean(true);
        Map<String,Object> snapshot=PluginTest.m("type","event","event",PluginTest.m("a",PluginTest.m("light.test",PluginTest.m("s","on"))));
        executor.begin(intent,menu,valid::get,results::add);
        PluginTest.check(host.request.get("entity_ids").equals(Collections.singletonList("light.test")),"only requested entity subscribed");
        String event="ks.ha.subscription."+host.key;
        PluginTest.check(executor.event(event,snapshot),"initial snapshot consumed");
        PluginTest.check(host.calls.size()==1&&host.unsubscribed==1,"one service and unsubscribe");
        executor.event(event,snapshot);PluginTest.check(host.calls.size()==1,"duplicate snapshot cannot repeat service");
        host.callback.onResult(true,Collections.emptyMap(),null);
        PluginTest.check(results.equals(Arrays.asList("accepted")),"service acceptance forwarded");
        executor.begin(intent,menu,valid::get,results::add);event="ks.ha.subscription."+host.key;
        valid.set(false);executor.event(event,snapshot);
        PluginTest.check(host.calls.size()==1&&results.get(1).equals("unavailable"),"expired lease never executes");
        valid.set(true);executor.begin(intent,menu,valid::get,results::add);event="ks.ha.subscription."+host.key;
        executor.cancel();executor.event(event,snapshot);PluginTest.check(host.calls.size()==1,"cancel rejects late snapshot");
        executor.begin(intent,menu,valid::get,results::add);event="ks.ha.subscription."+host.key;
        executor.event(event,PluginTest.m("type","event","event",PluginTest.m("a",PluginTest.m("light.test",PluginTest.m("s","unavailable")))));
        PluginTest.check(host.calls.size()==1,"unavailable device never executes");
        executor.begin(intent,menu,valid::get,results::add);event="ks.ha.subscription."+host.key;
        executor.event(event,snapshot);host.callback.onResult(false,Collections.emptyMap(),"failure");executor.tick();
        PluginTest.check(host.calls.size()==2&&results.get(results.size()-1).equals("failed"),"failed service never retries");

        SidecarIntent media=SidecarIntent.parse("{\"type\":\"intent\",\"session\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\",\"sequence\":2,\"revision\":1,\"tile\":\"music\",\"action\":\"volume\",\"value\":0.3}");
        executor.begin(media,menu,"media_player.selected",valid::get,results::add);
        PluginTest.check(host.request.get("entity_ids").equals(Collections.singletonList("media_player.selected")),"music only subscribes configured player");
        executor.event("ks.ha.subscription."+host.key,PluginTest.m("type","event","event",PluginTest.m("a",PluginTest.m("media_player.selected",PluginTest.m("s","playing","a",PluginTest.m("supported_features",4))))));
        PluginTest.check(host.calls.size()==3,"supported volume executes once");
        Map<String,Object> call=host.calls.get(2);
        PluginTest.check("volume_set".equals(call.get("service"))&&((Map<?,?>)call.get("target")).get("entity_id").equals("media_player.selected"),"selected player resolved on host");
        PluginTest.check(((Map<?,?>)call.get("service_data")).get("volume_level").equals(0.3),"absolute volume preserved");
        executor.begin(media,menu,"media_player.selected",valid::get,results::add);
        executor.event("ks.ha.subscription."+host.key,PluginTest.m("type","event","event",PluginTest.m("a",PluginTest.m("media_player.selected",PluginTest.m("s","playing","a",PluginTest.m("supported_features",1))))));
        PluginTest.check(host.calls.size()==3,"unsupported volume rejected using fresh feature bits");
        executor.begin(media,menu,"",valid::get,results::add);
        PluginTest.check(results.get(results.size()-1).equals("unavailable")&&host.calls.size()==3,"unselected player grants no authority");
        PluginTest.check(SidecarActions.entityFor(menu,"music","light.test")==null,"music cannot target a non-player");
        SidecarStates projection=new SidecarStates(menu,"media_player.selected");
        projection.apply(PluginTest.m("a",PluginTest.m("media_player.selected",PluginTest.m("s","paused","a",PluginTest.m("supported_features",16384,"media_title","Paused song")))));
        Map<String,Object> paused=projection.music("media_player.selected");
        PluginTest.check(Boolean.TRUE.equals(paused.get("active"))&&Boolean.FALSE.equals(paused.get("playing"))&&"Paused song".equals(paused.get("title")),"paused view keeps title and resume control");
        PluginTest.check(Boolean.TRUE.equals(paused.get("can_play"))&&Boolean.FALSE.equals(paused.get("can_volume")),"unsupported controls disabled");

        projection.apply(PluginTest.m("a",PluginTest.m("media_player.selected",PluginTest.m("s","playing","a",PluginTest.m(
            "supported_features",16385,"media_content_id","library://track/1","media_title","Test song","entity_picture","/cover.jpg")))));
        projection.apply(PluginTest.m("c",PluginTest.m("media_player.selected",PluginTest.m("+",PluginTest.m("s","idle")))));
        Map<String,Object> loadedIdle=projection.music("media_player.selected");
        PluginTest.check(Boolean.TRUE.equals(loadedIdle.get("active"))&&Boolean.FALSE.equals(loadedIdle.get("playing"))
            &&"Test song".equals(loadedIdle.get("title")),"idle with a resumable loaded track keeps artwork eligible and shows Play");
        for(String state:Arrays.asList("off","unavailable","unknown")){
            projection.apply(PluginTest.m("c",PluginTest.m("media_player.selected",PluginTest.m("+",PluginTest.m("s",state)))));
            PluginTest.check(Boolean.FALSE.equals(projection.music("media_player.selected").get("active")),"inactive player cannot keep stale cover");
        }
        projection.apply(PluginTest.m("c",PluginTest.m("media_player.selected",PluginTest.m("+",PluginTest.m("s","idle"),"-",PluginTest.m("a",Arrays.asList("media_content_id"))))));
        PluginTest.check(Boolean.FALSE.equals(projection.music("media_player.selected").get("active")),"idle without a loaded track clears cover");
        projection.apply(PluginTest.m("a",PluginTest.m("media_player.selected",PluginTest.m("s","idle","a",PluginTest.m(
            "supported_features",0,"media_content_id","library://track/1","media_title","Test song")))));
        PluginTest.check(Boolean.FALSE.equals(projection.music("media_player.selected").get("active")),"idle without resume support stays inactive");

        SidecarIntent dim=SidecarIntent.parse("{\"type\":\"intent\",\"session\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\",\"sequence\":3,\"revision\":1,\"tile\":\"p0t0\",\"action\":\"brightness\",\"value\":35}");
        executor.begin(dim,menu,valid::get,results::add);
        executor.event("ks.ha.subscription."+host.key,PluginTest.m("type","event","event",PluginTest.m("a",PluginTest.m("light.test",PluginTest.m("s","on","a",PluginTest.m("supported_color_modes",Arrays.asList("onoff")))))));
        PluginTest.check(host.calls.size()==3,"on/off light cannot be dimmed");
        executor.begin(dim,menu,valid::get,results::add);
        executor.event("ks.ha.subscription."+host.key,PluginTest.m("type","event","event",PluginTest.m("a",PluginTest.m("light.test",PluginTest.m("s","on","a",PluginTest.m("supported_color_modes",Arrays.asList("color_temp")))))));
        PluginTest.check(host.calls.size()==4&&((Map<?,?>)host.calls.get(3).get("service_data")).get("brightness_pct").equals(35.0),"fresh dimming capability permits absolute percentage");
        projection.apply(PluginTest.m("a",PluginTest.m("light.test",PluginTest.m("s","on","a",PluginTest.m("supported_color_modes",Arrays.asList("brightness"),"brightness",128)))));
        PluginTest.check(Boolean.TRUE.equals(projection.screen(menu).get(0).get("can_brightness"))&&((Number)projection.screen(menu).get(0).get("brightness")).intValue()==50,"brightness projection matches HA scale");
        projection.envelope(PluginTest.m("type","disconnected"));
        PluginTest.check(Boolean.FALSE.equals(projection.screen(menu).get(0).get("can_brightness")),"disconnect disables dimming");
    }
}
