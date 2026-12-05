// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import java.util.*;
import java.util.concurrent.*;
import static us.colterw.kiosk.companion.PluginTest.*;
final class DiscoverySetupTest {
    static class Host extends PluginTest.Host {
        final List<String> statuses=new ArrayList<>();
        String[] ids;
        boolean active=true;
        public boolean setupResult(String run,String state,String message){statuses.add(state);return active;}
        public void setSettingChoices(String key,String[] ids,String[] labels){check(key.equals("discoveredPanel"),"correct choices key");this.ids=ids;}
        public void updateSettings(Map<String,Object> values){throw new AssertionError("Discovery must not mutate destination or trust");}
    }
    static class Scan extends PanelDiscovery {
        final CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
        volatile boolean stopped;
        List<String> scan(){entered.countDown();try{release.await();}catch(InterruptedException interrupted){Thread.currentThread().interrupt();}return Arrays.asList("192.168.1.2");}
        public void close(){stopped=true;release.countDown();}
    }
    static void settle(DiscoverySetup setup,Host host) throws Exception {
        for(int i=0;i<100&&host.ids==null;i++){setup.tick();Thread.sleep(5);}
    }
    static void run() throws Exception {
        Map<String,String> txt=new HashMap<>();
        txt.put("product","ks-sidecar");txt.put("board","guition-esp32-s3-4848s040");txt.put("protocol","1");txt.put("width","480");txt.put("height","480");
        check(PanelDiscovery.compatible(8443,txt,"192.168.1.2"),"supported advertisement");
        for(String address:Arrays.asList("8.8.8.8","127.0.0.1","example.com","192.168.1.255","::1"))check(!PanelDiscovery.compatible(8443,txt,address),"unsafe address rejected");
        check(!PanelDiscovery.compatible(443,txt,"192.168.1.2"),"wrong port rejected");
        for(String key:new ArrayList<>(txt.keySet())){String old=txt.put(key,"wrong");check(!PanelDiscovery.compatible(8443,txt,"192.168.1.2"),"wrong TXT rejected");txt.put(key,old);}
        check("192.168.1.3".equals(PanelDiscovery.effectiveAddress(m("panelAddress","192.168.1.3","discoveredPanel","192.168.1.2"))),"manual override wins");
        check("192.168.1.2".equals(PanelDiscovery.effectiveAddress(m("panelAddress"," ","discoveredPanel","192.168.1.2"))),"explicit discovery selection fallback");
        Host host=new Host();Scan scan=new Scan();DiscoverySetup setup=new DiscoverySetup(host,()->scan);
        check(!setup.event("settings.button",m("id","pairPanel","run","x")),"does not consume pairing");
        setup.event("settings.button",m("id","discoverPanels","run","a"));check(scan.entered.await(1,TimeUnit.SECONDS),"worker started");
        setup.event("settings.button",m("id","discoverPanels","run","b"));check(host.statuses.contains("error"),"overlap rejected");
        scan.release.countDown();settle(setup,host);check(host.ids!=null&&host.ids.length==1,"publishes candidates");setup.close();check(scan.stopped,"scanner closed");
        host=new Host();final Scan canceled=new Scan();setup=new DiscoverySetup(host,()->canceled);
        setup.event("settings.button",m("id","discoverPanels","run","c"));check(canceled.entered.await(1,TimeUnit.SECONDS),"cancel worker started");
        setup.event("settings.cancel",m("run","c"));settle(setup,host);check(host.ids==null&&canceled.stopped,"cancel suppresses stale choices");setup.close();
        host=new Host();final Scan stopped=new Scan();setup=new DiscoverySetup(host,()->stopped);
        setup.event("settings.button",m("id","discoverPanels","run","stop"));check(stopped.entered.await(1,TimeUnit.SECONDS),"stop worker started");
        long before=System.nanoTime();setup.close();check(stopped.stopped&&(System.nanoTime()-before)<2000000000L,"close terminates active scan promptly");check(host.ids==null,"stop publishes no choices");
        host=new Host();final Scan expired=new Scan();setup=new DiscoverySetup(host,()->expired);
        setup.event("settings.choices",m("key","discoveredPanel","run","d"));check(expired.entered.await(1,TimeUnit.SECONDS),"expired worker started");host.active=false;expired.release.countDown();settle(setup,host);check(host.ids==null,"expired run cannot publish");setup.close();
    }
}
