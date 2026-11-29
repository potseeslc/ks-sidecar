// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Read-only feasibility probe. Never sends credentials, voice, state or control. */
final class PanelProbe implements Closeable {
    private volatile Socket socket;
    private volatile boolean closed;
    static byte[] privateAddress(String s) {
        if(s==null||!s.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))throw new IllegalArgumentException("Use a private IPv4 address");
        String[] bits=s.split("\\.");byte[] a=new byte[4];int[] n=new int[4];
        for(int i=0;i<4;i++){n[i]=Integer.parseInt(bits[i]);if(n[i]>255)throw new IllegalArgumentException("Invalid address");a[i]=(byte)n[i];}
        if(!(n[0]==10||(n[0]==172&&n[1]>=16&&n[1]<=31)||(n[0]==192&&n[1]==168)))
            throw new IllegalArgumentException("Use a private IPv4 address");
        if(n[3]==0||n[3]==255)throw new IllegalArgumentException("Use a host address");
        return a;
    }
    String run(String address) throws IOException {
        byte[] bytes=privateAddress(address);
        Socket local=new Socket();
        synchronized(this){if(closed){local.close();throw new IOException("Canceled");}socket=local;}
        try {
            local.connect(new InetSocketAddress(InetAddress.getByAddress(bytes),80),1500);
            long deadline=System.nanoTime()+1500000000L;
            local.setSoTimeout(1500);
            local.getOutputStream().write(("GET /api/v1/capabilities HTTP/1.0\r\nHost: "+address+"\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            InputStream in=local.getInputStream();ByteArrayOutputStream line=new ByteArrayOutputStream();
            for(int i=0;i<256;i++){
                long remaining=deadline-System.nanoTime();
                if(remaining<=0)throw new SocketTimeoutException();
                local.setSoTimeout((int)Math.max(1,remaining/1000000));
                int ch=in.read();if(ch<0||ch=='\n')break;line.write(ch);
            }
            String status=new String(line.toByteArray(),StandardCharsets.US_ASCII).trim();
            if(!status.matches("HTTP/1\\.[01] 200( .*)?"))throw new IOException("Unexpected response");
            return "Direct LAN reachability verified; secure pairing not yet implemented";
        } finally {local.close();synchronized(this){if(socket==local)socket=null;}}
    }
    @Override public synchronized void close() {closed=true;if(socket!=null)try{socket.close();}catch(IOException ignored){} }
}
