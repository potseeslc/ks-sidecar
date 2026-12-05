// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import com.google.gson.Strictness;
import com.google.gson.stream.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Strict, bounded protocol fields; never parse or expose arbitrary HA objects. */
final class SidecarWire {
    static final int PROTOCOL_MAJOR=1, PROTOCOL_MINOR=1;
    static final long MAX_SEQUENCE=9007199254740991L;
    static final class Reply {
        String type,session,updateStatus,elfDigest,bootState;long requestSequence=-1,received=-1;long sequence=-1,protocol=-1,width=-1,height=-1,revision=-1,minor=0;
        final Set<String> capabilities=new HashSet<>();
        Map<String,Long> diagnostics=Collections.emptyMap();
    }
    static String string(JsonReader r,int limit)throws IOException {
        if(r.peek()!=JsonToken.STRING)throw new IOException("Expected string");
        String s=r.nextString();
        if(s.length()>limit||s.indexOf('\0')>=0)throw new IOException("String limit");
        return s;
    }
    static long integer(JsonReader r)throws IOException {
        if(r.peek()!=JsonToken.NUMBER)throw new IOException("Expected integer");
        String s=r.nextString();
        if(!s.matches("0|[1-9][0-9]{0,15}"))throw new IOException("Invalid integer");
        long value=Long.parseLong(s);if(value>MAX_SEQUENCE)throw new IOException("Integer limit");return value;
    }
    static Reply reply(String message)throws IOException {
        if(message==null||message.getBytes(StandardCharsets.UTF_8).length>4096)throw new IOException("Reply limit");
        JsonReader r=new JsonReader(new StringReader(message));r.setStrictness(Strictness.STRICT);
        Reply result=new Reply();Set<String> seen=new HashSet<>();r.beginObject();
        while(r.hasNext()){
            String name=r.nextName();if(!seen.add(name)||seen.size()>8)throw new IOException("Duplicate field");
            switch(name){
                case "type":result.type=string(r,16);break;
                case "session":result.session=string(r,32);break;
                case "sequence":result.sequence=integer(r);break;
                case "protocol":result.protocol=integer(r);break;
                case "minor":result.minor=integer(r);break;
                case "width":result.width=integer(r);break;
                case "height":result.height=integer(r);break;
                case "revision":result.revision=integer(r);break;
                case "request_sequence":result.requestSequence=integer(r);break;
                case "received":result.received=integer(r);break;
                case "status":result.updateStatus=string(r,16);break;
                case "elf_sha256":result.elfDigest=string(r,64);break;
                case "boot_state":result.bootState=string(r,16);break;
                case "diagnostics":result.diagnostics=diagnostics(r);break;
                case "capabilities":
                    r.beginArray();
                    while(r.hasNext())if(result.capabilities.size()>=16||!result.capabilities.add(string(r,32)))throw new IOException("Capabilities limit");
                    r.endArray();break;
                default:throw new IOException("Unknown field");
            }
        }
        r.endObject();if(r.peek()!=JsonToken.END_DOCUMENT)throw new IOException("Trailing data");
        if(result.type==null||result.session==null||!result.session.matches("[a-f0-9]{32}")||result.sequence<0)throw new IOException("Missing envelope");
        if(seen.contains("minor")&&(!"hello".equals(result.type)||result.minor>255))throw new IOException("Invalid minor version");
        if(!result.diagnostics.isEmpty()&&!"heartbeat".equals(result.type))throw new IOException("Diagnostics outside heartbeat");
        if(result.elfDigest!=null||result.bootState!=null){
            if(!"heartbeat".equals(result.type)||result.elfDigest==null||!result.elfDigest.matches("[a-f0-9]{64}")||
               !Arrays.asList("pending","valid","unknown").contains(result.bootState))throw new IOException("Invalid boot identity");
        }
        if("update_status".equals(result.type)){
            Set<String> fields=new HashSet<>(Arrays.asList("type","session","sequence","request_sequence","status","received"));
            if(!seen.equals(fields)||result.requestSequence<0||result.received>0x6f0000L||
               !Arrays.asList("accepted","failed","verified","rebooting").contains(result.updateStatus))
                throw new IOException("Invalid update acknowledgement");
        }else if(seen.contains("request_sequence")||seen.contains("received")||seen.contains("status")){
            throw new IOException("Update fields outside acknowledgement");
        }
        return result;
    }
    static Map<String,Long> diagnostics(JsonReader r)throws IOException {
        Set<String> expected=new HashSet<>(Arrays.asList("uptime_ms","internal_free","internal_min","internal_largest","psram_free","psram_largest","max_loop_gap_ms","connections","rejected_frames"));
        Map<String,Long> values=new LinkedHashMap<>();r.beginObject();
        while(r.hasNext()){
            String name=r.nextName();
            if(!expected.remove(name))throw new IOException("Unknown or repeated diagnostic");
            values.put(name,integer(r));
        }
        r.endObject();if(!expected.isEmpty())throw new IOException("Incomplete diagnostics");
        return Collections.unmodifiableMap(values);
    }
    static String envelope(String type,String session,long sequence)throws IOException {
        if(!session.matches("[a-f0-9]{32}")||sequence<0||sequence>MAX_SEQUENCE)throw new IOException("Invalid envelope");
        return "{\"type\":\""+type+"\",\"session\":\""+session+"\",\"sequence\":"+sequence;
    }
    static String hello(String session)throws IOException{return envelope("hello",session,0)+",\"protocol\":"+PROTOCOL_MAJOR+",\"minor\":"+PROTOCOL_MINOR+",\"capabilities\":[\"config_ack\",\"diagnostics\",\"boot_identity\"]}";}
    static String heartbeat(String session,long sequence)throws IOException{return envelope("heartbeat",session,sequence)+"}";}
    static String result(String session,long sequence,long intentSequence,String status)throws IOException {
        if(intentSequence<0||intentSequence>MAX_SEQUENCE||!Arrays.asList("accepted","failed","unavailable").contains(status))throw new IOException("Invalid result");
        return envelope("result",session,sequence)+",\"intent_sequence\":"+intentSequence+",\"status\":\""+status+"\"}";
    }
    static String clean(Object value,int limit){
        String s=Conversation.text(value,limit);StringBuilder out=new StringBuilder();
        for(int offset=0;offset<s.length();){int cp=s.codePointAt(offset);offset+=Character.charCount(cp);
            if(cp>=0xD800&&cp<=0xDFFF)cp=0xFFFD;
            if(cp<32&&cp!='\n'&&cp!='\r'&&cp!='\t')continue;
            out.appendCodePoint(cp);
        }return out.toString();
    }
    static String config(String session,long sequence,SidecarMenu menu)throws IOException {
        StringWriter out=new StringWriter();JsonWriter w=new JsonWriter(out);
        w.beginObject().name("type").value("config").name("session").value(session).name("sequence").value(sequence)
          .name("revision").value(1).name("pages").beginArray();
        for(Map<String,Object> page:menu.pages()){
            w.beginObject().name("id").value((String)page.get("id")).name("title").value(clean(page.get("title"),32));
            if(menu.custom())for(String key:Arrays.asList("grid","saver","timeout"))w.name(key).value((Number)page.get(key));
            w.name("tiles").beginArray();
            for(Object raw:(List<?>)page.get("tiles")){
                Map<?,?> tile=(Map<?,?>)raw;
                w.beginObject().name("id").value((String)tile.get("id")).name("label").value(clean(tile.get("label"),32))
                  .name("kind").value((String)tile.get("kind"));
                if(menu.custom()){w.name("target").value((String)tile.get("target")).name("icon").value((String)tile.get("icon"));for(String key:Arrays.asList("color","active_color"))w.name(key).value((Number)tile.get(key));}
                if(tile.containsKey("confirm")){w.name("confirm").value((Number)tile.get("confirm"));for(String key:Arrays.asList("confirm_message","confirm_yes","confirm_no"))w.name(key).value((String)tile.get(key));}
                w.endObject();
            }
            w.endArray().endObject();
        }
        w.endArray().endObject();w.close();String encoded=out.toString();
        if(encoded.getBytes(StandardCharsets.UTF_8).length>16384)throw new IOException("Config limit");return encoded;
    }
    static String states(String session,long sequence,List<Map<String,Object>> states)throws IOException {
        if(states.size()>27)throw new IOException("State limit");
        StringWriter out=new StringWriter();JsonWriter w=new JsonWriter(out);
        w.beginObject().name("type").value("state").name("session").value(session).name("sequence").value(sequence)
          .name("revision").value(1).name("tiles").beginArray();
        for(Map<String,Object> state:states){
            w.beginObject().name("id").value((String)state.get("id")).name("value").value(clean(state.get("value"),32))
              .name("available").value(Boolean.TRUE.equals(state.get("available"))).name("active").value(Boolean.TRUE.equals(state.get("active")))
              .name("can_brightness").value(Boolean.TRUE.equals(state.get("can_brightness")))
              .name("brightness").value(state.get("brightness") instanceof Number?((Number)state.get("brightness")).intValue():0).endObject();
        }
        w.endArray().endObject();w.close();return out.toString();
    }
    static String music(String session,long sequence,Map<String,Object> music)throws IOException {
        envelope("music",session,sequence);
        StringWriter out=new StringWriter();JsonWriter w=new JsonWriter(out);
        w.beginObject().name("type").value("music").name("session").value(session).name("sequence").value(sequence)
          .name("title").value(clean(music.get("title"),128)).name("artist").value(clean(music.get("artist"),128))
          .name("playing").value(Boolean.TRUE.equals(music.get("playing")))
          .name("art_id").value(clean(music.get("art_id"),64));
        for(String key:Arrays.asList("active","available","can_play","can_pause","can_previous","can_next","can_volume"))
            w.name(key).value(Boolean.TRUE.equals(music.get(key)));
        Object raw=music.get("volume");double volume=raw instanceof Number?((Number)raw).doubleValue():0;
        if(!Double.isFinite(volume)||volume<0||volume>1)volume=0;
        w.name("volume").value(volume).endObject();w.close();return out.toString();
    }
    static String clock(String session,long sequence,Map<String,Object> clock)throws IOException {
        envelope("clock",session,sequence);
        StringWriter out=new StringWriter();JsonWriter w=new JsonWriter(out);
        w.beginObject().name("type").value("clock").name("session").value(session).name("sequence").value(sequence);
        for(String key:Arrays.asList("epoch","utc_offset","brightness","night_brightness","night_start","night_end"))
            w.name(key).value((Number)clock.get(key));
        w.name("format_24h").value(Boolean.TRUE.equals(clock.get("format_24h")));
        w.name("night_enabled").value(Boolean.TRUE.equals(clock.get("night_enabled")));
        w.endObject();w.close();return out.toString();
    }
    static String level(String session,long sequence,String turn,double level)throws IOException {
        if(!Double.isFinite(level)||level<0||level>1||turn==null||turn.isEmpty()||turn.getBytes(StandardCharsets.UTF_8).length>128)throw new IOException("Invalid level");
        envelope("level",session,sequence);
        StringWriter out=new StringWriter();JsonWriter w=new JsonWriter(out);
        w.beginObject().name("type").value("level").name("session").value(session).name("sequence").value(sequence)
          .name("turn").value(turn).name("value").value(level).endObject();w.close();return out.toString();
    }
    static String voice(String session,long sequence,String turn,Map<String,Object> view)throws IOException {
        if(turn==null||turn.isEmpty()||turn.getBytes(StandardCharsets.UTF_8).length>128)throw new IOException("Invalid turn");
        envelope("voice",session,sequence); // Validate locally constructed envelope too.
        String speaker=clean(view.get("speaker"),32),command=clean(view.get("command"),512),answer=clean(view.get("answer"),4000);
        while(true){
            StringWriter out=new StringWriter();JsonWriter w=new JsonWriter(out);
            w.beginObject().name("type").value("voice").name("session").value(session).name("sequence").value(sequence)
              .name("turn").value(turn).name("speaker").value(speaker)
              .name("command").value(command).name("answer").value(answer)
              .name("active").value(!"hidden".equals(view.get("phase"))).endObject();w.close();
            String encoded=out.toString();
            if(encoded.getBytes(StandardCharsets.UTF_8).length<=20480)return encoded;
            // Escaped separators may consume six bytes per codepoint. Shorten only
            // the answer, at a codepoint boundary, instead of retrying an unsendable frame.
            int count=answer.codePointCount(0,answer.length());
            if(count==0)throw new IOException("Voice frame limit");
            answer=answer.substring(0,answer.offsetByCodePoints(0,count/2));
        }
    }
}
