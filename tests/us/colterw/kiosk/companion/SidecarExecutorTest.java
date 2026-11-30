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
    }
}
