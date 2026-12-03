// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

import java.io.*;
import java.net.*;
import java.util.*;
import java.security.SecureRandom;

/** Short-lived address discovery only. Never sends credentials or changes pairing. */
class PanelDiscovery implements Closeable {
    static final String TYPE="_ks-sidecar._tcp.local.";
    static final int MAX_RESULTS=16;
    private volatile boolean closed;
    private MulticastSocket active;
    static boolean compatible(int port,Map<String,String> txt,String address){
        if(port!=8443||!"ks-sidecar".equals(txt.get("product"))||
           !"guition-esp32-s3-4848s040".equals(txt.get("board"))||
           !"1".equals(txt.get("protocol"))||!"480".equals(txt.get("width"))||!"480".equals(txt.get("height")))return false;
        try{PanelProbe.privateAddress(address);return true;}catch(IllegalArgumentException rejected){return false;}
    }
    static String effectiveAddress(Map<String,Object> settings){
        String manual=Conversation.text(settings.get("panelAddress"),64).trim();
        return manual.isEmpty()?Conversation.text(settings.get("discoveredPanel"),64).trim():manual;
    }
    List<String> scan() throws IOException {
        SortedSet<String> found=new TreeSet<>();
        Enumeration<NetworkInterface> interfaces=NetworkInterface.getNetworkInterfaces();
        int inspected=0;
        while(interfaces!=null&&interfaces.hasMoreElements()&&!closed&&inspected<2){
            NetworkInterface iface=interfaces.nextElement();
            if(!iface.isUp()||iface.isLoopback()||!iface.supportsMulticast())continue;
            Enumeration<InetAddress> addresses=iface.getInetAddresses();
            while(addresses.hasMoreElements()&&!closed&&inspected<2){
                InetAddress local=addresses.nextElement();
                if(!(local instanceof Inet4Address)||!local.isSiteLocalAddress())continue;
                inspected++;
                DiscoveryRecords records=new DiscoveryRecords();
                try(MulticastSocket socket=new MulticastSocket(new InetSocketAddress(local,0))){
                    synchronized(this){if(closed)break;active=socket;}
                    socket.setNetworkInterface(iface);socket.setTimeToLive(255);socket.setSoTimeout(200);
                    int id=new SecureRandom().nextInt(65536);byte[] query=DiscoveryRecords.query(id);
                    InetAddress group=InetAddress.getByAddress(new byte[]{(byte)224,0,0,(byte)251});
                    long start=System.nanoTime(),sent=-1000000000L;int packets=0;
                    // RFC6762 legacy unicast response: query from an ephemeral port.
                    // No multicast receiver threads or library-owned timers are created.
                    while(!closed&&!Thread.currentThread().isInterrupted()&&System.nanoTime()-start<4000000000L&&packets<64){
                        long elapsed=System.nanoTime()-start;
                        if(elapsed-sent>=1000000000L){socket.send(new DatagramPacket(query,query.length,group,5353));sent=elapsed;}
                        byte[] bytes=new byte[9001];DatagramPacket packet=new DatagramPacket(bytes,bytes.length);
                        try{socket.receive(packet);}catch(SocketTimeoutException timeout){continue;}
                        packets++;
                        if(packet.getPort()!=5353||!packet.getAddress().isSiteLocalAddress()||packet.getLength()>9000)continue;
                        records.accept(Arrays.copyOf(bytes,packet.getLength()),id);
                    }
                    for(String ip:records.results())if(found.size()<MAX_RESULTS)found.add(ip);
                }catch(SocketException error){if(!closed)throw error;}
                finally{synchronized(this){active=null;}}

            }
        }
        return new ArrayList<>(found);
    }
    @Override public synchronized void close(){closed=true;if(active!=null)active.close();}
}
