// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

import java.util.*;
import java.util.function.LongSupplier;
import me.jxl.kiosk.plugins.PluginHost;

/** Recover state reads only; never replay device commands. */
final class SidecarStateSubscription implements AutoCloseable {
    private final PluginHost host;
    private final SidecarStates states;
    private final LongSupplier clock;
    private final String prefix=UUID.randomUUID().toString().replace("-", "");
    private String key="";
    private long sequence, deadline, retryAt, delay=2000;
    private boolean closed, snapshot;
    SidecarStateSubscription(PluginHost host, SidecarStates states, LongSupplier clock) {
        this.host=host;this.states=states;this.clock=clock;
    }
    synchronized void tick() {
        if(closed||states.entities().isEmpty())return;
        long now=clock.getAsLong();
        if(!key.isEmpty()&&!snapshot&&now>=deadline)fail();
        if(key.isEmpty()&&now>=retryAt)subscribe();
    }
    private void subscribe() {
        final String attempt="sidecar_"+prefix+"_"+(++sequence);
        key=attempt;snapshot=false;deadline=clock.getAsLong()+15000;
        status(false);
        Map<String,Object> message=new HashMap<>();
        message.put("type","subscribe_entities");
        message.put("entity_ids",new ArrayList<>(states.entities()));
        try {
            host.haSubscribe(attempt,message,(ok,data,error)->{
                synchronized(SidecarStateSubscription.this) {
                    if(!closed&&attempt.equals(key)&&!ok)fail();
                }
            });
        } catch(RuntimeException failure) { if(attempt.equals(key))fail(); }
    }
    synchronized boolean event(String event,Map<String,Object> payload) {
        if(closed||key.isEmpty()||!event.equals("ks.ha.subscription."+key))return false;
        String type=String.valueOf(payload.get("type"));
        if("event".equals(type)) {
            Object data=payload.get("event");
            boolean full=data instanceof Map&&((Map<?,?>)data).get("a") instanceof Map;
            // Deltas cannot establish a complete state after a lost connection.
            if(snapshot||full){states.envelope(payload);snapshot=true;delay=2000;status(true);}
        } else if("disconnected".equals(type)) {
            states.envelope(payload);snapshot=false;deadline=clock.getAsLong()+15000;status(false);
        } else if("resubscribed".equals(type)) {
            // The host may deliver the initial snapshot before this acknowledgement.
            if(!snapshot)deadline=clock.getAsLong()+15000;
        } else {fail();}
        return true;
    }
    private void status(boolean ready) {
        try { host.publishStatusTile("sidecar_states","Sidecar room data",ready?"on":"warn",
            ready?states.size()+" configured entities received":"Reconnecting room data");
        } catch(UnsupportedOperationException unavailable) { /* Optional SDK status surface. */ }
    }
    private void fail() {
        String old=key;key="";snapshot=false;
        states.envelope(Collections.<String,Object>singletonMap("type","disconnected"));
        retryAt=clock.getAsLong()+delay;delay=Math.min(30000,delay*2);
        if(!old.isEmpty())try{host.haUnsubscribe(old);}catch(RuntimeException ignored){}
        status(false);
    }
    @Override public synchronized void close() {
        closed=true;String old=key;key="";
        if(!old.isEmpty())try{host.haUnsubscribe(old);}catch(RuntimeException ignored){}
    }
}
