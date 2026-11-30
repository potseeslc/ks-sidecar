// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

import java.io.*;
import java.net.*;
import java.util.*;
import javax.jmdns.JmDNS;
import javax.jmdns.ServiceInfo;

/** Short-lived address discovery only. Never sends credentials or changes pairing. */
class PanelDiscovery implements Closeable {
    static final String TYPE="_ks-sidecar._tcp.local.";
    static final int MAX_RESULTS=16;
    private volatile boolean closed;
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
                // All library creation/list/close calls stay on the scan worker.
                try(JmDNS dns=JmDNS.create(local,"ks-sidecar-discovery")){
                    if(closed)break;
                    ServiceInfo[] services=dns.list(TYPE,4000);
                    for(ServiceInfo service:services){
                        if(closed)break;
                        Map<String,String> txt=new HashMap<>();
                        for(String key:Arrays.asList("product","board","protocol","width","height"))txt.put(key,service.getPropertyString(key));
                        for(Inet4Address address:service.getInet4Addresses()){
                            String ip=address.getHostAddress();
                            if(found.size()<MAX_RESULTS&&compatible(service.getPort(),txt,ip))found.add(ip);
                        }
                    }
                }
            }
        }
        return new ArrayList<>(found);
    }
    @Override public void close(){closed=true;}
}
