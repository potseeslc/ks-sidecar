// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicLong;
final class FirmwareSourceTest {
    static final class Reply extends HttpURLConnection {
        final byte[] body;boolean disconnected;
        Reply(URI uri,byte[] body)throws Exception{super(uri.toURL());this.body=body;}
        public void disconnect(){disconnected=true;}
        public boolean usingProxy(){return false;}
        public void connect(){}
        public int getResponseCode(){return 200;}
        public long getContentLengthLong(){return body.length;}
        public InputStream getInputStream(){return new ByteArrayInputStream(body);}
    }
    static void run()throws Exception {
        byte[] image=FirmwareUploadTest.image();String hash=FirmwareUpload.sha256(image);
        String metadata="{\"schema\":1,\"kind\":\"signed-application-only\",\"board\":\"guition-esp32-s3-4848s040\",\"scheme\":\"espressif-sbv2-rsa3072\",\"sha256\":\""+hash+"\",\"size\":102400,\"source_sha256\":\""+hash+"\",\"public_key_spki_sha256\":\""+hash+"\"}";
        AtomicLong clock=new AtomicLong();java.util.List<Reply> calls=new java.util.ArrayList<>();
        FirmwareSource.Connections transport=uri->{try{Reply reply=new Reply(uri,uri.getPath().endsWith(".json")?metadata.getBytes(StandardCharsets.UTF_8):image);calls.add(reply);return reply;}catch(Exception e){throw new IOException(e);}};
        try(FirmwareSource source=new FirmwareSource(transport,clock::get)){
            FirmwareSource.Download download=source.fetch("v0.2.0-beta.1");FirmwareUploadTest.check(download.image.length==102400&&calls.size()==2);
            for(Reply reply:calls)FirmwareUploadTest.check(reply.disconnected&&!reply.getInstanceFollowRedirects());
        }
        for(String tag:new String[]{"../main","latest","v1.0.0/other","https://evil","v1.0.0?x"}){
            try{FirmwareSource.asset(tag,false);throw new AssertionError();}catch(IOException expected){}
        }
        URI original=FirmwareSource.asset("v1.0.0",false);
        FirmwareUploadTest.check(FirmwareSource.redirect(original,"https://release-assets.githubusercontent.com/abc?sig=123").getHost().equals("release-assets.githubusercontent.com"));
        for(String uri:new String[]{"http://release-assets.githubusercontent.com/x","https://evil/x","https://release-assets.githubusercontent.com.evil/x","https://user@release-assets.githubusercontent.com/x","https://release-assets.githubusercontent.com:444/x","/login"}){
            try{FirmwareSource.redirect(original,uri);throw new AssertionError();}catch(IOException expected){}
        }
        FirmwareSource canceled=new FirmwareSource(transport,clock::get);canceled.close();
        try{canceled.fetch("v1.0.0");throw new AssertionError();}catch(IOException expected){}
        try(FirmwareSource late=new FirmwareSource(transport,()->clock.getAndAdd(30000))){
            try{late.fetch("v1.0.0");throw new AssertionError();}catch(IOException expected){}
        }
        for(int mode=0;mode<3;mode++){
            final int failure=mode;
            FirmwareSource.Connections bad=uri->{try{
                return new Reply(uri,new byte[failure==0?4097:1]){
                    public long getContentLengthLong(){return failure==0?-1:2;}
                    public int getResponseCode(){return failure==2?302:200;}
                    public String getHeaderField(String key){return "Location".equals(key)?"https://release-assets.githubusercontent.com/loop":null;}
                };
            }catch(Exception e){throw new IOException(e);}};
            try(FirmwareSource source=new FirmwareSource(bad,clock::get)){
                try{source.fetch("v1.0.0");throw new AssertionError("Bad download accepted");}catch(IOException expected){}
            }
        }
        image[500]^=1;
        try(FirmwareSource corrupt=new FirmwareSource(transport,clock::get)){
            try{corrupt.fetch("v1.0.0");throw new AssertionError();}catch(IOException expected){}
        }
    }
}
