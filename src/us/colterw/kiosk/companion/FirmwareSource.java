// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.function.LongSupplier;

/** Cancellable, bounded public release download. Never uses household credentials. */
final class FirmwareSource implements FirmwareSetup.DownloadSource {
    static final String ASSET="guition-480.signed.bin";
    interface Connections {HttpURLConnection open(URI uri)throws IOException;}
    static final class Download {
        final FirmwareRelease release;final byte[] image;
        Download(FirmwareRelease release,byte[] image){this.release=release;this.image=image;}
    }
    private final Connections connections;private final LongSupplier clock;
    private volatile boolean closed;private HttpURLConnection active;
    FirmwareSource(){this(uri->(HttpURLConnection)uri.toURL().openConnection(),()->System.nanoTime()/1000000);}
    FirmwareSource(Connections connections,LongSupplier clock){this.connections=connections;this.clock=clock;}
    static URI asset(String tag,boolean metadata)throws IOException {
        if(tag==null||!tag.matches("v?[0-9]+\\.[0-9]+\\.[0-9]+(?:-[a-zA-Z0-9.-]+)?")||tag.length()>80)
            throw new IOException("Invalid release tag");
        return URI.create("https://github.com/potseeslc/ks-sidecar/releases/download/"+tag+"/"+ASSET+(metadata?".json":""));
    }
    static URI redirect(URI original,String location)throws IOException {
        try{
            if(location==null||location.length()>8192)throw new IOException("Invalid release redirect");
            URI next=original.resolve(location);
            if(!"https".equals(next.getScheme())||next.getRawUserInfo()!=null||next.getRawFragment()!=null||
               (next.getPort()!=-1&&next.getPort()!=443)||!"release-assets.githubusercontent.com".equals(next.getHost()))
                throw new IOException("Release redirect outside GitHub assets");
            return next;
        }catch(IllegalArgumentException invalid){throw new IOException("Invalid release redirect");}
    }
    public Download fetch(String tag)throws IOException {
        final long started=clock.getAsLong();
        FirmwareRelease release=FirmwareRelease.parse(new String(fetch(asset(tag,true),4096,started),StandardCharsets.UTF_8));
        byte[] image=fetch(asset(tag,false),release.size,started);release.validate(image);
        return new Download(release,image);
    }
    private void check(long started)throws IOException {
        long now=clock.getAsLong();
        if(closed||Thread.currentThread().isInterrupted())throw new IOException("Firmware download canceled");
        if(now<started||now-started>=30000)throw new IOException("Firmware download timed out");
    }
    private byte[] fetch(URI source,int limit,long started)throws IOException {
        for(int redirects=0;redirects<=2;redirects++){
            check(started);HttpURLConnection connection=connections.open(source);
            synchronized(this){if(closed){connection.disconnect();throw new IOException("Firmware download canceled");}active=connection;}
            try{
                connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(3000);connection.setReadTimeout(3000);
                connection.setUseCaches(false);connection.setRequestProperty("Accept","application/octet-stream");
                connection.setRequestProperty("Accept-Encoding","identity");
                int code=connection.getResponseCode();check(started);
                if(code==301||code==302||code==303||code==307||code==308){source=redirect(source,connection.getHeaderField("Location"));continue;}
                if(code!=200)throw new IOException("Release asset unavailable (HTTP "+code+")");
                String encoding=connection.getContentEncoding();
                if(encoding!=null&&!encoding.equalsIgnoreCase("identity"))throw new IOException("Unexpected release encoding");
                long length=connection.getContentLengthLong();if(length>limit)throw new IOException("Release asset exceeds size limit");
                ByteArrayOutputStream out=new ByteArrayOutputStream(Math.min(limit,8192));byte[] buffer=new byte[8192];
                try(InputStream input=connection.getInputStream()){
                    for(int count;(count=input.read(buffer))!=-1;){
                        check(started);if(count>limit-out.size())throw new IOException("Release asset exceeds size limit");out.write(buffer,0,count);
                    }
                }
                check(started);if(out.size()==0||(length>=0&&length!=out.size()))throw new IOException("Incomplete release asset");
                return out.toByteArray();
            }finally{connection.disconnect();synchronized(this){if(active==connection)active=null;}}
        }
        throw new IOException("Too many release redirects");
    }
    public synchronized void close(){closed=true;if(active!=null)active.disconnect();}
}
