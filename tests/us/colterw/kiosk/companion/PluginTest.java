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
