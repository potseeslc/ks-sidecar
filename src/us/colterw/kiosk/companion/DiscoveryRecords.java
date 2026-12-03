// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import java.io.IOException;
import java.util.*;
import org.xbill.DNS.*;
import org.xbill.DNS.Record;

/** Small per-scan DNS-SD cache. Library codec handles DNS compression and validation. */
final class DiscoveryRecords {
    static final Name TYPE=Name.fromConstantString(PanelDiscovery.TYPE);
    private final Set<Name> instances=new LinkedHashSet<>();
    private final Map<Name,SRVRecord> servers=new HashMap<>();
    private final Map<Name,Map<String,String>> properties=new HashMap<>();
    private final Map<Name,String> addresses=new HashMap<>();
    private static final int LIMIT=32;
    static byte[] query(int id){
        Message message=new Message(id);
        message.addRecord(Record.newRecord(TYPE,Type.PTR,DClass.IN),Section.QUESTION);
        return message.toWire();
    }
    void accept(byte[] wire,int id){
        if(wire.length>9000||wire.length<12)return;
        try{
            Message m=new Message(wire);Header h=m.getHeader();
            if(h.getID()!=id||!h.getFlag(Flags.QR)||h.getFlag(Flags.TC)||h.getOpcode()!=Opcode.QUERY||h.getRcode()!=Rcode.NOERROR)return;
            if(h.getCount(Section.ANSWER)+h.getCount(Section.AUTHORITY)+h.getCount(Section.ADDITIONAL)>64)return;
            for(int section: new int[]{Section.ANSWER,Section.ADDITIONAL})for(Record r:m.getSection(section)){
                if((r.getDClass()&0x7fff)!=DClass.IN||r.getTTL()==0)continue;
                Name name=r.getName();
                if(r instanceof PTRRecord&&name.equals(TYPE)){
                    Name target=((PTRRecord)r).getTarget();
                    if(target.subdomain(TYPE)&&target.labels()==TYPE.labels()+1&&instances.size()<LIMIT)instances.add(target);
                }else if(r instanceof SRVRecord&&servers.size()<LIMIT)servers.put(name,(SRVRecord)r);
                else if(r instanceof TXTRecord&&properties.size()<LIMIT){
                    Map<String,String> txt=new HashMap<>();boolean duplicate=false;
                    for(String value:((TXTRecord)r).getStrings()){
                        int split=value.indexOf('=');if(split<1)continue;
                        String key=value.substring(0,split);
                        if(Arrays.asList("product","board","protocol","width","height").contains(key)&&txt.put(key,value.substring(split+1))!=null)duplicate=true;
                    }
                    if(!duplicate)properties.put(name,txt);
                }else if(r instanceof ARecord&&addresses.size()<LIMIT)addresses.put(name,((ARecord)r).getAddress().getHostAddress());
            }
        }catch(IOException|IllegalArgumentException ignored){/* malformed LAN replies are not setup failures */}
    }
    List<String> results(){
        SortedSet<String> found=new TreeSet<>();
        for(Name name:instances){
            SRVRecord srv=servers.get(name);Map<String,String> txt=properties.get(name);
            if(srv==null||txt==null)continue;
            String address=addresses.get(srv.getTarget());
            if(found.size()<PanelDiscovery.MAX_RESULTS&&PanelDiscovery.compatible(srv.getPort(),txt,address))found.add(address);
        }
        return new ArrayList<>(found);
    }
}
