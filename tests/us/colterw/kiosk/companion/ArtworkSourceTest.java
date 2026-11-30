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
        PluginTest.check(ArtworkSource.readBounded(new ByteArrayInputStream(new byte[]{1,2})).length==2,"small image accepted");
        for(byte[] data:Arrays.asList(new byte[0],new byte[ArtworkSource.MAX_BYTES+1])){
            try{ArtworkSource.readBounded(new ByteArrayInputStream(data));throw new AssertionError("Image bounds ignored");}catch(IOException expected){}
        }
    }
}
