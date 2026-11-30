// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import java.io.IOException;
import java.security.*;

/** One immutable image, bounded frames. Advance only after the socket accepts a
 * frame. Recreate on reconnect; never mix image chunks across sessions. */
final class ArtworkFrames {
    static final int CHUNK=8192;
    private static final char[] HEX="0123456789abcdef".toCharArray();
    private final byte[] pixels;
    private final String id;
    private int index;
    ArtworkFrames(byte[] pixels){
        if(pixels==null||pixels.length!=ArtworkRaster.BYTES)throw new IllegalArgumentException("Invalid raster length");
        this.pixels=pixels.clone();
        try{id=hex(MessageDigest.getInstance("SHA-256").digest(this.pixels),0,32);}
        catch(NoSuchAlgorithmException impossible){throw new IllegalStateException("SHA256 unavailable",impossible);}
    }
    String id(){return id;}
    boolean done(){return index>1+(pixels.length+CHUNK-1)/CHUNK;}
    String frame(String session,long sequence)throws IOException {
        if(done())throw new IOException("Artwork complete");
        if(index==0)return SidecarWire.envelope("art_begin",session,sequence)+",\"id\":\""+id+"\",\"format\":\"rgb565le\",\"width\":240,\"height\":240}";
        int offset=(index-1)*CHUNK;
        if(offset>=pixels.length)return SidecarWire.envelope("art_end",session,sequence)+",\"id\":\""+id+"\"}";
        return SidecarWire.envelope("art_chunk",session,sequence)+",\"id\":\""+id+"\",\"offset\":"+offset+",\"data\":\""+hex(pixels,offset,Math.min(CHUNK,pixels.length-offset))+"\"}";
    }
    void advance(){if(!done())index++;}
    private static String hex(byte[] bytes,int offset,int count){
        char[] out=new char[count*2];for(int i=0;i<count;i++){
            int value=bytes[offset+i]&255;out[i*2]=HEX[value>>>4];out[i*2+1]=HEX[value&15];
        }return new String(out);
    }
}
