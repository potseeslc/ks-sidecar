package us.colterw.kiosk.companion;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
final class SidecarTransportTest {
    static void check(boolean ok){if(!ok)throw new AssertionError("Direct transport invariant");}
    static final class Fake implements DirectSidecar.Transport {
        final PanelConnection.Listener listener;
        final CountDownLatch connected=new CountDownLatch(1);
        final List<String> sent=new ArrayList<>();boolean closed;
        Fake(PanelConnection.Listener listener){this.listener=listener;}
        public void connect(String a,String p,String c){listener.opened();connected.countDown();}
        public boolean send(String text){sent.add(text);return !closed;}
        public void close(){closed=true;listener.closed();}
    }
    static void run()throws Exception {
        String session="aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        String metrics="\"diagnostics\":{\"uptime_ms\":1234,\"internal_free\":70000,\"internal_min\":60000,\"internal_largest\":32000,\"psram_free\":6000000,\"psram_largest\":5000000,\"max_loop_gap_ms\":20,\"connections\":1,\"rejected_frames\":0}";
        String diagnostic="{\"type\":\"heartbeat\",\"session\":\""+session+"\",\"sequence\":1,"+metrics+"}";
        check(SidecarWire.reply(diagnostic).diagnostics.get("internal_free")==70000);
        for(String invalid:Arrays.asList(diagnostic.replace("70000","-1"),diagnostic.replace("70000","1.5"),
            diagnostic.replace("internal_free","unexpected"),diagnostic.replace("heartbeat","hello"),
            diagnostic.replace("\"rejected_frames\":0","\"connections\":0"),
            diagnostic.replace(",\"rejected_frames\":0",""))){
            try{SidecarWire.reply(invalid);throw new AssertionError("Invalid diagnostic accepted");}
            catch(java.io.IOException expected){}
        }
        String intent="{\"type\":\"intent\",\"session\":\""+session+"\",\"sequence\":1,\"revision\":1,\"tile\":\"p0t0\",\"action\":\"on\"}";
        check(SidecarIntent.parse(intent).action.equals("on"));
        check(SidecarIntent.parse(intent.replace("\"on\"","\"brightness\",\"value\":30")).value==30);
        for(String invalid:Arrays.asList(intent+"x",intent.replace("p0t0","light.private"),
            intent.replace("\"on\"","\"toggle\""),intent.replace("\"on\"","\"volume\",\"value\":2"),
            intent.replace("\"on\"","\"on\",\"value\":1"),intent.replace("\"on\"","\"brightness\""),
            intent.replace("\"on\"","\"brightness\",\"value\":\"30\""),
            intent.replace("\"sequence\":1","\"sequence\":1,\"sequence\":2"),
            intent.replace("\"revision\":1","\"revision\":0"),intent.replace("p0t0","p3t0"),
            intent.replace("\"on\"","\"brightness\",\"value\":1e999"))) {
            try{SidecarIntent.parse(invalid);throw new AssertionError("Malformed intent accepted");}
            catch(java.io.IOException expected){}
        }
        String hello="{\"type\":\"hello\",\"session\":\""+session+"\",\"sequence\":0,\"protocol\":1,\"width\":480,\"height\":480,\"capabilities\":[\"voice\"]}";
        check(SidecarWire.reply(hello).capabilities.contains("voice"));
        check(SidecarWire.reply(hello).minor==0);
        check(SidecarWire.reply(hello.replace("\"protocol\":1","\"protocol\":1,\"minor\":1")).minor==1);
        check(SidecarWire.hello(session).contains("\"minor\":1"));
        for(String minor:Arrays.asList("-1","1.5","256","null","\"1\"")){
            try{SidecarWire.reply(hello.replace("\"protocol\":1","\"protocol\":1,\"minor\":"+minor));throw new AssertionError("invalid minor accepted");}catch(java.io.IOException expected){}
        }
        try{SidecarWire.reply(diagnostic.replace("\"sequence\":1","\"sequence\":1,\"minor\":1"));throw new AssertionError("minor outside hello");}catch(java.io.IOException expected){}

        for(String invalid:Arrays.asList(hello+"x",hello.replace("\"sequence\":0","\"sequence\":\"0\""),
            hello.replace("\"sequence\":0","\"sequence\":0,\"sequence\":1"),
            hello.replace("\"sequence\":0","\"sequence\":9007199254740992"),
            hello.replace("\"voice\"","\"voice\",\"voice\""))){
            try{SidecarWire.reply(invalid);throw new AssertionError("Malformed reply accepted");}
            catch(java.io.IOException expected){}
        }
        Map<String,Object> escaped=new HashMap<>();escaped.put("phase","speaking");
        escaped.put("answer",new String(new char[4000]).replace('\0','\u2028'));
        escaped.put("command","quotes \" and backslash \\ and \n");
        check(SidecarWire.voice(session,1,"turn",escaped).getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=20480);
        check(!SidecarWire.clean("a\0b",3).contains("\0"));
        SidecarMenu menu=SidecarMenu.parse(Arrays.asList(PluginTest.m("title","Game Room","tiles",Arrays.asList(PluginTest.m("label","Lights","entity","light.private_entity")))));
        String config=SidecarWire.config(session,1,menu);check(config.contains("Game Room")&&!config.contains("private_entity"));
        SidecarStates cache=new SidecarStates(menu);
        cache.apply(PluginTest.m("a",PluginTest.m("light.private_entity",PluginTest.m("s","on","a",PluginTest.m("brightness",128)))));
        String state=SidecarWire.states(session,2,cache.screen(menu));
        check(state.contains("50%")&&state.contains("p0t0")&&!state.contains("private_entity"));
        cache.envelope(PluginTest.m("type","disconnected"));check(SidecarWire.states(session,3,cache.screen(menu)).contains("\"available\":false"));
        SidecarStates musicCache=new SidecarStates(menu,"media_player.room");
        musicCache.apply(PluginTest.m("a",PluginTest.m("media_player.room",PluginTest.m("s","playing","a",PluginTest.m("media_title","Morning","media_artist","Beck")),"media_player.other",PluginTest.m("s","playing"))));
        check(musicCache.size()==1&&musicCache.entities().size()==2);
        String musicFrame=SidecarWire.music(session,3,musicCache.music("media_player.room"));
        check(musicFrame.contains("Morning")&&musicFrame.contains("Beck")&&!musicFrame.contains("media_player"));
        musicCache.envelope(PluginTest.m("type","disconnected"));
        check(SidecarWire.music(session,4,musicCache.music("media_player.room")).contains("\"playing\":false"));
        AtomicLong clock=new AtomicLong(1000);List<Fake> connections=new ArrayList<>();
        String hex=new String(new char[64]).replace('\0','a');
        // Test negotiation at the transport boundary: incompatible replies must
        // close before any config, state, voice, or command can leave the host.
        for(int[] version:new int[][]{{1,0},{1,1},{1,2},{2,0}}){
            List<Fake> versionConnections=new ArrayList<>();
            DirectSidecar candidate=new DirectSidecar("192.168.1.2",hex,hex,l->{Fake f=new Fake(l);versionConnections.add(f);return f;},clock::get);
            candidate.tick("",0,Collections.emptyMap());Fake panel=versionConnections.get(0);
            check(panel.connected.await(2,TimeUnit.SECONDS));candidate.tick("",0,Collections.emptyMap());
            String candidateSession=SidecarWire.reply(panel.sent.get(0)).session;
            String greeting=hello.replace(session,candidateSession).replace("\"protocol\":1","\"protocol\":"+version[0]+",\"minor\":"+version[1]);
            panel.listener.message(greeting);
            boolean compatible=version[0]==1&&version[1]<=1;
            check(candidate.ready()==compatible);
            if(compatible)check(candidate.status().contains("protocol 1."+version[1]));
            else {
                check(panel.closed&&candidate.status().contains("incompatible"));
                candidate.tick("new",1000,PluginTest.m("phase","speaking","answer","Must not send"));
                check(panel.sent.size()==1);
            }
            candidate.close();
        }
        DirectSidecar direct=new DirectSidecar("192.168.1.2",hex,hex,l->{Fake f=new Fake(l);connections.add(f);return f;},clock::get);
        Map<String,Object> view=new HashMap<>();view.put("phase","speaking");view.put("command","test");view.put("answer","answer");
        direct.tick("old",500,view);Fake first=connections.get(0);check(first.connected.await(2,TimeUnit.SECONDS));
        direct.tick("old",500,view);check(first.sent.size()==1);
        String realSession=SidecarWire.reply(first.sent.get(0)).session;
        first.listener.message(hello.replace(session,realSession));check(direct.ready());check(direct.status().contains("protocol 1.0"));
        direct.tick("old",500,view);check(first.sent.size()==1); // no replay after greeting
        clock.set(1100);direct.tick("new",1100,view);check(first.sent.size()==2&&first.sent.get(1).contains("\"type\":\"voice\""));
        direct.tick("new",1100,view);check(first.sent.size()==2); // coalesced unchanged text
        clock.set(4100);direct.tick("new",1100,view);check(first.sent.get(2).contains("heartbeat"));
        first.listener.message(diagnostic.replace(session,realSession));
        check(direct.status().contains("68 KiB free")&&!direct.status().contains("stale"));
        clock.set(14100);direct.tick("new",1100,view);check(first.closed&&!direct.ready());
        check(direct.status().contains("diagnostics stale"));
        first.listener.message(hello.replace(session,realSession));check(!direct.ready()); // late generation
        check(direct.status().contains("transport resets 1; last: Panel connection timed out (0s ago)"));
        // Recovery must not erase the prior cause; stale callbacks must not count twice.
        clock.set(15100);direct.tick("new",1100,view);
        Fake recovered=connections.get(1);check(recovered.connected.await(2,TimeUnit.SECONDS));
        direct.tick("new",1100,view);
        String recoveredSession=SidecarWire.reply(recovered.sent.get(0)).session;
        recovered.listener.message(hello.replace(session,recoveredSession));
        check(direct.ready()&&direct.status().contains("transport resets 1; last: Panel connection timed out (1s ago)"));
        first.listener.closed();check(direct.ready()&&direct.status().contains("transport resets 1;"));
        recovered.listener.closed(PanelConnection.CloseKind.SOCKET_TIMEOUT);
        check(!direct.ready()&&direct.status().contains("transport resets 2; last: Panel disconnected (SOCKET_TIMEOUT); reconnecting (0s ago)"));
        recovered.listener.closed();check(direct.status().contains("transport resets 2;"));
        check(PanelConnection.classify(new java.net.SocketTimeoutException("secret"))==PanelConnection.CloseKind.SOCKET_TIMEOUT);
        check(PanelConnection.classify(new javax.net.ssl.SSLException("secret"))==PanelConnection.CloseKind.TLS_ERROR);
        check(PanelConnection.classify(new java.io.IOException("secret"))==PanelConnection.CloseKind.IO_ERROR);
        check(PanelConnection.classify(new RuntimeException("secret"))==PanelConnection.CloseKind.TRANSPORT_ERROR);
        check(!direct.status().contains("secret"));
        direct.close();clock.set(30000);direct.tick("another",30000,view);check(connections.size()==2);
        List<Fake> clockConnections=new ArrayList<>();clock.set(1000);
        DirectSidecar clockDirect=new DirectSidecar("192.168.1.2",hex,hex,l->{Fake f=new Fake(l);clockConnections.add(f);return f;},clock::get);
        clockDirect.clockSettings(new SidecarClock(PluginTest.m("timeZone","America/Denver")));
        clockDirect.tick("",0,view);Fake clockPanel=clockConnections.get(0);check(clockPanel.connected.await(2,TimeUnit.SECONDS));
        clockDirect.tick("",0,view);String clockSession=SidecarWire.reply(clockPanel.sent.get(0)).session;
        clockPanel.listener.message(hello.replace(session,clockSession).replace("[\"voice\"]","[\"voice\",\"clock\"]"));
        clock.set(1100);clockDirect.tick("clock-turn",1100,view);
        check(clockPanel.sent.get(1).contains("\"type\":\"voice\"")); // voice before initial clock
        clockDirect.tick("clock-turn",1100,view);check(clockPanel.sent.get(2).contains("\"type\":\"clock\""));
        clockDirect.tick("clock-turn",1100,view);check(clockPanel.sent.size()==3); // no per-tick clock traffic
        clockDirect.close();
        List<Fake> roomConnections=new ArrayList<>();clock.set(1000);
        DirectSidecar roomDirect=new DirectSidecar("192.168.1.2",hex,hex,l->{Fake f=new Fake(l);roomConnections.add(f);return f;},clock::get);
        roomDirect.tick("",0,view);Fake room=roomConnections.get(0);check(room.connected.await(2,TimeUnit.SECONDS));
        roomDirect.tick("",0,view);String roomSession=SidecarWire.reply(room.sent.get(0)).session;
        room.listener.message(hello.replace(session,roomSession).replace("[\"voice\"]","[\"voice\",\"menus\",\"states\",\"levels\"]"));
        roomDirect.tick("",0,view);check(room.sent.get(1).contains("\"type\":\"config\""));
        roomDirect.tick("",0,view);check(room.sent.get(2).contains("\"type\":\"state\""));
        roomDirect.tick("",0,view);check(room.sent.size()==3);
        clock.set(1100);roomDirect.tick("level-turn",1100,view,Collections.emptyList(),0.5);
        check(room.sent.get(3).contains("\"type\":\"voice\""));
        roomDirect.tick("level-turn",1100,view,Collections.emptyList(),0.5);check(room.sent.get(4).contains("\"type\":\"level\""));
        clock.set(1224);roomDirect.tick("level-turn",1100,view,Collections.emptyList(),0.6);check(room.sent.size()==5);
        clock.set(1225);roomDirect.tick("level-turn",1100,view,Collections.emptyList(),0.6);check(room.sent.size()==6);
        room.listener.message(intent.replace(session,roomSession));
        DirectSidecar.PendingIntent tap=roomDirect.pollIntent();
        check(tap!=null&&roomDirect.currentIntent(tap)&&roomDirect.pollIntent()==null);
        roomDirect.completeIntent(tap,"accepted");
        check(!roomDirect.currentIntent(tap));
        roomDirect.tick("level-turn",1100,view);
        check(room.sent.get(room.sent.size()-1).contains("\"status\":\"accepted\""));
        room.listener.message(intent.replace(session,roomSession).replace("\"sequence\":1","\"sequence\":2"));
        DirectSidecar.PendingIntent expired=roomDirect.pollIntent();check(expired!=null);
        clock.set(6225);check(!roomDirect.currentIntent(expired));
        roomDirect.completeIntent(expired,"accepted");
        roomDirect.tick("level-turn",1100,view);
        check(room.sent.get(room.sent.size()-1).contains("\"status\":\"unavailable\""));
        room.listener.message(intent.replace(session,roomSession).replace("\"sequence\":1","\"sequence\":3"));
        DirectSidecar.PendingIntent cancelled=roomDirect.pollIntent();check(cancelled!=null);
        roomDirect.close();check(!roomDirect.currentIntent(cancelled));
        roomDirect.completeIntent(cancelled,"accepted");check(roomDirect.pollIntent()==null);
        List<Fake> musicConnections=new ArrayList<>();clock.set(1000);
        DirectSidecar musicDirect=new DirectSidecar("192.168.1.2",hex,hex,l->{Fake f=new Fake(l);musicConnections.add(f);return f;},clock::get);
        musicDirect.music(PluginTest.m("playing",true,"title","Morning","artist","Beck"),new ArtworkWorker.Image(new byte[ArtworkRaster.BYTES]));
        musicDirect.tick("",0,view);Fake player=musicConnections.get(0);check(player.connected.await(2,TimeUnit.SECONDS));
        musicDirect.tick("",0,view);String playerSession=SidecarWire.reply(player.sent.get(0)).session;
        player.listener.message(hello.replace(session,playerSession).replace("[\"voice\"]","[\"voice\",\"music_text\"]"));
        musicDirect.tick("",0,view);check(player.sent.size()==2&&player.sent.get(1).contains("Morning"));
        musicDirect.tick("",0,view);check(player.sent.size()==2); // unchanged track coalesced
        musicDirect.music(PluginTest.m("playing",false));musicDirect.tick("",0,view);
        check(player.sent.size()==3&&player.sent.get(2).contains("\"playing\":false"));musicDirect.close();
        List<Fake> artConnections=new ArrayList<>();clock.set(1000);
        DirectSidecar artDirect=new DirectSidecar("192.168.1.2",hex,hex,l->{Fake f=new Fake(l);artConnections.add(f);return f;},clock::get);
        artDirect.music(PluginTest.m("playing",true,"title","Cover"),new ArtworkWorker.Image(new byte[ArtworkRaster.BYTES]));
        artDirect.tick("",0,view);Fake art=artConnections.get(0);check(art.connected.await(2,TimeUnit.SECONDS));
        artDirect.tick("",0,view);String artSession=SidecarWire.reply(art.sent.get(0)).session;
        art.listener.message(hello.replace(session,artSession).replace("[\"voice\"]","[\"voice\",\"music_text\",\"art_rgb565\",\"levels\"]"));
        for(int i=0;i<60;i++){
            clock.addAndGet(125);
            artDirect.tick("art-turn",1125,view,Collections.emptyList(),0.5);
        }
        check(art.sent.stream().filter(x->x.contains("\"type\":\"art_begin\"")).count()==1);
        check(art.sent.stream().filter(x->x.contains("\"type\":\"art_chunk\"")).count()==15);
        check(art.sent.stream().filter(x->x.contains("\"type\":\"art_end\"")).count()==1);
        check(art.sent.stream().filter(x->x.contains("\"type\":\"level\"")).count()>10);
        check(art.sent.get(1).contains("\"type\":\"voice\""));
        artDirect.close();


        List<Fake> ackConnections=new ArrayList<>();clock.set(1000);
        DirectSidecar ackDirect=new DirectSidecar("192.168.1.2",hex,hex,l->{Fake f=new Fake(l);ackConnections.add(f);return f;},clock::get);
        ackDirect.tick("",0,view);Fake ack=ackConnections.get(0);check(ack.connected.await(2,TimeUnit.SECONDS));
        ackDirect.tick("",0,view);String ackSession=SidecarWire.reply(ack.sent.get(0)).session;
        ack.listener.message(hello.replace(session,ackSession).replace("[\"voice\"]","[\"voice\",\"menus\",\"states\",\"config_ack\"]"));
        ackDirect.tick("",0,view);check(ack.sent.get(1).contains("\"type\":\"config\""));
        ackDirect.tick("",0,view);check(ack.sent.size()==2); // no state until applied acknowledgement
        ack.listener.message("{\"type\":\"config_ack\",\"session\":\""+ackSession+"\",\"sequence\":1,\"revision\":1}");
        ackDirect.tick("",0,view);check(ack.sent.size()==3&&ack.sent.get(2).contains("\"type\":\"state\""));
        ack.listener.message(intent.replace(session,ackSession).replace("\"sequence\":1","\"sequence\":2"));
        check(ackDirect.pollIntent()!=null);ackDirect.close();
        List<Fake> timeoutConnections=new ArrayList<>();clock.set(1000);
        DirectSidecar timeoutDirect=new DirectSidecar("192.168.1.2",hex,hex,l->{Fake f=new Fake(l);timeoutConnections.add(f);return f;},clock::get);
        timeoutDirect.tick("",0,view);Fake timeout=timeoutConnections.get(0);check(timeout.connected.await(2,TimeUnit.SECONDS));
        timeoutDirect.tick("",0,view);String timeoutSession=SidecarWire.reply(timeout.sent.get(0)).session;
        timeout.listener.message(hello.replace(session,timeoutSession).replace("[\"voice\"]","[\"voice\",\"menus\",\"states\",\"config_ack\"]"));
        timeoutDirect.tick("",0,view);clock.set(6000);timeoutDirect.tick("",0,view);
        check(timeout.closed&&!timeoutDirect.ready());
        check(timeout.sent.stream().filter(x->x.contains("\"type\":\"config\"")).count()==1);
        timeoutDirect.close();
    }
}
