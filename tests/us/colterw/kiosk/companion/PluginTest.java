package us.colterw.kiosk.companion;

import java.util.*;
import me.jxl.kiosk.plugins.PluginHost;

public final class PluginTest {
    static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    static Map<String,Object> m(Object... pairs) {
        Map<String,Object> map = new HashMap<>();
        for(int i=0;i<pairs.length;i+=2) map.put((String)pairs[i],pairs[i+1]);
        return map;
    }
    static class Host implements PluginHost {
        final List<Map<String,Object>> calls = Collections.synchronizedList(new ArrayList<>());
        volatile CommandCallback callback;
        public void showWindow(String a,String b,String c) { throw new AssertionError("headless"); }
        public void hideWindow() { }
        public void log(String s) { throw new AssertionError("No conversation logging"); }
        public void status(String s,boolean error) { }
        public void subscribe(String s) { }
        public void haCall(Map<String,Object> message,CommandCallback cb) { calls.add(message); callback=cb; }
    }
    public static void main(String[] args) throws Exception {
        SidecarStateSubscriptionTest.run();
        EditorLayoutTest.run();
        StageOneControlsTest.run();
        PagePresetTest.run();
        DiscoveryRecordsTest.run();
        DiscoverySetupTest.run();
        SidecarClockTest.run();
        SidecarTransportTest.run();
        FirmwareUploadTest.run();
        FirmwareReleaseTest.run();
        FirmwareSourceTest.run();
        FirmwareSetupTest.run();
        FirmwareTransportTest.run();
        SidecarExecutorTest.run();
        ArtworkSourceTest.run();
        ArtworkRasterTest.run();
        ArtworkFramesTest.run();
        ArtworkWorkerTest.run();
        check(!PanelConnection.validCredential("short"),"short bearer rejected");
        check(!PanelConnection.validCredential(new String(new char[64]).replace('\0','A')),"noncanonical bearer rejected");
        final int[] transportClosed={0};
        PanelConnection transport=new PanelConnection(new PanelConnection.Listener(){
            public void opened(){throw new AssertionError("closed transport opened");}
            public void message(String text){throw new AssertionError("closed transport delivered data");}
            public void closed(){transportClosed[0]++;}
        });
        check(!transport.send("{}"),"no queue before connect");
        transport.close();transport.close();
        check(transportClosed[0]==1,"transport close is idempotent");
        String hex=new String(new char[64]).replace('\0','a');
        try{transport.connect("192.168.1.2",hex,hex);throw new AssertionError("closed transport reconnected");}
        catch(java.io.IOException expected){}

        SidecarMenu menu=SidecarMenu.parse(Arrays.asList(m("title","Test", "tiles",
            Arrays.asList(m("label","Lamp","entity","light.test")))));
        check("light.test".equals(menu.entityFor("p0t0")),"host retains binding");
        check(!menu.pages().toString().contains("light.test"),"screen has no entity binding");
        check(menu.entityFor("forged")==null,"unknown tile has no authority");
        try { SidecarMenu.parse("invalid");throw new AssertionError("bad menu accepted"); }
        catch(IllegalArgumentException expected) { }
        try { menu.bindings().put("forged","switch.test");throw new AssertionError("mutable bindings"); }
        catch(UnsupportedOperationException expected) { }
        for(String address:Arrays.asList("8.8.8.8","127.0.0.1","192.168.1.256","example.com","172.32.0.1")) {
            try {PanelProbe.privateAddress(address);throw new AssertionError("non-private address accepted");}
            catch(IllegalArgumentException expected) { }
        }
        check(PanelProbe.privateAddress("192.168.1.2").length==4,"private address accepted");
        PanelProbe canceled=new PanelProbe();canceled.close();
        try {canceled.run("192.168.1.2");throw new AssertionError("canceled probe ran");}
        catch(java.io.IOException expected) { }
        SidecarActions actions=new SidecarActions(menu,"connection-a",1);
        Map<String,Object> call=actions.accept("connection-a",1,0,"p0t0","brightness",30.0,"on",0,false);
        check("turn_on".equals(call.get("service")),"brightness action");
        check(((Map<?,?>)call.get("target")).get("entity_id").equals("light.test"),"configured target only");
        try {actions.accept("connection-a",1,0,"p0t0","off",null,"on",0,false);throw new AssertionError("duplicate accepted");}
        catch(IllegalArgumentException expected) { }
        try {actions.accept("old-connection",1,1,"p0t0","off",null,"on",0,false);throw new AssertionError("stale session accepted");}
        catch(IllegalArgumentException expected) { }
        try {actions.accept("connection-a",1,1,"p0t0","brightness",Double.NaN,"on",0,false);throw new AssertionError("NaN accepted");}
        catch(IllegalArgumentException expected) { }
        try {actions.accept("connection-a",1,2,"p0t0","off",null,"unavailable",0,false);throw new AssertionError("offline accepted");}
        catch(IllegalStateException expected) { }
        try {actions.accept("connection-a",1,3,"p0t0","off",null,"on",0,true);throw new AssertionError("dry-run accepted");}
        catch(IllegalStateException expected) { }
        SidecarStates cache=new SidecarStates(menu);
        cache.apply(m("a",m("light.test",m("s","on","a",m("brightness",255,"access_token","secret")),"light.other",m("s","on"))));
        check(cache.size()==1,"only configured states retained");
        check(!cache.get("light.test").containsKey("access_token"),"only safe attributes retained");
        cache.apply(m("c",m("light.test",m("+",m("s","off"),"-",m("a",Arrays.asList("brightness"))))));
        check("off".equals(cache.get("light.test").get("state")),"compressed state delta");
        check(!cache.get("light.test").containsKey("brightness"),"attribute removal");
        cache.apply(m("r",Arrays.asList("light.test")));check(cache.size()==0,"removed state cleared");
        cache.envelope(m("type","event","event",m("a",m("light.test",m("s","on")))));
        check(cache.size()==1,"SDK event envelope unpacked");
        cache.envelope(m("type","disconnected"));check(cache.size()==0,"disconnect clears stale states");
        check(PanelTls.decodePin(String.join("",Collections.nCopies(32,"AF"))).length==32,"SHA256 pin decoding");
        try{PanelTls.decodePin("AF");throw new AssertionError("short pin accepted");}catch(IllegalArgumentException expected){}
        try{PanelTls.verify(new java.security.cert.X509Certificate[0],new byte[32]);throw new AssertionError("empty chain accepted");}catch(java.security.GeneralSecurityException expected){}
        java.security.cert.CertificateFactory cf=java.security.cert.CertificateFactory.getInstance("X.509");
        java.security.cert.X509Certificate first,second;
        try(java.io.InputStream in=new java.io.FileInputStream(args[0])){first=(java.security.cert.X509Certificate)cf.generateCertificate(in);}
        try(java.io.InputStream in=new java.io.FileInputStream(args[1])){second=(java.security.cert.X509Certificate)cf.generateCertificate(in);}
        byte[] firstPin=PanelTls.decodePin(PanelTls.fingerprint(first));
        PanelTls.verify(new java.security.cert.X509Certificate[]{first},firstPin);
        try{PanelTls.verify(new java.security.cert.X509Certificate[]{second},firstPin);throw new AssertionError("changed device identity accepted");}
        catch(java.security.GeneralSecurityException expected){}
        Conversation c = new Conversation();
        c.event("ks.voice.state",m("state","listening"),10);
        c.event("ks.voice.text",m("command","hello","answer","partial","tools",Arrays.asList("private")),20);
        check(c.answer.equals("partial"),"streaming answer");
        check(!c.view().containsKey("tools"),"no tool forwarding");
        c.event("ks.voice.level",m("level",2.0),30);
        check(c.currentLevel(50)==1,"clamp levels");
        check(c.currentLevel(2000)==0,"expire stale levels");
        check(Conversation.level(Double.NaN)==null,"reject NaN");
        check(Conversation.level("0.5")==null,"reject strings");
        c.event("ks.voice.overlay",m("overlay","hidden"),40);
        c.event("ks.voice.text",m("answer","late private text"),50);
        check(c.phase.equals("hidden") && c.answer.isEmpty(),"late text cannot reopen screen");
        c.event("ks.voice.state",m("state","listening"),60);
        check(c.command.isEmpty(),"new turn clears old text");
        c.event("ks.voice.overlay",m("overlay","hidden"),70);
        c.event("ks.voice.state",m("state","responding"),71);
        check(c.phase.equals("hidden"),"late responding cannot reopen dismissed overlay");
        for(String overlay:Arrays.asList("full","docked")) {
            c.event("ks.voice.overlay",m("overlay",overlay),80);
            String previewTurn=c.turn;
            check(c.phase.equals("speaking")&&c.command.isEmpty()&&c.answer.isEmpty(),"idle overlay starts empty");
            c.event("ks.voice.state",m("state","idle"),81);
            c.event("ks.voice.text",m("answer","Announcement","announcement",true),82);
            check(c.phase.equals("announcement")&&c.answer.equals("Announcement"),"idle announcement text displayed");
            c.event("ks.voice.overlay",m("overlay",overlay),83);
            check(c.turn.equals(previewTurn)&&c.answer.equals("Announcement"),"repeated visible event preserves turn");
            c.event("ks.voice.overlay",m("overlay","hidden"),84);
            check(c.answer.isEmpty(),"dismiss announcement clears text");
        }
        c.event("ks.voice.overlay",m("overlay","unknown"),90);
        check(c.phase.equals("hidden"),"unknown overlay cannot open screen");
        String emoji = new String(Character.toChars(0x1f600));
        check(Conversation.text(emoji+emoji,1).equals(emoji),"unicode bounds");
        check(Esp32CompanionPlugin.service("switch.turn_on","_companion_view").isEmpty(),"restrict services");
        Host host = new Host(); Esp32CompanionPlugin plugin = new Esp32CompanionPlugin();
        Map<String,Object> config=m("viewService","test_companion_view","levelService","test_companion_level","dryRun",true);
        plugin.start(host,config);plugin.execute("preview",m());
        plugin.onEvent("ks.voice.level",m("level",0.0));
        java.lang.reflect.Field deadline = Esp32CompanionPlugin.class.getDeclaredField("previewUntil");
        deadline.setAccessible(true);
        check(deadline.getLong(plugin)>0,"background levels preserve preview deadline");
        Thread.sleep(300);
        check(host.calls.isEmpty(),"dry run never writes");
        config.put("dryRun",false);plugin.configure(config);
        Thread.sleep(300);check(host.calls.size()==1,"initial clear");
        plugin.onEvent("ks.voice.state",m("state","listening"));
        for(int i=0;i<100;i++) plugin.onEvent("ks.voice.text",m("command","hello","answer","answer "+i));
        Thread.sleep(300);check(host.calls.size()==1,"bounded in-flight delivery");
        host.callback.onResult(true,null,null);Thread.sleep(300);
        check(host.calls.size()==2,"coalesced view follows ack");
        Map<?,?> data=(Map<?,?>)host.calls.get(1).get("service_data");
        check("answer 99".equals(data.get("answer")),"latest text wins");
        host.callback.onResult(false,null,"private server details");Thread.sleep(300);
        check(host.calls.size()==2,"failure backoff");
        plugin.stop();int count=host.calls.size();Thread.sleep(300);
        check(host.calls.size()==count,"no writes after stop");
        System.out.println("PASS: privacy, lifecycle, Unicode, coalescing, backoff and dry-run tests");
    }
}
