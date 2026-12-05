// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

import java.io.Closeable;
import java.util.Arrays;
import java.util.function.LongSupplier;

/** One active download and one replaceable request. Never runs on the voice worker. */
final class ArtworkWorker implements Closeable {
    interface Loader { byte[] load(String base,String picture,String player)throws Exception; }
    static final class Image {
        private final byte[] pixels;
        Image(byte[] pixels){
            if(pixels==null||pixels.length!=ArtworkRaster.BYTES)throw new IllegalArgumentException("Invalid artwork raster");
            this.pixels=pixels.clone();
        }
        ArtworkFrames frames(){return new ArtworkFrames(pixels);}
    }
    private final Loader loader;
    private final LongSupplier clock;
    private final Thread thread;
    private String[] wanted;
    private long generation,retryAt;
    private int attempts;
    private boolean pending,closed;
    private Image result;
    ArtworkWorker(Loader loader){this(loader,()->System.nanoTime()/1000000);}
    ArtworkWorker(Loader loader,LongSupplier clock){
        this.loader=loader;this.clock=clock;
        thread=new Thread(this::run,"sidecar-artwork");thread.setDaemon(true);thread.start();
    }
    synchronized Image update(String base,String picture,String player,String track){
        if(closed)return null;
        String[] next=base.isEmpty()||picture.isEmpty()||player.isEmpty()?null:new String[]{base,picture,player,track};
        if(!Arrays.equals(wanted,next)){
            wanted=next;generation++;result=null;attempts=0;retryAt=0;pending=next!=null;notifyAll();
        }else if(next!=null&&result==null&&!pending&&attempts<3&&clock.getAsLong()>=retryAt){
            pending=true;notifyAll();
        }
        return result;
    }
    private void run(){
        while(true){
            String[] request;long revision;
            synchronized(this){
                while(!closed&&!pending)try{wait();}catch(InterruptedException ignored){if(closed)return;}
                if(closed)return;
                request=wanted;revision=generation;pending=false;attempts++;
                // Prevent repeated update ticks from queuing the in-flight request.
                retryAt=Long.MAX_VALUE;
            }
            Image image=null;
            try{image=new Image(loader.load(request[0],request[1],request[2]));}
            catch(Exception|OutOfMemoryError unavailable){/* Placeholder; never log source URL or token. */}
            synchronized(this){
                if(closed)return;
                if(revision==generation){result=image;retryAt=clock.getAsLong()+30000;}
            }
        }
    }
    @Override public synchronized void close(){
        if(closed)return;closed=true;generation++;wanted=null;result=null;pending=false;notifyAll();thread.interrupt();
    }
}
