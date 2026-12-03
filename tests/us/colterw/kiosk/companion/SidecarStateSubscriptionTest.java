package us.colterw.kiosk.companion;

import java.util.*;
import me.jxl.kiosk.plugins.PluginHost;
import static us.colterw.kiosk.companion.PluginTest.*;

final class SidecarStateSubscriptionTest {
    static final class Host extends PluginTest.Host {
        String key;
        int attempts,unsubscribes;
        PluginHost.CommandCallback result;
        @Override public void haSubscribe(String key,Map<String,Object> message,PluginHost.CommandCallback cb){
            this.key=key;result=cb;attempts++;
        }
        @Override public void haUnsubscribe(String key){unsubscribes++;}
    }
    static void run() {
        Host h=new Host();long[] now={0};
        SidecarStates states=new SidecarStates(SidecarMenu.parse(Arrays.asList(m("title","Test","tiles",
            Arrays.asList(m("label","Lamp","entity","light.test"))))));
        SidecarStateSubscription feed=new SidecarStateSubscription(h,states,()->now[0]);
        feed.tick();check(h.attempts==1,"initial attempt");
        String old=h.key;PluginHost.CommandCallback oldCallback=h.result;
        h.result.onResult(false,null,"offline");
        now[0]=1999;feed.tick();check(h.attempts==1,"bounded retry delay");
        now[0]=2000;feed.tick();check(h.attempts==2,"initial failure retries");
        oldCallback.onResult(false,null,"late");
        check(h.unsubscribes==1,"old callback cannot cancel new feed");
        check(!feed.event("ks.ha.subscription."+old,m("type","ended")),"old events ignored");
        h.result.onResult(true,null,null);
        now[0]=17000;feed.tick();check(h.attempts==2&&h.unsubscribes==2,"missing snapshot times out");
        now[0]=21000;feed.tick();check(h.attempts==3,"failure backoff increases");
        Map<String,Object> full=m("type","event","event",m("a",m("light.test",m("s","on","a",m()))));
        feed.event("ks.ha.subscription."+h.key,full);
        feed.event("ks.ha.subscription."+h.key,m("type","resubscribed"));
        check(states.size()==1,"acknowledgement preserves already received snapshot");
        now[0]=1000000;feed.tick();check(h.attempts==3,"quiet healthy feed never expires");
        feed.event("ks.ha.subscription."+h.key,m("type","disconnected"));
        check(states.size()==0,"disconnect clears stale values");
        feed.event("ks.ha.subscription."+h.key,full);
        now[0]+=20000;feed.tick();check(h.attempts==3,"host auto recovery retained");
        feed.event("ks.ha.subscription."+h.key,m("type","too_large"));
        check(states.size()==0,"lost state snapshot clears cache");
        now[0]+=2000;feed.tick();check(h.attempts==4,"healthy snapshot resets backoff");
        feed.close();h.result.onResult(false,null,"late");now[0]+=100000;feed.tick();
        check(h.attempts==4,"closed feed does not retry");
    }
}
