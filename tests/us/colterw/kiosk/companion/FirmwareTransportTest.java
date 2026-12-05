// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
final class FirmwareTransportTest {
    static void check(boolean value){if(!value)throw new AssertionError("Firmware transport invariant");}
    static final class Fixture implements AutoCloseable {
        final AtomicLong clock=new AtomicLong(1000);
        final List<SidecarTransportTest.Fake> connections=new ArrayList<>();
        final DirectSidecar direct;
        SidecarTransportTest.Fake panel;String session;long replies=1;
        final Map<String,Object> view=PluginTest.m("phase","hidden");
        Fixture(boolean update)throws Exception {
            String pin=String.join("",Collections.nCopies(64,"a"));
            direct=new DirectSidecar("192.168.1.2",pin,pin,l->{SidecarTransportTest.Fake f=new SidecarTransportTest.Fake(l);connections.add(f);return f;},clock::get);
            direct.tick("",0,view);panel=connections.get(0);check(panel.connected.await(2,TimeUnit.SECONDS));
            direct.tick("",0,view);session=SidecarWire.reply(panel.sent.get(0)).session;
            panel.listener.message(SidecarWire.envelope("hello",session,0)+",\"protocol\":1,\"width\":480,\"height\":480,\"capabilities\":[\"voice\",\"menus\",\"states\",\"config_ack\""+(update?",\"signed_ota\"":"")+"]}");
            direct.tick("",0,view);
        }
        void applied()throws Exception{panel.listener.message(SidecarWire.envelope("config_ack",session,replies++)+",\"revision\":1}");}
        void start()throws Exception{byte[] b=FirmwareUploadTest.image();direct.startUpdate(b,FirmwareUpload.sha256(b));}
        public void close(){direct.close();}
    }
    static void run()throws Exception {
        try(Fixture f=new Fixture(false)){f.applied();try{f.start();throw new AssertionError();}catch(IOException expected){}}
        try(Fixture f=new Fixture(true)){
            try{f.start();throw new AssertionError();}catch(IOException expected){}
            f.applied();f.start();
            try{f.start();throw new AssertionError();}catch(IOException expected){}
            int start=f.panel.sent.size();
            for(int i=0;i<28;i++){
                f.direct.tick("new-turn",1000,PluginTest.m("phase","listening","command","hello"));
                JsonObject sent=JsonParser.parseString(f.panel.sent.get(f.panel.sent.size()-1)).getAsJsonObject();
                String type=sent.get("type").getAsString();check(type.startsWith("update_"));
                int count=f.panel.sent.size();f.direct.tick("new-turn",1000,f.view);check(f.panel.sent.size()==count);
                long bytes=type.equals("update_chunk")?sent.get("offset").getAsLong()+4096:type.equals("update_finish")?102400:0;
                String status=type.equals("update_finish")?"verified":type.equals("update_reboot")?"rebooting":"accepted";
                f.panel.listener.message(SidecarWire.envelope("update_status",f.session,f.replies++)+",\"request_sequence\":"+sent.get("sequence")+",\"status\":\""+status+"\",\"received\":"+bytes+"}");
            }
            check(f.panel.sent.size()-start==28&&f.direct.status().contains("boot verification pending"));
            f.direct.tick("new-turn",1000,f.view);check(f.panel.sent.size()-start==28);
            String bootFields=",\"elf_sha256\":\""+String.join("",Collections.nCopies(64,"0"))+"\",\"boot_state\":\"valid\"}";
            f.panel.listener.message(SidecarWire.envelope("heartbeat",f.session,f.replies++)+bootFields);
            check(f.direct.status().contains("boot verification pending")); // old connection is not boot evidence
            f.panel.close();check(f.direct.status().contains("boot verification pending"));
            f.clock.set(2000);f.direct.tick("",0,f.view);
            f.panel=f.connections.get(1);check(f.panel.connected.await(2,TimeUnit.SECONDS));f.direct.tick("",0,f.view);
            f.session=SidecarWire.reply(f.panel.sent.get(0)).session;
            f.panel.listener.message(SidecarWire.envelope("hello",f.session,0)+",\"protocol\":1,\"width\":480,\"height\":480,\"capabilities\":[\"voice\",\"menus\",\"states\",\"config_ack\",\"signed_ota\"]}");
            f.direct.tick("",0,f.view);
            f.panel.listener.message(SidecarWire.envelope("heartbeat",f.session,1)+bootFields);
            check(f.direct.status().contains("boot verification pending")); // layout must be restored first
            f.panel.listener.message(SidecarWire.envelope("config_ack",f.session,2)+",\"revision\":1}");
            f.panel.listener.message(SidecarWire.envelope("heartbeat",f.session,3)+bootFields);
            check(f.direct.status().contains("passed panel health verification"));
        }
        try(Fixture f=new Fixture(true)){
            f.applied();f.start();f.direct.tick("",0,f.view);f.panel.close();
            check(f.direct.status().contains("Connection lost"));
            f.clock.set(2000);f.direct.tick("",0,f.view);
            check(f.connections.size()==2&&f.direct.status().contains("Connection lost"));
        }
        try(Fixture f=new Fixture(true)){
            f.applied();f.start();f.direct.tick("",0,f.view);
            f.clock.set(11000);f.direct.tick("",0,f.view);
            check(f.panel.closed&&f.direct.status().contains("Acknowledgement timed out"));
        }
    }
}
