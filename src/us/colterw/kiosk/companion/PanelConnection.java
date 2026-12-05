// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

import java.io.Closeable;
import java.io.IOException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Collections;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import org.java_websocket.WebSocket;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.drafts.Draft_6455;
import org.java_websocket.framing.Framedata;
import org.java_websocket.handshake.ServerHandshake;

/** One pinned connection, no automatic retries or queued application messages.
 * connect() runs on a worker. The owning runtime must generation-check callbacks.
 * This transport is not yet connected to the plugin lifecycle. */
final class PanelConnection implements DirectSidecar.Transport {
    interface Listener {
        void opened();
        void message(String text);
        void closed();
        default void closed(CloseKind kind){closed();}
    }
    enum CloseKind { REMOTE_CLOSE, LOCAL_CLOSE, SOCKET_TIMEOUT, TLS_ERROR, IO_ERROR, TRANSPORT_ERROR, BINARY_FRAME, SERVER_PING }
    static CloseKind classify(Exception error){
        if(error instanceof java.net.SocketTimeoutException)return CloseKind.SOCKET_TIMEOUT;
        if(error instanceof javax.net.ssl.SSLException)return CloseKind.TLS_ERROR;
        if(error instanceof IOException)return CloseKind.IO_ERROR;
        return CloseKind.TRANSPORT_ERROR;
    }
    private CloseKind closeKind;
    private synchronized void reason(CloseKind kind){if(closeKind==null)closeKind=kind;}
    private final PanelTls tls = new PanelTls();
    private WebSocketClient client;
    private volatile boolean closed;
    private boolean notified;
    private boolean started;
    private final Listener listener;
    PanelConnection(Listener listener) {
        if(listener==null)throw new IllegalArgumentException("Listener required");
        this.listener=listener;
    }
    static boolean validCredential(String token) {
        return token!=null&&token.matches("[a-f0-9]{64}");
    }
    public void connect(String address,String pin,String credential) throws IOException,GeneralSecurityException {
        if(!validCredential(credential))throw new IllegalArgumentException("Invalid panel credential");
        PanelProbe.privateAddress(address);PanelTls.decodePin(pin);
        synchronized(this) {
            if(closed||started)throw new IOException("Connection already used");
            started=true;
        }
        // Application headers cannot be sent until certificate verification completes.
        SSLSocket socket=tls.pinned(address,pin);socket.setSoTimeout(10000);
        WebSocketClient next=new WebSocketClient(URI.create("wss://"+address+":8443/sidecar"),
                new Draft_6455(Collections.emptyList(),4096),
                Collections.singletonMap("Authorization","Bearer "+credential),2000) {
            @Override protected void onSetSSLParameters(SSLParameters parameters) {
                // Panel identity is the exact SHA-256 pin already verified above,
                // not a public-CA DNS name. Keep the connection-specific trust manager.
                parameters.setEndpointIdentificationAlgorithm(null);
            }
            @Override public void onOpen(ServerHandshake handshake) {
                if(!closed)listener.opened();
            }
            @Override public void onMessage(String message) {
                if(!closed)listener.message(message);
            }
            @Override public void onMessage(ByteBuffer bytes) {
                reason(CloseKind.BINARY_FRAME);PanelConnection.this.close(); // No panel-to-host binary protocol.
            }
            @Override public void onWebsocketPing(WebSocket connection,Framedata frame) {
                // The host sends application heartbeats; unsolicited server pings
                // must not create an unbounded library auto-pong write queue.
                reason(CloseKind.SERVER_PING);PanelConnection.this.close();
            }
            @Override public void onClose(int code,String reason,boolean remote) {reason(remote?CloseKind.REMOTE_CLOSE:CloseKind.LOCAL_CLOSE);finish();}
            @Override public void onError(Exception error) {
                // Never log errors that could contain handshake headers or payloads.
                reason(classify(error));PanelConnection.this.close();
            }
        };
        next.setSocket(socket);next.setConnectionLostTimeout(0);next.setDaemon(true);
        synchronized(this) {
            if(closed){tls.close();throw new IOException("Canceled");}
            client=next;next.connect();
        }
    }
    public synchronized boolean send(String message) {
        if(message==null||message.isEmpty()||message.getBytes(StandardCharsets.UTF_8).length>20480)return false;
        if(closed||client==null||!client.isOpen()||client.hasBufferedData())return false;
        try {client.send(message);return true;}
        catch(RuntimeException error){return false;}
    }
    private void finish() {
        CloseKind kind;
        synchronized(this){if(notified)return;notified=true;closed=true;kind=closeKind==null?CloseKind.LOCAL_CLOSE:closeKind;}
        tls.close();listener.closed(kind);
    }
    @Override public void close() {
        WebSocketClient current;
        synchronized(this){closed=true;current=client;}
        tls.close();
        if(current!=null)current.closeConnection(1000,"Closed");
        finish();
    }
}
