// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

import android.graphics.*;
import java.io.IOException;

/** Decode on the artwork worker only; bounded input, dimensions and raster. */
final class ArtworkDecoder {
    static byte[] decode(byte[] encoded)throws IOException {
        if(encoded==null||encoded.length==0||encoded.length>ArtworkSource.MAX_BYTES)throw new IOException("Invalid artwork length");
        Bitmap source=null,canvasBitmap=null;
        try{
            BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(encoded,0,encoded.length,bounds);
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inSampleSize=ArtworkRaster.sample(bounds.outWidth,bounds.outHeight);
            options.inPreferredConfig=Bitmap.Config.ARGB_8888;options.inScaled=false;
            source=BitmapFactory.decodeByteArray(encoded,0,encoded.length,options);
            if(source==null||source.getWidth()<1||source.getHeight()<1||source.getWidth()>512||source.getHeight()>512)throw new IOException("Artwork decode unavailable");
            canvasBitmap=Bitmap.createBitmap(ArtworkRaster.EDGE,ArtworkRaster.EDGE,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(canvasBitmap);canvas.drawColor(0xFF141319);
            int[] rect=ArtworkRaster.fit(source.getWidth(),source.getHeight());
            Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);
            canvas.drawBitmap(source,null,new Rect(rect[0],rect[1],rect[0]+rect[2],rect[1]+rect[3]),paint);
            int[] pixels=new int[ArtworkRaster.PIXELS];
            canvasBitmap.getPixels(pixels,0,ArtworkRaster.EDGE,0,0,ArtworkRaster.EDGE,ArtworkRaster.EDGE);
            return ArtworkRaster.rgb565(pixels);
        }catch(IllegalArgumentException invalid){throw new IOException("Artwork dimensions unsupported");}
        catch(OutOfMemoryError limited){throw new IOException("Artwork memory unavailable");}
        finally{
            if(source!=null)source.recycle();
            if(canvasBitmap!=null)canvasBitmap.recycle();
        }
    }
}
