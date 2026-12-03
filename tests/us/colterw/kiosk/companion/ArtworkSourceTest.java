package us.colterw.kiosk.companion;
import java.io.*;
import java.util.*;
final class ArtworkSourceTest {
    static void run()throws Exception {
        String path="/api/media_player_proxy/media_player.room?token=abcdefgh12345678&cache=aa99";
        PluginTest.check(ArtworkSource.resolve("http://ha.local:8123",path,"media_player.room").getHost().equals("ha.local"),"selected proxy resolved");
        for(String bad:Arrays.asList("https://evil.invalid"+path,"//evil.invalid"+path,path.replace("room","other"),path.replace("/api/","/api/../api/"),path+"&token=abcdefgh",path.replace("token=","password="),path+"#fragment","http://user:password@ha.local:8123"+path,path.replace("token=abcdefgh12345678","token=%61bcdefgh"))){
            try{ArtworkSource.resolve("http://ha.local:8123",bad,"media_player.room");throw new AssertionError("Unsafe image source accepted");}catch(IOException expected){}
        }
        String ma="http://192.168.1.2:8095/imageproxy/"+String.join("",Collections.nCopies(64,"a"))+"?size=512&fmt=jpg";
        PluginTest.check(ArtworkSource.resolve("http://ha.local:8123",ma,"media_player.room").toString().equals(ma),"selected MA artwork accepted");
        for(String bad:Arrays.asList(ma.replace("192.168.1.2","010.0.0.2"),ma.replace("192.168.1.2","8.8.8.8"),ma.replace("192.168.1.2","localhost"),ma.replace("192.168.1.2","127.0.0.1"),ma.replace("192.168.1.2","user:pass@192.168.1.2"),ma+"&token=abcdefgh",ma+"&size=240",ma.replace("512","2048"),ma.replace("jpg","svg"),ma+"#fragment",ma.replace("/imageproxy/","/api/"),ma.replace(":8095",":0"))){
            try{ArtworkSource.resolve("http://ha.local:8123",bad,"media_player.room");throw new AssertionError("Unsafe MA artwork accepted");}catch(IOException expected){}
        }
        PluginTest.check(ArtworkSource.readBounded(new ByteArrayInputStream(new byte[]{1,2})).length==2,"small image accepted");
        for(byte[] data:Arrays.asList(new byte[0],new byte[ArtworkSource.MAX_BYTES+1])){
            try{ArtworkSource.readBounded(new ByteArrayInputStream(data));throw new AssertionError("Image bounds ignored");}catch(IOException expected){}
        }
    }
}
