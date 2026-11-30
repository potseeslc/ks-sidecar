// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
final class FirmwareSetupTest {
    static class Host extends PluginTest.Host {
        String result="";boolean confirmation,alive=true;
        public boolean setupResult(String run,String state,String message){result=state;return alive;}
        public boolean confirmSetup(String run,String title,String message,String label){confirmation=true;return alive;}
    }
    static class Target implements FirmwareSetup.Target {
        boolean ready=true;int starts,cancels;FirmwareUpload.Phase phase;
        public boolean canUpdate(){return ready;}
        public void startUpdate(byte[] image,String digest){starts++;phase=FirmwareUpload.Phase.BEGIN;}
        public FirmwareUpload.Phase updatePhase(){return phase;}
        public String updateStatus(){return String.valueOf(phase);}
        public boolean cancelUpdate(){cancels++;return true;}
    }
    static FirmwareSource.Download candidate()throws Exception {
        byte[] bytes=FirmwareUploadTest.image();String hash=FirmwareUpload.sha256(bytes);
        String json="{\"schema\":1,\"kind\":\"signed-application-only\",\"board\":\"guition-esp32-s3-4848s040\",\"scheme\":\"espressif-sbv2-rsa3072\",\"sha256\":\""+hash+"\",\"size\":102400,\"source_sha256\":\""+hash+"\",\"public_key_spki_sha256\":\""+hash+"\"}";
        return new FirmwareSource.Download(FirmwareRelease.parse(json),bytes);
    }
    static void awaitConfirmation(FirmwareSetup setup,Host host)throws Exception {
        long deadline=System.nanoTime()+2000000000L;
        while(!host.confirmation&&System.nanoTime()<deadline){setup.tick();Thread.sleep(5);}
        PluginTest.check(host.confirmation,"download reaches confirmation");
    }
    static void run()throws Exception {
        FirmwareSource.Download data=candidate();AtomicLong now=new AtomicLong(1000);
        FirmwareSetup.Factory factory=()->new FirmwareSetup.DownloadSource(){public FirmwareSource.Download fetch(String tag){return data;}public void close(){}};
        Host h=new Host();Target t=new Target();
        try(FirmwareSetup setup=new FirmwareSetup(h,t,"v0.2.0-beta.1",factory,now::get)){
            setup.event("settings.button",PluginTest.m("id","updatePanel","run","one"));awaitConfirmation(setup,h);
            PluginTest.check(t.starts==0,"download does not install");
            setup.event("settings.confirm",PluginTest.m("run","stale","accepted",true));PluginTest.check(t.starts==0,"stale confirmation ignored");
            setup.event("settings.confirm",PluginTest.m("run","one","accepted",true));PluginTest.check(t.starts==1,"confirmed install starts once");
            setup.event("settings.confirm",PluginTest.m("run","one","accepted",true));PluginTest.check(t.starts==1,"duplicate confirmation ignored");
            t.phase=FirmwareUpload.Phase.AWAITING_BOOT;now.set(5000);setup.tick();PluginTest.check(!h.result.equals("success"),"reboot is not success");
            t.phase=FirmwareUpload.Phase.VERIFIED;setup.tick();PluginTest.check(h.result.equals("success"),"health verified success");
        }
        h=new Host();t=new Target();
        try(FirmwareSetup setup=new FirmwareSetup(h,t,"v0.2.0-beta.1",factory,now::get)){
            setup.event("settings.button",PluginTest.m("id","updatePanel","run","two"));awaitConfirmation(setup,h);
            setup.event("settings.cancel",PluginTest.m("run","two"));setup.tick();PluginTest.check(t.starts==0,"canceled confirmation never installs");
        }
        h=new Host();t=new Target();
        try(FirmwareSetup setup=new FirmwareSetup(h,t,"v0.2.0-beta.1",factory,now::get)){
            setup.event("settings.button",PluginTest.m("id","updatePanel","run","three"));awaitConfirmation(setup,h);
            now.addAndGet(120000);setup.tick();PluginTest.check(h.result.equals("error")&&t.starts==0,"expired candidate discarded");
        }
        h=new Host();t=new Target();t.ready=false;
        try(FirmwareSetup setup=new FirmwareSetup(h,t,"v0.2.0-beta.1",factory,now::get)){
            setup.event("settings.button",PluginTest.m("id","updatePanel","run","four"));PluginTest.check(h.result.equals("error")&&!h.confirmation,"unsupported target rejected before download");
        }
    }
}
