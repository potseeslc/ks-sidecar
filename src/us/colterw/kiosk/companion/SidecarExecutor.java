// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

import me.jxl.kiosk.plugins.PluginHost;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** One targeted fresh snapshot per tap. No retry after a service submission. */
final class SidecarExecutor {
    private final PluginHost host;
    private String subscription="";
    private long generation;
    private BooleanSupplier valid=()->false;
    private Consumer<String> result=status->{};
    private SidecarIntent intent;
    private SidecarMenu menu;
    private String entity,player;
    SidecarExecutor(PluginHost host){this.host=host;}
    synchronized void begin(SidecarIntent intent,SidecarMenu menu,BooleanSupplier valid,Consumer<String> result){
        begin(intent,menu,"",valid,result);
    }
    synchronized void begin(SidecarIntent intent,SidecarMenu menu,String player,BooleanSupplier valid,Consumer<String> result){
        cancel();this.player=player;this.valid=valid;this.result=result;this.intent=intent;this.menu=menu;
        entity=SidecarActions.entityFor(menu,intent.tile,player);
        if(entity==null||!valid.getAsBoolean()){result.accept("unavailable");return;}
        final long epoch=generation;
        subscription="sidecar_tap_"+UUID.randomUUID().toString().replace("-","");
        Map<String,Object> request=new HashMap<>();request.put("type","subscribe_entities");
        request.put("entity_ids",Collections.singletonList(entity));
        try{host.haSubscribe(subscription,request,(ok,data,error)->{
            synchronized(SidecarExecutor.this){if(epoch==generation&&!ok)fail("unavailable");}
        });}catch(RuntimeException error){fail("unavailable");}
    }
    synchronized void tick(){if(!subscription.isEmpty()&&!valid.getAsBoolean())fail("unavailable");}
    synchronized boolean event(String event,Map<String,Object> payload){
        if(subscription.isEmpty()||!event.equals("ks.ha.subscription."+subscription))return false;
        if(!valid.getAsBoolean()||!"event".equals(payload.get("type"))){fail("unavailable");return true;}
        Map<?,?> state=map(map(map(payload.get("event")).get("a")).get(entity));
        // Only the subscription's initial full snapshot can authorize this tap.
        if(!(state.get("s") instanceof String)){fail("unavailable");return true;}
        if("brightness".equals(intent.action)&&(!entity.startsWith("light.")||!SidecarActions.dimmable(map(state.get("a")).get("supported_color_modes")))){
            fail("unavailable");return true;
        }
        Object bits=map(state.get("a")).get("supported_features");
        long features=bits instanceof Number?((Number)bits).longValue():0;
        Map<String,Object> call;
        try{call=new SidecarActions(menu,intent.session,intent.revision,player).accept(intent.session,intent.revision,
            intent.sequence,intent.tile,intent.action,intent.value,(String)state.get("s"),features,false);
        }catch(RuntimeException invalid){fail("unavailable");return true;}
        Consumer<String> completion=result;BooleanSupplier lease=valid;
        endSubscription();final long epoch=generation;
        if(!lease.getAsBoolean()){completion.accept("unavailable");return true;}
        try{host.haCall(call,(ok,data,error)->{
            synchronized(SidecarExecutor.this){if(epoch==generation)completion.accept(ok?"accepted":"failed");}
        });}catch(RuntimeException error){completion.accept("failed");}
        return true;
    }
    private static Map<?,?> map(Object value){return value instanceof Map?(Map<?,?>)value:Collections.emptyMap();}
    private void endSubscription(){String old=subscription;subscription="";if(!old.isEmpty())try{host.haUnsubscribe(old);}catch(RuntimeException ignored){}}
    private void fail(String status){Consumer<String> completion=result;cancel();completion.accept(status);}
    synchronized void cancel(){generation++;endSubscription();valid=()->false;result=status->{};intent=null;menu=null;entity=null;player=null;}
}
