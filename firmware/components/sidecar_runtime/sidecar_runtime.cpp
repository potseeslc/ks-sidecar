// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#include "sidecar_runtime.h"
#include "cJSON.h"
#include <cstring>
#include <memory>
#include "esp_heap_caps.h"
#include "esp_timer.h"
#include "mbedtls/sha256.h"
namespace esphome::sidecar_runtime {
static uint64_t now_ms(){return static_cast<uint64_t>(esp_timer_get_time()/1000);}
void SidecarRuntime::setup(){
  clock_preference_=global_preferences->make_preference<StoredClock>(0x4b534332UL,true);
  StoredClock saved;
  if(clock_preference_.load(&saved)&&saved.version==1)clock_.configure(saved.config);
  menu_preference_=global_preferences->make_preference<sidecar::StoredMenu>(0x4b534333UL,true);
  auto layout=std::make_unique<sidecar::StoredMenu>();
  if(menu_preference_.load(layout.get()))layout->decode(cached_pages_);
}
bool SidecarRuntime::save_menu_(const std::vector<sidecar::Page> &pages){
  auto next=std::make_unique<sidecar::StoredMenu>();
  if(!next->encode(pages))return false;
  auto previous=std::make_unique<sidecar::StoredMenu>();
  if(menu_preference_.load(previous.get())&&next->same(*previous))return true;
  return menu_preference_.save(next.get())&&global_preferences->sync();
}
bool SidecarRuntime::forget_menu(){
  if(!save_menu_({}))return false;
  cached_pages_.clear();menu_.reset();display_->set_pages({});return true;
}
std::string SidecarRuntime::clock_text(uint64_t fallback)const{return clock_.text(fallback,now_ms());}
unsigned SidecarRuntime::backlight_percent(uint64_t fallback)const{return clock_.brightness(fallback,now_ms());}
SidecarRuntime::~SidecarRuntime(){if(artwork_pixels_)heap_caps_free(artwork_pixels_);}
void SidecarRuntime::clear_artwork_(){artwork_.reset();expected_art_.clear();if(display_)display_->clear_artwork();}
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
  const auto tick=now_ms();
  if(last_loop_ms_&&tick>=last_loop_ms_)max_loop_gap_ms_=std::max(max_loop_gap_ms_,tick-last_loop_ms_);
  last_loop_ms_=tick;
  if(restore_menu_&&display_->set_pages(cached_pages_)){restore_menu_=false;display_->set_connected(false);}
  const auto active=server_->active_connection();
  if(active!=generation_){layout_applied_=false;if(active)++connections_;diagnostics_requested_=false;generation_=active;ready_=false;config_ack_requested_=false;reply_sequence_=0;guard_.reset();menu_.reset();session_.clear();pending_sequence_=9007199254740992ULL;display_->set_connected(false);clear_artwork_();}
  if(artwork_.expired(now_ms()))artwork_.reset();
  if(!active)return;
  std::string tile,action;std::optional<double> value;
  if(ready_&&display_->take_tap(tile,action,value)){
    bool allowed=tile=="music"&&display_->allow_media_action(action,value);
    for(const auto &page:menu_.pages())for(const auto &item:page.tiles)if(item.id==tile&&item.available){
      allowed=(item.kind=="toggle"&&((!value&&(action=="on"||action=="off"))||(action=="brightness"&&item.can_brightness&&value&&std::isfinite(*value)&&*value>=0&&*value<=100)))||(item.kind=="action"&&action=="activate");
    }
    const std::string extra=value?",\"value\":"+std::to_string(*value):"";
    pending_sequence_=reply_sequence_;
    if(!allowed||!reply_("intent",session_,",\"revision\":"+std::to_string(menu_.revision())+",\"tile\":\""+tile+"\",\"action\":\""+action+"\""+extra)){
      display_->action_result("unavailable");pending_sequence_=9007199254740992ULL;
    }
  }
  uint64_t incoming;std::string message;
  // One bounded message per main-loop pass; network thread never touches LVGL.
  if(!server_->take_frame(incoming,message))return;
  if(incoming!=generation_||!server_->current_connection(incoming))return;
  const bool accepted=dispatch_(message);
  if(accepted)last_valid_frame_ms_=now_ms();
  if(!accepted){
    ++rejected_frames_;
    server_->reject_connection(incoming);ready_=false;guard_.reset();display_->set_connected(false);clear_artwork_();
  }
  // A simultaneous network close invalidates even a successfully parsed frame.
  if(!server_->current_connection(incoming)){ready_=false;display_->set_connected(false);clear_artwork_();}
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
    config_ack_requested_=false;diagnostics_requested_=false;
    if(const auto *capabilities=field(root.get(),"capabilities")){
      if(!cJSON_IsArray(capabilities)||cJSON_GetArraySize(capabilities)>16)return false;
      std::set<std::string> seen;
      for(const auto *cap=capabilities->child;cap;cap=cap->next){
        if(!cJSON_IsString(cap)||!cap->valuestring)return false;
        const std::string value=cap->valuestring;
        if(value.empty()||value.size()>32||!seen.insert(value).second)return false;
        if(value=="config_ack")config_ack_requested_=true;
        if(value=="diagnostics")diagnostics_requested_=true;
      }
    }
    if(!artwork_pixels_&&display_->artwork_available())
      artwork_pixels_=static_cast<uint8_t*>(heap_caps_malloc(sidecar::ArtworkTransfer::BYTES,MALLOC_CAP_SPIRAM|MALLOC_CAP_8BIT));
    artwork_supported_=artwork_pixels_&&display_->artwork_available();
    const std::string art_cap=artwork_supported_?",\"art_rgb565\"":"";
    if(!reply_("hello",session,",\"protocol\":1,\"width\":480,\"height\":480,\"capabilities\":[\"voice\",\"music_text\",\"menus\",\"states\",\"levels\",\"music_controls\",\"config_ack\",\"clock\""+art_cap+"]"))return false;
    session_=session;ready_=true;display_->set_connected(true);return true;
  }
  if(!guard_.accept(session,sequence))return false;
  if(type=="clock"){
    double epoch,day,night,start,end;bool format24,enabled;
    const auto *offset=field(root.get(),"utc_offset");
    if(!number(root.get(),"epoch",epoch)||!sidecar::ClockPolicy::valid_epoch(static_cast<uint64_t>(epoch))||
       !cJSON_IsNumber(offset)||!std::isfinite(offset->valuedouble)||offset->valuedouble!=std::floor(offset->valuedouble)||offset->valuedouble < -50400||offset->valuedouble>50400||
       !number(root.get(),"brightness",day)||day<1||day>100||!number(root.get(),"night_brightness",night)||night<1||night>100||
       !number(root.get(),"night_start",start)||start>=1440||!number(root.get(),"night_end",end)||end>=1440||
       !boolean(root.get(),"format_24h",format24)||!boolean(root.get(),"night_enabled",enabled))return false;
    StoredClock saved;saved.config.offset=static_cast<int32_t>(offset->valuedouble);saved.config.format24=format24;
    saved.config.dayBrightness=day;saved.config.nightBrightness=night;saved.config.nightEnabled=enabled;saved.config.start=start;saved.config.end=end;
    if(!(clock_.config()==saved.config)&&(!clock_preference_.save(&saved)||!global_preferences->sync()))return false;
    return clock_.update(static_cast<uint64_t>(epoch),saved.config,now_ms());
  }
  if(type=="heartbeat"){
    if(!diagnostics_requested_)return reply_("heartbeat",session);
    // Numerical, boot-local counters only. Never include credentials or voice text.
    const auto internal=MALLOC_CAP_INTERNAL|MALLOC_CAP_8BIT;
    const auto external=MALLOC_CAP_SPIRAM|MALLOC_CAP_8BIT;
    return reply_("heartbeat",session,",\"diagnostics\":{\"uptime_ms\":"+std::to_string(now_ms())+
      ",\"internal_free\":"+std::to_string(heap_caps_get_free_size(internal))+
      ",\"internal_min\":"+std::to_string(heap_caps_get_minimum_free_size(internal))+
      ",\"internal_largest\":"+std::to_string(heap_caps_get_largest_free_block(internal))+
      ",\"psram_free\":"+std::to_string(heap_caps_get_free_size(external))+
      ",\"psram_largest\":"+std::to_string(heap_caps_get_largest_free_block(external))+
      ",\"max_loop_gap_ms\":"+std::to_string(max_loop_gap_ms_)+
      ",\"connections\":"+std::to_string(connections_)+
      ",\"rejected_frames\":"+std::to_string(rejected_frames_)+"}");
  }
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
    if(!save_menu_(menu_.pages()))return false;
    cached_pages_=menu_.pages();
    if(!display_->set_pages(menu_.pages()))return false;
    layout_applied_=!config_ack_requested_||reply_("config_ack",session,",\"revision\":"+std::to_string(menu_.revision()));
    return layout_applied_;
  }
  if(type=="state"){
    double revision;const auto *tiles=field(root.get(),"tiles");
    if(!number(root.get(),"revision",revision)||!cJSON_IsArray(tiles)||cJSON_GetArraySize(tiles)>18)return false;
    std::vector<sidecar::TileState> parsed;
    for(const auto *tile=tiles->child;tile;tile=tile->next){
      sidecar::TileState item;
      if(!cJSON_IsObject(tile)||!text(tile,"id",8,item.id)||!text(tile,"value",32,item.value)||
         !boolean(tile,"available",item.available)||!boolean(tile,"active",item.active))return false;
      if(field(tile,"can_brightness")){
        if(!boolean(tile,"can_brightness",item.can_brightness))return false;
        const auto *brightness=field(tile,"brightness");
        if(!cJSON_IsNumber(brightness)||!std::isfinite(brightness->valuedouble)||brightness->valuedouble<0||brightness->valuedouble>100)return false;
        item.brightness=brightness->valuedouble;
      }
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
    std::string title,artist,id;bool playing;
    if(!text(root.get(),"title",128,title)||!text(root.get(),"artist",128,artist)||!boolean(root.get(),"playing",playing))return false;
    if(field(root.get(),"art_id")&&(!text(root.get(),"art_id",64,id)||(!id.empty()&&!sidecar::ArtworkTransfer::valid_id(id))))return false;
    sidecar::MediaControls controls;controls.active=controls.playing=playing;
    // Older hosts omit controls. Such a host remains display-only.
    if(field(root.get(),"active")){
      if(!boolean(root.get(),"active",controls.active)||!boolean(root.get(),"available",controls.available)||
         !boolean(root.get(),"can_play",controls.play)||!boolean(root.get(),"can_pause",controls.pause)||
         !boolean(root.get(),"can_previous",controls.previous)||!boolean(root.get(),"can_next",controls.next)||
         !boolean(root.get(),"can_volume",controls.volume))return false;
      const auto *volume=field(root.get(),"volume");
      if(!cJSON_IsNumber(volume)||!std::isfinite(volume->valuedouble)||volume->valuedouble<0||volume->valuedouble>1)return false;
      controls.volume_level=volume->valuedouble;
    }
    if(!controls.active)id.clear();
    if(id!=expected_art_){clear_artwork_();expected_art_=id;}
    if(!display_->set_music(title,artist,playing))return false;
    display_->set_media_controls(controls);return true;
  }
  if(type=="art_begin"){
    std::string id,format;double width,height;
    if(!artwork_supported_||!text(root.get(),"id",64,id)||id!=expected_art_||
       !text(root.get(),"format",16,format)||format!="rgb565le"||
       !number(root.get(),"width",width)||!number(root.get(),"height",height)||width!=240||height!=240)return false;
    return artwork_.begin(id,artwork_pixels_,sidecar::ArtworkTransfer::BYTES,now_ms());
  }
  if(type=="art_chunk"){
    std::string id,data;double offset;
    if(!artwork_supported_||!text(root.get(),"id",64,id)||id!=expected_art_||
       !number(root.get(),"offset",offset)||offset>sidecar::ArtworkTransfer::BYTES||
       !text(root.get(),"data",sidecar::ArtworkTransfer::CHUNK*2,data))return false;
    return artwork_.append(id,static_cast<size_t>(offset),data,now_ms());
  }
  if(type=="art_end"){
    std::string id;
    if(!artwork_supported_||!text(root.get(),"id",64,id)||id!=expected_art_||id!=artwork_.id()||!artwork_.complete(now_ms()))return false;
    unsigned char digest[32];
    if(mbedtls_sha256(artwork_pixels_,sidecar::ArtworkTransfer::BYTES,digest,0)!=0)return false;
    static const char hex[]="0123456789abcdef";std::string actual;actual.reserve(64);
    for(auto b:digest){actual+=hex[b>>4];actual+=hex[b&15];}
    if(actual!=id)return false;
    const bool shown=display_->set_artwork(artwork_pixels_,sidecar::ArtworkTransfer::BYTES);
    artwork_.reset();return shown;
  }
  // Unknown frame types are rejected instead of being silently accepted.
  return false;
}
}
