// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import java.io.IOException;
import java.util.Collections;
final class FirmwareReleaseTest {
    static void run()throws Exception {
        byte[] image=FirmwareUploadTest.image();String hash=FirmwareUpload.sha256(image);
        String json="{\"schema\":1,\"kind\":\"signed-application-only\",\"board\":\"guition-esp32-s3-4848s040\",\"scheme\":\"espressif-sbv2-rsa3072\",\"sha256\":\""+hash+"\",\"size\":102400,\"source_sha256\":\""+hash+"\",\"public_key_spki_sha256\":\""+hash+"\"}";
        FirmwareRelease release=FirmwareRelease.parse(json);release.validate(image);
        image[500]^=1;try{release.validate(image);throw new AssertionError();}catch(IOException expected){}
        for(String invalid:new String[]{json.replace("102400","102401"),json.replace("102400","7278592"),json.replace("102400","1.0"),
            json.replace("4848s040","other"),json.replace("signed-application-only","factory"),json.replace("rsa3072","ecdsa"),
            json.replace("\"schema\":1","\"schema\":2"),json.replace("\"schema\":1,",""),json.replace("\"schema\":1","\"schema\":1,\"schema\":1"),
            json+"{}",String.join("",Collections.nCopies(4097," "))}){
            try{FirmwareRelease.parse(invalid);throw new AssertionError("Invalid release accepted");}catch(IOException expected){}
        }
    }
}
