// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Bounded stop-and-wait upload. Reboot acknowledgement is NOT boot acceptance. */
final class FirmwareUpload {
    static final int MAX_IMAGE=0x6f0000,CHUNK=4096;
    enum Phase {BEGIN,CHUNKS,FINISH,REBOOT,AWAITING_BOOT,VERIFIED,FAILED}
    private byte[] image;
    private final String digest,elfDigest;
    private long rebootAt;
    private Phase phase=Phase.BEGIN;
    private int received;
    private long pending=-1,sentAt,started=-1;
    private String error="";
    FirmwareUpload(byte[] source,String expectedSha256)throws IOException {
        if(source==null||source.length<100000||source.length>MAX_IMAGE||source.length%4096!=0)
            throw new IOException("Invalid signed application size");
        image=source.clone();digest=sha256(image);
        if(expectedSha256==null||!expectedSha256.matches("[a-f0-9]{64}")||!digest.equals(expectedSha256))
            throw new IOException("Firmware checksum mismatch");
        // Shape check only. The panel's native trusted signature verification is authoritative.
        if((image[0]&255)!=0xe9||image[12]!=9||image[13]!=0||(image[image.length-4096]&255)!=0xe7)
            throw new IOException("Expected ESP32-S3 signed application, not factory bundle");
        // ESP-IDF esp_app_desc_t starts at image offset 32; ELF digest is at descriptor offset 144.
        elfDigest=hex(image,176,32);
        byte[] project="espcontrol-4848s040\0".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        if(image[32]!=0x32||image[33]!=0x54||(image[34]&255)!=0xcd||(image[35]&255)!=0xab)
            throw new IOException("Application descriptor missing");
        for(int i=0;i<project.length;i++)if(image[80+i]!=project[i])throw new IOException("Wrong application project");
    }
    static String sha256(byte[] bytes)throws IOException {
        try{return hex(MessageDigest.getInstance("SHA-256").digest(bytes),0,32);}
        catch(NoSuchAlgorithmException error){throw new IOException("SHA256 unavailable",error);}
    }
    private static String hex(byte[] bytes,int offset,int count){
        final char[] digits="0123456789abcdef".toCharArray();char[] out=new char[count*2];
        for(int i=0;i<count;i++){int b=bytes[offset+i]&255;out[i*2]=digits[b>>>4];out[i*2+1]=digits[b&15];}
        return new String(out);
    }
    boolean active(){return phase!=Phase.FAILED&&phase!=Phase.AWAITING_BOOT&&phase!=Phase.VERIFIED;}
    Phase phase(){return phase;}
    int received(){return received;}
    String status(){
        if(phase==Phase.VERIFIED)return "Firmware booted and passed panel health verification";
        if(phase==Phase.FAILED)return "Firmware update stopped: "+error;
        if(phase==Phase.AWAITING_BOOT)return "Reboot requested; boot verification pending";
        return "Firmware update "+(image==null?0:received*100/image.length)+"% ("+phase.name().toLowerCase(java.util.Locale.ROOT)+")";
    }
    void tick(long now){
        if(phase==Phase.AWAITING_BOOT){
            if(now<rebootAt||now-rebootAt>=360000)fail("Boot verification timed out; inspect panel before retrying");
            return;
        }
        if(!active())return;
        if(started>=0&&(now<started||now-started>=600000))fail("Transfer deadline exceeded");
        else if(pending>=0&&(now<sentAt||now-sentAt>=10000))fail("Acknowledgement timed out");
    }
    String frame(String session,long sequence,long now)throws IOException {
        tick(now);if(!active()||pending>=0)return null;
        switch(phase){
            case BEGIN:return SidecarWire.envelope("update_begin",session,sequence)+",\"board\":\"guition-esp32-s3-4848s040\",\"protocol\":1,\"size\":"+image.length+",\"sha256\":\""+digest+"\"}";
            case CHUNKS:return SidecarWire.envelope("update_chunk",session,sequence)+",\"offset\":"+received+",\"data\":\""+hex(image,received,Math.min(CHUNK,image.length-received))+"\"}";
            case FINISH:return SidecarWire.envelope("update_finish",session,sequence)+"}";
            case REBOOT:return SidecarWire.envelope("update_reboot",session,sequence)+"}";
            default:return null;
        }
    }
    void sent(long sequence,long now)throws IOException {
        if(!active()||pending>=0||sequence<0||sequence>SidecarWire.MAX_SEQUENCE)throw new IOException("Invalid upload send state");
        pending=sequence;sentAt=now;if(started<0)started=now;
    }
    void acknowledged(long request,String status,long bytes,long now)throws IOException {
        tick(now);
        if(!active()||pending<0||request!=pending){fail("Unexpected acknowledgement");throw new IOException("Unexpected update acknowledgement");}
        String expected=phase==Phase.FINISH?"verified":phase==Phase.REBOOT?"rebooting":"accepted";
        long expectedBytes=phase==Phase.BEGIN||phase==Phase.REBOOT?0:phase==Phase.CHUNKS?Math.min(received+CHUNK,image.length):image.length;
        if(!expected.equals(status)||bytes!=expectedBytes){fail("Panel rejected update or progress mismatch");throw new IOException("Update failed");}
        pending=-1;
        switch(phase){
            case BEGIN:phase=Phase.CHUNKS;break;
            case CHUNKS:received=(int)bytes;if(received==image.length)phase=Phase.FINISH;break;
            case FINISH:phase=Phase.REBOOT;break;
            case REBOOT:phase=Phase.AWAITING_BOOT;rebootAt=now;image=null;break;
            default:throw new IOException("Invalid update phase");
        }
    }
    void observeBoot(String runningElf,String bootState,long now)throws IOException {
        tick(now);
        if(phase!=Phase.AWAITING_BOOT)return;
        if(runningElf==null||!runningElf.matches("[a-f0-9]{64}")||
           !java.util.Arrays.asList("pending","valid","unknown").contains(bootState))
            throw new IOException("Invalid boot identity");
        if(!elfDigest.equals(runningElf)){fail("Different application booted; update may have rolled back");return;}
        if("valid".equals(bootState))phase=Phase.VERIFIED;
    }
    void disconnected(){if(phase!=Phase.AWAITING_BOOT&&phase!=Phase.VERIFIED&&phase!=Phase.FAILED)fail("Connection lost; inspect panel before retrying");}
    private void fail(String reason){phase=Phase.FAILED;error=reason;image=null;pending=-1;}
}
