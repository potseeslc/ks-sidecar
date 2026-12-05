// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;
import java.net.*;
import java.util.*;
import org.xbill.DNS.*;
import org.xbill.DNS.Record;
import static us.colterw.kiosk.companion.PluginTest.*;
final class DiscoveryRecordsTest {
    static final Name INSTANCE=Name.fromConstantString("test._ks-sidecar._tcp.local.");
    static final Name HOST=Name.fromConstantString("test.local.");
    static Message response(int id){Message m=new Message(id);m.getHeader().setFlag(Flags.QR);return m;}
    static TXTRecord txt(String protocol){return new TXTRecord(INSTANCE,DClass.IN,120,Arrays.asList("product=ks-sidecar","board=guition-esp32-s3-4848s040","protocol="+protocol,"width=480","height=480"));}
    static byte[] complete(int id,int port,String ip,String protocol)throws Exception{
        Message m=response(id);
        m.addRecord(new PTRRecord(DiscoveryRecords.TYPE,DClass.IN,120,INSTANCE),Section.ANSWER);
        m.addRecord(new SRVRecord(INSTANCE,DClass.IN,120,0,0,port,HOST),Section.ADDITIONAL);
        m.addRecord(txt(protocol),Section.ADDITIONAL);
        m.addRecord(new ARecord(HOST,DClass.IN,120,InetAddress.getByName(ip)),Section.ADDITIONAL);
        return m.toWire();
    }
    static void run()throws Exception{
        Message query=new Message(DiscoveryRecords.query(42));check(query.getHeader().getID()==42&&!query.getHeader().getFlag(Flags.QR),"legacy query header");
        check(query.getQuestion().getType()==Type.PTR&&query.getQuestion().getName().equals(DiscoveryRecords.TYPE),"only expected service queried");
        DiscoveryRecords records=new DiscoveryRecords();records.accept(complete(42,8443,"192.168.1.2","1"),42);
        check(records.results().equals(Arrays.asList("192.168.1.2")),"complete compressed DNS-SD response");
        for(byte[] bytes:Arrays.asList(complete(43,8443,"192.168.1.2","1"),complete(42,443,"192.168.1.2","1"),complete(42,8443,"8.8.8.8","1"),complete(42,8443,"192.168.1.2","2"),new byte[9001],new byte[]{0,1,2})){
            DiscoveryRecords bad=new DiscoveryRecords();bad.accept(bytes,42);check(bad.results().isEmpty(),"invalid/unsupported result discarded");
        }
        Message incomplete=response(42);incomplete.addRecord(new PTRRecord(DiscoveryRecords.TYPE,DClass.IN,120,INSTANCE),Section.ANSWER);
        DiscoveryRecords split=new DiscoveryRecords();split.accept(incomplete.toWire(),42);check(split.results().isEmpty(),"PTR alone not enough");
        incomplete=response(42);incomplete.addRecord(new SRVRecord(INSTANCE,DClass.IN,120,0,0,8443,HOST),Section.ADDITIONAL);incomplete.addRecord(txt("1"),Section.ADDITIONAL);incomplete.addRecord(new ARecord(HOST,DClass.IN,120,InetAddress.getByName("192.168.1.2")),Section.ADDITIONAL);
        split.accept(incomplete.toWire(),42);check(split.results().size()==1,"records link across packets");
        Message truncated=new Message(complete(42,8443,"192.168.1.2","1"));truncated.getHeader().setFlag(Flags.TC);DiscoveryRecords bad=new DiscoveryRecords();bad.accept(truncated.toWire(),42);check(bad.results().isEmpty(),"truncated response not accepted");
        // Parser must tolerate malformed compression pointers and repeated garbage.
        byte[] broken=complete(42,8443,"192.168.1.2","1");for(int n=12;n<broken.length;n++){bad.accept(Arrays.copyOf(broken,n),42);}
        PanelDiscovery stopped=new PanelDiscovery();stopped.close();check(stopped.scan().isEmpty(),"closed scanner creates no network session");
    }
}
