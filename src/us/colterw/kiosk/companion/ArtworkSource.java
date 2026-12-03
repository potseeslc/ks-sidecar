// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

import java.io.*;
import java.net.*;

/** Selected player artwork only. Never send source URLs or tokens to a panel. */
final class ArtworkSource {
    static final int MAX_BYTES=1024*1024;
    static URI resolve(String base,String picture,String player)throws IOException {
        if(player==null||!player.matches("media_player\\.[a-z0-9_]+")||player.length()>255)
            throw new IOException("Invalid selected player");
        try{
            if(picture==null||picture.length()>2048)throw new IOException("Invalid artwork address");
            URI source=new URI(picture);
            if(source.isAbsolute()&&source.getRawPath()!=null&&source.getRawPath().matches("/imageproxy/[a-f0-9]{64}"))
                return musicAssistant(source);
            URI origin=new URI(base);
            if(!validHttp(origin)||origin.getRawQuery()!=null||origin.getRawFragment()!=null)
                throw new IOException("Invalid HA origin");
            URI absolute=origin.resolve(source);
            if(!validHttp(absolute)||!origin.getScheme().equalsIgnoreCase(absolute.getScheme())||
               !origin.getHost().equalsIgnoreCase(absolute.getHost())||port(origin)!=port(absolute)||
               absolute.getRawFragment()!=null||!absolute.getRawPath().equals("/api/media_player_proxy/"+player))
                throw new IOException("Image is outside selected player proxy");
            String query=absolute.getRawQuery();
            if(query==null||query.length()>2048)throw new IOException("Missing image token");
            boolean token=false,cache=false;
            for(String part:query.split("&",-1)){
                String[] pair=part.split("=",2);
                if(pair.length!=2||pair[1].isEmpty())throw new IOException("Invalid image query");
                if(pair[0].equals("token")&&!token){token=true;if(!pair[1].matches("[a-zA-Z0-9_-]{8,512}"))throw new IOException("Invalid image token");}
                else if(pair[0].equals("cache")&&!cache){cache=true;if(!pair[1].matches("[a-zA-Z0-9_-]{1,128}"))throw new IOException("Invalid image cache key");}
                else throw new IOException("Unexpected image query");
            }
            if(!token)throw new IOException("Missing image token");
            return absolute;
        }catch(URISyntaxException|NullPointerException invalid){throw new IOException("Invalid image address");}
    }
    private static URI musicAssistant(URI source)throws IOException {
        // This URL comes only from the selected HA player's state. Accept the
        // opaque-id MA image endpoint, never an arbitrary LAN URL or HA token.
        if(!validHttp(source)||source.getRawFragment()!=null||source.getPort()==0)
            throw new IOException("Invalid Music Assistant image");
        try{PanelProbe.privateAddress(source.getHost());}
        catch(IllegalArgumentException invalid){throw new IOException("Artwork must use a private IPv4 address");}
        for(String part:source.getHost().split("\\."))
            if(part.length()>1&&part.startsWith("0"))throw new IOException("Ambiguous artwork address");
        String query=source.getRawQuery();
        if(query!=null){
            boolean size=false,format=false;
            for(String part:query.split("&",-1)){
                String[] pair=part.split("=",2);
                if(pair.length!=2)throw new IOException("Invalid image options");
                if(pair[0].equals("size")&&!size){
                    size=true;
                    if(!pair[1].matches("[0-9]{1,4}")||Integer.parseInt(pair[1])>1024)throw new IOException("Image size limit");
                }else if(pair[0].equals("fmt")&&!format){
                    format=true;
                    if(!pair[1].matches("jpg|jpeg|png|webp"))throw new IOException("Unsupported image format");
                }else throw new IOException("Unexpected image option");
            }
        }
        return source;
    }
    private static boolean validHttp(URI uri){
        return ("http".equalsIgnoreCase(uri.getScheme())||"https".equalsIgnoreCase(uri.getScheme()))&&
            uri.getHost()!=null&&uri.getRawUserInfo()==null&&uri.getPort()>=-1&&uri.getPort()<=65535;
    }
    private static int port(URI uri){return uri.getPort()!=-1?uri.getPort():"https".equalsIgnoreCase(uri.getScheme())?443:80;}
    static byte[] readBounded(InputStream input)throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];
        long deadline=System.nanoTime()+10000000000L;
        for(int count;(count=input.read(buffer))!=-1;){
            if(System.nanoTime()>=deadline)throw new IOException("Artwork read timed out");
            if(out.size()+count>MAX_BYTES)throw new IOException("Artwork too large");
            out.write(buffer,0,count);
        }
        if(out.size()==0)throw new IOException("Empty artwork");
        return out.toByteArray();
    }
    static byte[] fetch(String base,String picture,String player)throws IOException {
        URI source=resolve(base,picture,player);
        HttpURLConnection connection=(HttpURLConnection)source.toURL().openConnection();
        connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(3000);connection.setReadTimeout(3000);
        connection.setUseCaches(false);connection.setRequestProperty("Accept","image/jpeg,image/png,image/webp");
        try{
            if(connection.getResponseCode()!=200)throw new IOException("Artwork unavailable");
            String type=connection.getContentType();
            if(type==null||!(type.split(";",2)[0].equalsIgnoreCase("image/jpeg")||type.split(";",2)[0].equalsIgnoreCase("image/png")||type.split(";",2)[0].equalsIgnoreCase("image/webp")))throw new IOException("Unsupported artwork format");
            if(connection.getContentLengthLong()>MAX_BYTES)throw new IOException("Artwork too large");
            try(InputStream input=connection.getInputStream()){return readBounded(input);}
        }finally{connection.disconnect();}
    }
}
