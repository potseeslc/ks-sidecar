// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import javax.net.ssl.SSLSocket;

/** Strict bounded HTTP/1.x exchange for the two fixed setup endpoints. */
final class PanelHttp {
    static String post(PanelTls connection,String address,String pin,String path,String claim)
            throws IOException,GeneralSecurityException {
        if(!(path.equals("/pair/request")||path.equals("/pair/claim"))||!claim.matches("[a-f0-9]{64}"))
            throw new IllegalArgumentException("Invalid pairing request");
        try {
            SSLSocket socket=connection.pinned(address,pin);
            long deadline=System.nanoTime()+3000000000L;
            String request="POST "+path+" HTTP/1.0\r\nHost: "+address+"\r\nContent-Type: text/plain\r\nContent-Length: 64\r\nConnection: close\r\n\r\n"+claim;
            socket.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
            InputStream in=socket.getInputStream();
            String status=line(in,socket,deadline);int size=-1,total=status.length();
            for(int i=0;i<32;i++){
                String header=line(in,socket,deadline);total+=header.length();if(total>4096)throw new IOException("Large headers");
                if(header.isEmpty())break;
                int colon=header.indexOf(':');if(colon<1)throw new IOException("Invalid header");
                String key=header.substring(0,colon).trim(),value=header.substring(colon+1).trim();
                if(key.equalsIgnoreCase("Content-Length")){
                    if(size!=-1||!value.matches("[0-9]{1,4}"))throw new IOException("Invalid length");
                    size=Integer.parseInt(value);
                }
                if(key.equalsIgnoreCase("Transfer-Encoding"))throw new IOException("Unexpected transfer encoding");
                if(i==31)throw new IOException("Too many headers");
            }
            if(!status.matches("HTTP/1\\.[01] 200( .*)?"))throw new IOException("Pairing not approved or expired");
            if(size<0||size>512)throw new IOException("Invalid response size");
            byte[] body=new byte[size];int count=0;
            while(count<size){timeout(socket,deadline);int n=in.read(body,count,size-count);if(n<0)throw new EOFException();count+=n;}
            return new String(body,StandardCharsets.US_ASCII);
        } finally {connection.close();}
    }
    private static void timeout(SSLSocket socket,long deadline)throws IOException {
        long remaining=deadline-System.nanoTime();if(remaining<=0)throw new java.net.SocketTimeoutException();
        socket.setSoTimeout((int)Math.max(1,remaining/1000000));
    }
    private static String line(InputStream in,SSLSocket socket,long deadline)throws IOException {
        ByteArrayOutputStream result=new ByteArrayOutputStream();
        for(int i=0;i<1024;i++){timeout(socket,deadline);int c=in.read();if(c<0)throw new EOFException();
            if(c=='\n')return new String(result.toByteArray(),StandardCharsets.US_ASCII).trim();result.write(c);}
        throw new IOException("Long header");
    }
}
