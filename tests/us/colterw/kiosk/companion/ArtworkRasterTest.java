package us.colterw.kiosk.companion;
import java.util.*;
final class ArtworkRasterTest {
    static void run(){
        PluginTest.check(Arrays.equals(ArtworkRaster.fit(1000,1000),new int[]{0,0,240,240}),"square fit");
        PluginTest.check(Arrays.equals(ArtworkRaster.fit(1600,900),new int[]{0,52,240,135}),"wide fit without stretching");
        PluginTest.check(Arrays.equals(ArtworkRaster.fit(900,1600),new int[]{52,0,135,240}),"portrait fit without cropping");
        PluginTest.check(ArtworkRaster.sample(4096,4096)==8&&ArtworkRaster.sample(513,300)==2,"bounded decode sampling");
        for(int[] bad:Arrays.asList(new int[]{0,240},new int[]{4097,10},new int[]{10,-1})){
            try{ArtworkRaster.sample(bad[0],bad[1]);throw new AssertionError("Invalid dimensions accepted");}catch(IllegalArgumentException expected){}
        }
        int[] pixels=new int[ArtworkRaster.PIXELS];Arrays.fill(pixels,0xFF000000);pixels[0]=0xFFFF0000;pixels[1]=0xFF00FF00;pixels[2]=0xFF0000FF;pixels[3]=0xFFFFFFFF;
        byte[] bytes=ArtworkRaster.rgb565(pixels);
        PluginTest.check(bytes.length==115200&&Arrays.equals(Arrays.copyOf(bytes,8),new byte[]{0,(byte)0xf8,(byte)0xe0,7,31,0,(byte)255,(byte)255}),"RGB565 byte order");
        pixels[0]=0;try{ArtworkRaster.rgb565(pixels);throw new AssertionError("Transparent pixel accepted");}catch(IllegalArgumentException expected){}
    }
}
