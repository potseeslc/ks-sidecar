// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

import com.google.gson.Strictness;
import com.google.gson.stream.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Untrusted panel input. This parser grants no authority: the connection must
 * check session/sequence/revision and resolve the tile against its own menu. */
final class SidecarIntent {
    String session,tile,action;
    long sequence=-1,revision=-1;
    Double value;
    static SidecarIntent parse(String text)throws IOException {
        if(text==null||text.getBytes(StandardCharsets.UTF_8).length>1024)
            throw new IOException("Intent limit");
        JsonReader r=new JsonReader(new StringReader(text));r.setStrictness(Strictness.STRICT);
        SidecarIntent out=new SidecarIntent();Set<String> seen=new HashSet<>();String type=null;
        r.beginObject();
        while(r.hasNext()) {
            String key=r.nextName();if(!seen.add(key))throw new IOException("Duplicate field");
            switch(key) {
                case "type":type=SidecarWire.string(r,16);break;
                case "session":out.session=SidecarWire.string(r,32);break;
                case "sequence":out.sequence=SidecarWire.integer(r);break;
                case "revision":out.revision=SidecarWire.integer(r);break;
                case "tile":out.tile=SidecarWire.string(r,5);break;
                case "action":out.action=SidecarWire.string(r,16);break;
                case "value":
                    if(r.peek()!=JsonToken.NUMBER)throw new IOException("Expected number");
                    out.value=r.nextDouble();
                    if(!Double.isFinite(out.value))throw new IOException("Invalid value");
                    break;
                default:throw new IOException("Unknown field");
            }
        }
        r.endObject();if(r.peek()!=JsonToken.END_DOCUMENT)throw new IOException("Trailing data");
        if(!"intent".equals(type)||out.session==null||!out.session.matches("[a-f0-9]{32}")||
           out.sequence<0||out.revision<1||out.tile==null||!out.tile.matches("p[0-2]t[0-5]|music")||out.action==null)
            throw new IOException("Invalid intent envelope");
        switch(out.action) {
            case "brightness":range(out.value,100);break;
            case "volume":range(out.value,1);break;
            case "on":case "off":case "activate":case "play":case "pause":case "previous":case "next":
                if(out.value!=null)throw new IOException("Unexpected value");break;
            default:throw new IOException("Unsupported action");
        }
        return out;
    }
    private static void range(Double value,double maximum)throws IOException {
        if(value==null||value<0||value>maximum)throw new IOException("Value outside range");
    }
}
