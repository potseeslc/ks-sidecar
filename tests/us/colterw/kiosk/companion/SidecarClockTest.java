package us.colterw.kiosk.companion;
import java.time.Instant;
import java.util.*;
final class SidecarClockTest {
    static void run() throws Exception{
        Map<String,Object> settings=PluginTest.m("timeZone","America/Denver","nightEnabled",true,"screenBrightness",70,"nightBrightness",8);
        SidecarClock clock=new SidecarClock(settings);
        Map<String,Object> winter=clock.snapshot(Instant.parse("2026-11-29T07:00:00Z").toEpochMilli());
        Map<String,Object> summer=clock.snapshot(Instant.parse("2026-07-29T07:00:00Z").toEpochMilli());
        PluginTest.check(winter.get("utc_offset").equals(-25200),"winter offset");
        PluginTest.check(summer.get("utc_offset").equals(-21600),"DST offset");
        PluginTest.check(winter.get("brightness").equals(70)&&winter.get("night_start").equals(1320)&&winter.get("night_end").equals(360),"brightness and schedule");
        for(Map<String,Object> invalid:Arrays.asList(PluginTest.m("timeZone","Not/AZone"),PluginTest.m("screenBrightness",0),PluginTest.m("screenBrightness",Double.NaN),PluginTest.m("screenBrightness",2.5),PluginTest.m("nightStart","24:00"),PluginTest.m("nightEnd","06:00junk"))){
            try{new SidecarClock(invalid);throw new AssertionError("invalid clock accepted");}catch(IllegalArgumentException expected){}
        }
        PluginTest.check(SidecarWire.clock("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",1,winter).contains("\"utc_offset\":-25200"),"signed offset wire encoding");
    }
}
