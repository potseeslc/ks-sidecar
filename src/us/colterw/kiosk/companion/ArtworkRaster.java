// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

/** Fixed raster contract: square canvas, aspect-fit image, little-endian RGB565. */
final class ArtworkRaster {
    static final int EDGE=240,PIXELS=EDGE*EDGE,BYTES=PIXELS*2;
    static int sample(int width,int height){
        if(width<1||height<1||width>4096||height>4096)throw new IllegalArgumentException("Artwork dimensions out of bounds");
        int sample=1;
        while((width+sample-1)/sample>512||(height+sample-1)/sample>512)sample*=2;
        return sample;
    }
    static int[] fit(int width,int height){
        sample(width,height);
        double scale=Math.min((double)EDGE/width,(double)EDGE/height);
        int w=Math.max(1,Math.min(EDGE,(int)Math.round(width*scale)));
        int h=Math.max(1,Math.min(EDGE,(int)Math.round(height*scale)));
        return new int[]{(EDGE-w)/2,(EDGE-h)/2,w,h};
    }
    static byte[] rgb565(int[] opaqueArgb){
        if(opaqueArgb==null||opaqueArgb.length!=PIXELS)throw new IllegalArgumentException("Invalid raster length");
        byte[] result=new byte[BYTES];
        for(int i=0;i<PIXELS;i++){
            int color=opaqueArgb[i];
            if((color>>>24)!=255)throw new IllegalArgumentException("Raster must be opaque");
            int packed=((color>>>19)&31)<<11|((color>>>10)&63)<<5|((color>>>3)&31);
            result[i*2]=(byte)packed;result[i*2+1]=(byte)(packed>>>8);
        }
        return result;
    }
}
