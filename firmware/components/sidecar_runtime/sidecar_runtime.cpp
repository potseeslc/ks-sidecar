// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#include "sidecar_runtime.h"
#include "cJSON.h"
#include <cstring>
#include <memory>
namespace esphome::sidecar_runtime {
static const cJSON *field(const cJSON *object,const char *name){return cJSON_GetObjectItemCaseSensitive(object,name);}
static bool text(const cJSON *object,const char *name,size_t limit,std::string &out){
  const auto *item=field(object,name);
  if(!cJSON_IsString(item)||!item->valuestring)return false;
  out=item->valuestring;return sidecar::utf8_text(out,limit);
}
static bool boolean(const cJSON *object,const char *name,bool &out){
  const auto *item=field(object,name);if(!cJSON_IsBool(item))return false;
  out=cJSON_IsTrue(item);return true;
}
static bool number(const cJSON *object,const char *name,double &out){
  const auto *item=field(object,name);if(!cJSON_IsNumber(item))return false;
  out=item->valuedouble;return sidecar::safe_integer(out);
}
static bool unique_keys(const cJSON *object){
  // json_budget bounds the complete tree to prevent quadratic unbounded input.
  for(const auto *a=object->child;a;a=a->next){
    if(cJSON_IsObject(object)){
      if(!a->string)return false;
      for(const auto *b=a->next;b;b=b->next)if(b->string&&std::strcmp(a->string,b->string)==0)return false;
    }
    if((cJSON_IsObject(a)||cJSON_IsArray(a))&&!unique_keys(a))return false;
  }
  return true;
}
void SidecarRuntime::loop(){
  const auto active=server_->active_connection();
  if(active!=generation_){generation_=active;ready_=false;reply_sequence_=0;guard_.reset();menu_.reset();session_.clear();pending_sequence_=9007199254740992ULL;display_->set_connected(false);}
  if(!active)return;
  std::string tile,action;
  if(ready_&&display_->take_tap(tile,action)){
    bool allowed=false;
    for(const auto &page:menu_.pages())for(const auto &item:page.tiles)if(item.id==tile&&item.available){
      allowed=(item.kind=="toggle"&&(action=="on"||action=="off"))||(item.kind=="action"&&action=="activate");
    }
    pending_sequence_=reply_sequence_;
    if(!allowed||!reply_("intent",session_,",\"revision\":"+std::to_string(menu_.revision())+",\"tile\":\""+tile+"\",\"action\":\""+action+"\"")){
      display_->action_result("unavailable");pending_sequence_=9007199254740992ULL;
    }
  }
  uint64_t incoming;std::string message;
  // One bounded message per main-loop pass; network thread never touches LVGL.
  if(!server_->take_frame(incoming,message))return;
  if(incoming!=generation_||!server_->current_connection(incoming))return;
  if(!dispatch_(message)){
    server_->reject_connection(incoming);ready_=false;guard_.reset();display_->set_connected(false);
  }
  // A simultaneous network close invalidates even a successfully parsed frame.
  if(!server_->current_connection(incoming)){ready_=false;display_->set_connected(false);}
}
bool SidecarRuntime::reply_(const std::string &type,const std::string &session,const std::string &extra){
  if(reply_sequence_>9007199254740991ULL)return false;
  // type/extra are code constants; session has already passed strict hex validation.
  std::string message="{\"type\":\""+type+"\",\"session\":\""+session+
    "\",\"sequence\":"+std::to_string(reply_sequence_++)+extra+"}";
  return server_->send_text(generation_,message);
}
bool SidecarRuntime::dispatch_(const std::string &message){
  if(!sidecar::json_budget(message))return false;
  std::unique_ptr<cJSON,decltype(&cJSON_Delete)> root(cJSON_ParseWithLengthOpts(message.c_str(),message.size()+1,nullptr,true),cJSON_Delete);
  if(!root||!cJSON_IsObject(root.get())||!unique_keys(root.get()))return false;
  std::string type,session;double sequence;
  if(!text(root.get(),"type",16,type)||!text(root.get(),"session",32,session)||!number(root.get(),"sequence",sequence))return false;
  if(type=="hello"){
    double protocol;
    if(!number(root.get(),"protocol",protocol)||!guard_.hello(session,protocol,sequence))return false;
    if(!reply_("hello",session,",\"protocol\":1,\"width\":480,\"height\":480,\"capabilities\":[\"voice\",\"music_text\",\"menus\",\"states\",\"levels\"]"))return false;
    session_=session;ready_=true;display_->set_connected(true);return true;
  }
  if(!guard_.accept(session,sequence))return false;
  if(type=="heartbeat")return reply_("heartbeat",session);
  if(type=="result"){
    double intent;std::string status;
    if(!number(root.get(),"intent_sequence",intent)||!text(root.get(),"status",16,status)||
       (status!="accepted"&&status!="failed"&&status!="unavailable"))return false;
    if(static_cast<uint64_t>(intent)==pending_sequence_){display_->action_result(status);pending_sequence_=9007199254740992ULL;}
    return true;
  }
  if(type=="config"){
    pending_sequence_=9007199254740992ULL;
    double revision;const auto *pages=field(root.get(),"pages");
    if(message.size()>16384||!number(root.get(),"revision",revision)||!cJSON_IsArray(pages)||cJSON_GetArraySize(pages)>3)return false;
    std::vector<sidecar::Page> parsed;
    for(const auto *page=pages->child;page;page=page->next){
      sidecar::Page entry;const auto *tiles=field(page,"tiles");
      if(!cJSON_IsObject(page)||!text(page,"id",8,entry.id)||!text(page,"title",32,entry.title)||!cJSON_IsArray(tiles)||cJSON_GetArraySize(tiles)>6)return false;
      for(const auto *tile=tiles->child;tile;tile=tile->next){
        sidecar::Tile item;
        if(!cJSON_IsObject(tile)||!text(tile,"id",8,item.id)||!text(tile,"label",32,item.label)||!text(tile,"kind",16,item.kind))return false;
        entry.tiles.push_back(std::move(item));
      }
      parsed.push_back(std::move(entry));
    }
    if(!menu_.replace(static_cast<uint64_t>(revision),parsed))return false;
    return display_->set_pages(menu_.pages());
  }
  if(type=="state"){
    double revision;const auto *tiles=field(root.get(),"tiles");
    if(!number(root.get(),"revision",revision)||!cJSON_IsArray(tiles)||cJSON_GetArraySize(tiles)>18)return false;
    std::vector<sidecar::TileState> parsed;
    for(const auto *tile=tiles->child;tile;tile=tile->next){
      sidecar::TileState item;
      if(!cJSON_IsObject(tile)||!text(tile,"id",8,item.id)||!text(tile,"value",32,item.value)||
         !boolean(tile,"available",item.available)||!boolean(tile,"active",item.active))return false;
      parsed.push_back(std::move(item));
    }
    if(!menu_.apply(static_cast<uint64_t>(revision),parsed))return false;
    for(const auto &state:parsed)if(!display_->set_state(state))return false;
    return true;
  }
  if(type=="voice"){
    std::string turn,speaker,command,answer;bool active;
    if(!text(root.get(),"turn",128,turn)||turn.empty()||turn.size()>128||!text(root.get(),"speaker",32,speaker)||
       !text(root.get(),"command",512,command)||!text(root.get(),"answer",4000,answer)||
       !boolean(root.get(),"active",active))return false;
    // Dismissed turns are valid updates that intentionally don't become visible.
    display_->set_voice(turn,speaker,command,answer,active);return true;
  }
  if(type=="level"){
    std::string turn;const auto *value=field(root.get(),"value");
    if(!text(root.get(),"turn",128,turn)||turn.empty()||turn.size()>128||!cJSON_IsNumber(value)||
       !std::isfinite(value->valuedouble)||value->valuedouble<0||value->valuedouble>1)return false;
    display_->set_level(turn,value->valuedouble);return true;
  }
  if(type=="music"){
    std::string title,artist;bool playing;
    if(!text(root.get(),"title",128,title)||!text(root.get(),"artist",128,artist)||!boolean(root.get(),"playing",playing))return false;
    return display_->set_music(title,artist,playing);
  }
  // Config/state/artwork/intent support must land before advertising capabilities.
  return false;
}
}
