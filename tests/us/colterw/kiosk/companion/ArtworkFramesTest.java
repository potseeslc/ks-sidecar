package us.colterw.kiosk.companion;
import java.util.*;
final class ArtworkFramesTest {
    static void run()throws Exception {
        byte[] pixels=new byte[ArtworkRaster.BYTES];ArtworkFrames frames=new ArtworkFrames(pixels);
        String session="aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        PluginTest.check(frames.id().matches("[a-f0-9]{64}"),"content identity");
        String first=frames.frame(session,1);pixels[0]=42;
        PluginTest.check(first.equals(frames.frame(session,1)),"waiting frame remains stable");
        int count=0,offset=0;
        while(!frames.done()){
            String frame=frames.frame(session,count+1);
            PluginTest.check(frame.getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=20480,"frame fits network budget");
            if(count==0)PluginTest.check(frame.contains("art_begin"),"begin first");
            else if(count<=15){PluginTest.check(frame.contains("art_chunk")&&frame.contains("\"offset\":"+offset+","),"ordered chunks");offset+=Math.min(8192,ArtworkRaster.BYTES-offset);}
            else PluginTest.check(frame.contains("art_end"),"end last");
            count++;frames.advance();
        }
        PluginTest.check(count==17&&offset==ArtworkRaster.BYTES,"exact bounded transfer");
        try{frames.frame(session,20);throw new AssertionError("completed transfer emitted frame");}catch(java.io.IOException expected){}
    }
}
