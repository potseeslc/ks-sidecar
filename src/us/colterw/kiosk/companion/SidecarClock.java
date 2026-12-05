// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import java.util.*;
/** Local host time; no household queries or network calls. */
final class SidecarClock {
    private final TimeZone zone;private final boolean format24,night;
    private final int dayBrightness,nightBrightness,start,end;
    SidecarClock(Map<String,Object> settings){
        Object raw=settings.get("timeZone");
        String name=raw==null?"":raw instanceof String?(String)raw:null;
        if(name==null||name.length()>128)throw new IllegalArgumentException("Choose an IANA time zone");
        if(name.isEmpty())zone=TimeZone.getDefault();
        else{
            if(!Arrays.asList(TimeZone.getAvailableIDs()).contains(name))throw new IllegalArgumentException("Choose an IANA time zone");
            zone=TimeZone.getTimeZone(name);
        }
        format24=Boolean.TRUE.equals(settings.get("clock24h"));night=Boolean.TRUE.equals(settings.get("nightEnabled"));
        dayBrightness=percent(settings.get("screenBrightness"),100);nightBrightness=percent(settings.get("nightBrightness"),10);
        start=minute(settings.get("nightStart"),"22:00");end=minute(settings.get("nightEnd"),"06:00");
    }
    private static int percent(Object value,int fallback){
        if(value==null)return fallback;
        double n=value instanceof Number?((Number)value).doubleValue():Double.NaN;
        if(!Double.isFinite(n)||n<1||n>100||n!=Math.rint(n))throw new IllegalArgumentException("Brightness must be 1–100");
        return (int)n;
    }
    private static int minute(Object value,String fallback){
        String s=value==null?fallback:value instanceof String?(String)value:"";
        if(!s.matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]"))throw new IllegalArgumentException("Use HH:mm for night times");
        return Integer.parseInt(s.substring(0,2))*60+Integer.parseInt(s.substring(3));
    }
    Map<String,Object> snapshot(long millis){
        Map<String,Object> m=new LinkedHashMap<>();m.put("epoch",millis/1000);
        m.put("utc_offset",zone.getOffset(millis)/1000);m.put("format_24h",format24);
        m.put("brightness",dayBrightness);m.put("night_brightness",nightBrightness);
        m.put("night_enabled",night);m.put("night_start",start);m.put("night_end",end);return m;
    }
}
