// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import com.google.gson.Strictness;
import com.google.gson.stream.*;

/** Metadata emitted by sign_firmware.py. Checksums are not signature authority. */
final class FirmwareRelease {
    final String sha256,keyFingerprint;
    final int size;
    private FirmwareRelease(String sha,String key,int bytes){sha256=sha;keyFingerprint=key;size=bytes;}
    static FirmwareRelease parse(String json)throws IOException {
        if(json==null||json.getBytes(StandardCharsets.UTF_8).length>4096)throw new IOException("Release metadata limit");
        JsonReader r=new JsonReader(new StringReader(json));r.setStrictness(Strictness.STRICT);
        Map<String,String> fields=new HashMap<>();Set<String> expected=new HashSet<>(Arrays.asList(
            "schema","kind","board","scheme","sha256","size","source_sha256","public_key_spki_sha256"));
        r.beginObject();
        while(r.hasNext()){
            String name=r.nextName();if(!expected.remove(name))throw new IOException("Unexpected release field");
            fields.put(name,name.equals("schema")||name.equals("size")?Long.toString(SidecarWire.integer(r)):SidecarWire.string(r,128));
        }
        r.endObject();if(r.peek()!=JsonToken.END_DOCUMENT||!expected.isEmpty())throw new IOException("Incomplete release metadata");
        if(!"1".equals(fields.get("schema"))||!"signed-application-only".equals(fields.get("kind"))||
           !"guition-esp32-s3-4848s040".equals(fields.get("board"))||!"espressif-sbv2-rsa3072".equals(fields.get("scheme")))
            throw new IOException("Incompatible firmware release");
        for(String name:Arrays.asList("sha256","source_sha256","public_key_spki_sha256"))
            if(!fields.get(name).matches("[a-f0-9]{64}"))throw new IOException("Invalid release digest");
        long bytes=Long.parseLong(fields.get("size"));
        if(bytes<100000||bytes>FirmwareUpload.MAX_IMAGE||bytes%4096!=0)throw new IOException("Invalid release size");
        return new FirmwareRelease(fields.get("sha256"),fields.get("public_key_spki_sha256"),(int)bytes);
    }
    void validate(byte[] image)throws IOException {
        if(image==null||image.length!=size||!sha256.equals(FirmwareUpload.sha256(image)))throw new IOException("Downloaded firmware does not match release");
    }
}
