// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.*;
import java.util.*;
import javax.net.ssl.*;

/** TLS certificate inspection/pinning. Discovery never sends application data.
 * Call on a worker; close() cancels connect/handshake. No global trust overrides. */
final class PanelTls implements Closeable {
    private Socket socket;
    private boolean closed;
    static byte[] decodePin(String pin) {
        if(pin==null||!pin.matches("[a-fA-F0-9]{64}"))throw new IllegalArgumentException("Invalid certificate pin");
        byte[] bytes=new byte[32];for(int i=0;i<32;i++)bytes[i]=(byte)Integer.parseInt(pin.substring(i*2,i*2+2),16);
        return bytes;
    }
    static String fingerprint(X509Certificate cert) throws GeneralSecurityException {
        byte[] digest=MessageDigest.getInstance("SHA-256").digest(cert.getEncoded());
        StringBuilder hex=new StringBuilder();for(byte b:digest)hex.append(String.format(Locale.ROOT,"%02X",b&255));return hex.toString();
    }
    static void verify(X509Certificate[] chain,byte[] pin) throws GeneralSecurityException {
        if(chain==null||chain.length!=1)throw new CertificateException("Expected device certificate");
        chain[0].checkValidity();chain[0].verify(chain[0].getPublicKey());
        byte[] actual=MessageDigest.getInstance("SHA-256").digest(chain[0].getEncoded());
        if(pin!=null&&!MessageDigest.isEqual(pin,actual))throw new CertificateException("Panel identity changed");
    }
    private SSLSocket connect(String address,String pin,boolean inspect) throws IOException,GeneralSecurityException {
        byte[] ip=PanelProbe.privateAddress(address);
        final byte[] expected=inspect?null:decodePin(pin);
        X509TrustManager trust=new X509TrustManager() {
            public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
            public void checkClientTrusted(X509Certificate[] c,String a)throws CertificateException{throw new CertificateException("Client mode only");}
            public void checkServerTrusted(X509Certificate[] chain,String auth)throws CertificateException {
                try {verify(chain,expected);}catch(GeneralSecurityException error){throw new CertificateException("Untrusted panel identity",error);}
            }
        };
        SSLContext context=SSLContext.getInstance("TLS");context.init(null,new TrustManager[]{trust},new SecureRandom());
        Socket raw=new Socket();own(raw);
        try {
            raw.connect(new InetSocketAddress(InetAddress.getByAddress(ip),8443),2000);
            raw.setSoTimeout(2000);
            SSLSocket tls=(SSLSocket)context.getSocketFactory().createSocket(raw,address,8443,true);
            own(tls);
            List<String> protocols=new ArrayList<>();for(String p:tls.getSupportedProtocols())if(p.equals("TLSv1.2")||p.equals("TLSv1.3"))protocols.add(p);
            tls.setEnabledProtocols(protocols.toArray(new String[0]));tls.setSoTimeout(2000);tls.startHandshake();return tls;
        } catch(IOException|RuntimeException error){close();throw error;}
    }
    String inspect(String address) throws IOException,GeneralSecurityException {
        try {
            SSLSocket tls=connect(address,null,true);
            return fingerprint((X509Certificate)tls.getSession().getPeerCertificates()[0]);
        } finally {close();}
    }
    SSLSocket pinned(String address,String pin) throws IOException,GeneralSecurityException {
        return connect(address,pin,false);
    }
    private synchronized void own(Socket next)throws IOException {
        if(closed){next.close();throw new IOException("Canceled");}socket=next;
    }
    @Override public synchronized void close() {
        closed=true;if(socket!=null)try{socket.close();}catch(IOException ignored){}
    }
}
