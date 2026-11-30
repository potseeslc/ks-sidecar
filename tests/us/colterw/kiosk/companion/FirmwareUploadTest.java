package us.colterw.kiosk.companion;
import java.io.IOException;
final class FirmwareUploadTest {
    static void check(boolean value){if(!value)throw new AssertionError("Upload invariant");}
    static byte[] image(){byte[] b=new byte[102400];b[0]=(byte)0xe9;b[12]=9;b[b.length-4096]=(byte)0xe7;b[32]=0x32;b[33]=0x54;b[34]=(byte)0xcd;b[35]=(byte)0xab;
        byte[] project="espcontrol-4848s040\0".getBytes(java.nio.charset.StandardCharsets.US_ASCII);System.arraycopy(project,0,b,80,project.length);return b;}
    static FirmwareUpload upload()throws IOException{byte[] b=image();return new FirmwareUpload(b,FirmwareUpload.sha256(b));}
    static FirmwareUpload awaiting()throws Exception {
        FirmwareUpload u=upload();long seq=1;
        u.sent(seq,0);u.acknowledged(seq++,"accepted",0,0);
        for(int bytes=4096;bytes<=102400;bytes+=4096){u.sent(seq,0);u.acknowledged(seq++,"accepted",bytes,0);}
        u.sent(seq,0);u.acknowledged(seq++,"verified",102400,0);
        u.sent(seq,0);u.acknowledged(seq,"rebooting",0,0);return u;
    }
    static void run()throws Exception {
        String session="aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        String acknowledgement=SidecarWire.envelope("update_status",session,2)+",\"request_sequence\":1,\"status\":\"accepted\",\"received\":4096}";
        SidecarWire.Reply reply=SidecarWire.reply(acknowledgement);
        check(reply.requestSequence==1&&reply.received==4096&&"accepted".equals(reply.updateStatus));
        for(String invalid:new String[]{
            acknowledgement.replace("update_status","heartbeat"),
            acknowledgement.replace("accepted","success"),
            acknowledgement.replace("4096","7274497"),
            acknowledgement.replace("4096","1.5"),
            acknowledgement.replace(",\"received\":4096", ""),
            acknowledgement.replace("4096}","4096,\"revision\":1}"),
            acknowledgement.replace("4096}","4096,\"received\":4096}")}){
            try{SidecarWire.reply(invalid);throw new AssertionError("Invalid acknowledgement accepted");}catch(IOException expected){}
        }
        String boot=SidecarWire.envelope("heartbeat",session,1)+",\"elf_sha256\":\""+String.join("",java.util.Collections.nCopies(64,"a"))+"\",\"boot_state\":\"valid\"}";
        check("valid".equals(SidecarWire.reply(boot).bootState));
        for(String invalid:new String[]{boot.replace("heartbeat","hello"),boot.replace("valid","success"),boot.replace(",\"boot_state\":\"valid\"", ""),boot.replace("aaaaaaaa", "xxxx")}){
            try{SidecarWire.reply(invalid);throw new AssertionError("Invalid boot report accepted");}catch(IOException expected){}
        }
        FirmwareUpload u=upload();long seq=1,now=1;
        check(u.frame(session,seq,now).contains("update_begin"));u.sent(seq,now);
        check(u.frame(session,seq+1,now)==null);u.acknowledged(seq++,"accepted",0,now);
        for(int offset=0;offset<102400;offset+=4096){
            String frame=u.frame(session,seq,++now);check(frame.contains("\"offset\":"+offset)&&frame.length()<10000);
            u.sent(seq,now);u.acknowledged(seq++,"accepted",offset+4096,now);
        }
        check(u.phase()==FirmwareUpload.Phase.FINISH);
        check(u.frame(session,seq,++now).contains("update_finish"));u.sent(seq,now);u.acknowledged(seq++,"verified",102400,now);
        check(u.frame(session,seq,++now).contains("update_reboot"));u.sent(seq,now);u.acknowledged(seq,"rebooting",0,now);
        check(!u.active()&&u.status().contains("boot verification pending"));u.disconnected();check(u.phase()==FirmwareUpload.Phase.AWAITING_BOOT);
        u.observeBoot(new String(new char[64]).replace('\0','0'),"pending",now);check(u.phase()==FirmwareUpload.Phase.AWAITING_BOOT);
        u.observeBoot(new String(new char[64]).replace('\0','0'),"unknown",now);check(u.phase()==FirmwareUpload.Phase.AWAITING_BOOT);
        u.observeBoot(new String(new char[64]).replace('\0','0'),"valid",now);check(u.phase()==FirmwareUpload.Phase.VERIFIED);
        u.disconnected();check(u.phase()==FirmwareUpload.Phase.VERIFIED);
        u=upload();u.sent(1,0);u.tick(9999);check(u.active());u.tick(10000);check(!u.active());check(u.frame(session,2,10001)==null);
        u=upload();u.sent(1,0);u.disconnected();check(!u.active());
        u=upload();u.sent(1,0);try{u.acknowledged(2,"accepted",0,now);throw new AssertionError();}catch(IOException expected){}check(!u.active());
        u=upload();u.sent(1,0);try{u.acknowledged(1,"accepted",4096,now);throw new AssertionError();}catch(IOException expected){}check(!u.active());
        u=upload();u.sent(1,0);try{u.acknowledged(1,"failed",0,now);throw new AssertionError();}catch(IOException expected){}check(!u.active());
        u=upload();u.sent(1,0);try{u.acknowledged(1,"accepted",0,10000);throw new AssertionError();}catch(IOException expected){}check(!u.active());
        u=awaiting();u.observeBoot(new String(new char[64]).replace('\0','a'),"valid",1);check(u.phase()==FirmwareUpload.Phase.FAILED&&u.status().contains("rolled back"));
        u=awaiting();u.tick(359999);check(u.phase()==FirmwareUpload.Phase.AWAITING_BOOT);u.tick(360000);check(u.phase()==FirmwareUpload.Phase.FAILED);
        u=awaiting();u.tick(-1);check(u.phase()==FirmwareUpload.Phase.FAILED);
        u=awaiting();try{u.observeBoot("bad","valid",1);throw new AssertionError();}catch(IOException expected){}check(u.phase()==FirmwareUpload.Phase.AWAITING_BOOT);
        byte[] b=image();u=new FirmwareUpload(b,FirmwareUpload.sha256(b));b[0]=0;check(u.frame(session,1,0).contains("update_begin"));
        try{new FirmwareUpload(image(),new String(new char[64]).replace('\0','0'));throw new AssertionError();}catch(IOException expected){}
        b=image();b[b.length-4096]=0;try{new FirmwareUpload(b,FirmwareUpload.sha256(b));throw new AssertionError();}catch(IOException expected){}
    }
}
