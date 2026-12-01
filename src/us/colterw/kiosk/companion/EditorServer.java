// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import me.jxl.kiosk.plugins.PluginHost;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
/** Small LAN-only HTTP endpoint. Exact routes; no filesystem or arbitrary command proxy. */
final class EditorServer implements AutoCloseable {
 interface Backend {Object read();Object apply(Map<String,Object> request);Object entities() throws Exception;}
 private final PluginHost host;private final Backend backend;private final ServerSocket listener;
 private final ThreadPoolExecutor workers=new ThreadPoolExecutor(2,2,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(4),r->{Thread t=new Thread(r,"sidecar-editor-request");t.setDaemon(true);return t;});
 private volatile boolean closed;
 EditorServer(PluginHost host,Backend backend)throws IOException {
  this.host=host;this.backend=backend;listener=new ServerSocket();listener.setReuseAddress(true);listener.bind(new InetSocketAddress("0.0.0.0",2325),4);
  Thread t=new Thread(()->{while(!closed)try{Socket s=listener.accept();if(!s.getInetAddress().isSiteLocalAddress()&&!s.getInetAddress().isLoopbackAddress()){s.close();continue;}try{workers.execute(()->serve(s));}catch(RejectedExecutionException full){s.close();}}catch(IOException ignored){}},"sidecar-editor");t.setDaemon(true);t.start();
 }
 static byte[] bounded(InputStream in,int max)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(out.size()+n>max)throw new IOException("Response limit");out.write(b,0,n);}return out.toByteArray();}
 static String line(InputStream in)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();int c;while((c=in.read())!=-1){if(c=='\n')break;if(out.size()>=4096)throw new IOException("Header limit");out.write(c);}if(c==-1&&out.size()==0)throw new EOFException();String s=out.toString("US-ASCII");if(!s.endsWith("\r"))throw new IOException("Invalid header");return s.substring(0,s.length()-1);}
 static String admin(String path,String token,byte[] body)throws IOException{
  HttpURLConnection c=(HttpURLConnection)new URL("http://127.0.0.1:2324/api/"+path).openConnection();c.setConnectTimeout(3000);c.setReadTimeout(5000);c.setInstanceFollowRedirects(false);c.setRequestMethod("POST");c.setRequestProperty("Content-Type","application/json");if(token!=null)c.setRequestProperty("Authorization",token);c.setDoOutput(true);
  try{try(OutputStream o=c.getOutputStream()){o.write(body);}if(c.getResponseCode()!=200)throw new SecurityException("Sign in to Kiosk Remote Admin");try(InputStream in=c.getInputStream()){return new String(bounded(in,4*1024*1024),StandardCharsets.UTF_8);}}finally{c.disconnect();}
 }
 private void serve(Socket socket){try(Socket s=socket){s.setSoTimeout(5000);InputStream in=s.getInputStream();String[] request=line(in).split(" ");if(request.length!=3||!request[2].equals("HTTP/1.1"))throw new IOException("Request");Map<String,String> headers=new HashMap<>();int total=0;for(;;){String l=line(in);if(l.isEmpty())break;total+=l.length();if(total>8192)throw new IOException("Headers");int colon=l.indexOf(':');if(colon<=0||headers.put(l.substring(0,colon).toLowerCase(Locale.ROOT),l.substring(colon+1).trim())!=null)throw new IOException("Repeated header");}
   String hostHeader=headers.get("host");String expected=s.getLocalAddress().getHostAddress()+":2325";
   if(!expected.equals(hostHeader)&&!"127.0.0.1:2325".equals(hostHeader))throw new SecurityException("Use the Dot's local IP address");
   String origin=headers.get("origin");if(origin!=null&&!origin.equals("http://"+hostHeader))throw new SecurityException("Origin refused");
   if(headers.containsKey("transfer-encoding"))throw new IOException("Encoding");
   int length=Integer.parseInt(headers.getOrDefault("content-length","0"));if(length<0||length>40000)throw new IOException("Body limit");byte[] body=new byte[length];new DataInputStream(in).readFully(body);
   String path=request[1],method=request[0];byte[] response;String mime="application/json";int status=200;
   try{
    if(method.equals("GET")&&Arrays.asList("/","/index.html","/style.css","/app.mjs","/layout.mjs","/catalog.json").contains(path)){
     String file=path.equals("/")?"index.html":path.substring(1);try(InputStream asset=host.openAsset("editor/"+file)){response=bounded(asset,200000);}mime=file.endsWith("html")?"text/html":file.endsWith("css")?"text/css":file.endsWith("mjs")?"text/javascript":"application/json";
    }else if(method.equals("POST")&&path.equals("/api/login")){
     if(!("http://"+hostHeader).equals(origin))throw new SecurityException("Origin required");
     Map<String,Object> login=EditorLayout.object(EditorLayout.JSON.fromJson(new String(body,StandardCharsets.UTF_8),Object.class));String password=EditorLayout.text(login.get("password"),256);
     Map<String,Object> result=EditorLayout.object(EditorLayout.JSON.fromJson(admin("login",null,EditorLayout.JSON.toJson(Collections.singletonMap("password",password)).getBytes(StandardCharsets.UTF_8)),Object.class));
     // Only the login result is returned, never getPluginState's settings/secrets.
     response=EditorLayout.JSON.toJson(result).getBytes(StandardCharsets.UTF_8);
    }else{
     String token=headers.get("authorization");if(token==null||!token.startsWith("Bearer ")||token.length()>2048)throw new SecurityException("Sign in required");
     Map<String,Object> check=EditorLayout.object(EditorLayout.JSON.fromJson(admin("commands/getPluginState",token,"{}".getBytes(StandardCharsets.UTF_8)),Object.class));if(!Boolean.TRUE.equals(check.get("ok")))throw new SecurityException("Session expired");
     Object result;
     if(method.equals("GET")&&path.equals("/api/layout"))result=backend.read();
     else if(method.equals("GET")&&path.equals("/api/entities")){
      Map<String,Object> listed=EditorLayout.object(EditorLayout.JSON.fromJson(admin("commands/haListEntities",token,"{}".getBytes(StandardCharsets.UTF_8)),Object.class));
      if(!Boolean.TRUE.equals(listed.get("ok")))throw new IOException("Entity list unavailable");
      List<Map<String,Object>> choices=new ArrayList<>();Object data=listed.get("data");
      if(data instanceof List)for(Object item:(List<?>)data){
       if(!(item instanceof Map))continue;Map<?,?> row=(Map<?,?>)item;String id=String.valueOf(row.get("entity_id"));
       if(!id.matches("(light|switch|input_boolean|fan|scene|script|automation|button|input_button|sensor|binary_sensor|media_player)\\.[a-z0-9_]+"))continue;
       Map<String,Object> choice=new LinkedHashMap<>();choice.put("entity_id",id);Object name=row.get("name");choice.put("name",name instanceof String?name:id);choices.add(choice);
      }result=choices;
     }
     else if(method.equals("PUT")&&path.equals("/api/layout")){
      if(!("http://"+hostHeader).equals(origin)||!headers.getOrDefault("content-type","").startsWith("application/json"))throw new SecurityException("Origin and JSON required");
      result=backend.apply(EditorLayout.object(EditorLayout.JSON.fromJson(new String(body,StandardCharsets.UTF_8),Object.class)));
     }else throw new IllegalArgumentException("Unknown editor endpoint");
     response=EditorLayout.JSON.toJson(result).getBytes(StandardCharsets.UTF_8);
    }
   }catch(SecurityException e){status=401;response="{\"error\":\"Sign in to Kiosk Remote Admin again\"}".getBytes(StandardCharsets.UTF_8);}
   catch(IllegalArgumentException e){status=400;response=EditorLayout.JSON.toJson(Collections.singletonMap("error",e.getMessage())).getBytes(StandardCharsets.UTF_8);}
   catch(Exception e){status=503;response="{\"error\":\"Editor service unavailable; retry shortly\"}".getBytes(StandardCharsets.UTF_8);}
   OutputStream out=s.getOutputStream();out.write(("HTTP/1.1 "+status+" Result\r\nContent-Type: "+mime+"; charset=utf-8\r\nContent-Length: "+response.length+"\r\nConnection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nContent-Security-Policy: default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'\r\n\r\n").getBytes(StandardCharsets.US_ASCII));out.write(response);out.flush();
  }catch(Exception ignored){/* Never log credentials or request bodies. */}}
 public void close(){closed=true;try{listener.close();}catch(IOException ignored){}workers.shutdownNow();}
}
