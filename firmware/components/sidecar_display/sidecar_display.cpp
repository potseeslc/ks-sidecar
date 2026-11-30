// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#include "sidecar_display.h"
#include "display_text.h"
#include "esp_timer.h"
#include "esp_heap_caps.h"
#include <cstring>
#include "src/misc/cache/instance/lv_image_cache.h"
namespace esphome::sidecar_display {
static void set_display_text(lv_obj_t *label, const char *text) {
  const auto rendered = sidecar::display_text(text ? text : "");
  // lv_label_set_text copies the temporary string into LVGL-owned storage.
  lv_label_set_text(label, rendered.c_str());
}
static uint64_t now_ms(){return static_cast<uint64_t>(esp_timer_get_time()/1000);}
lv_obj_t *SidecarDisplay::page_(lv_obj_t *parent,uint32_t color){
  auto *obj=lv_obj_create(parent);lv_obj_set_size(obj,480,480);lv_obj_set_pos(obj,0,0);
  lv_obj_set_style_pad_all(obj,0,0);lv_obj_set_style_border_width(obj,0,0);
  lv_obj_set_style_radius(obj,0,0);lv_obj_set_style_bg_color(obj,lv_color_hex(color),0);
  lv_obj_clear_flag(obj,LV_OBJ_FLAG_SCROLLABLE);return obj;
}
lv_obj_t *SidecarDisplay::label_(lv_obj_t *parent,int x,int y,int width,const char *text){
  auto *obj=lv_label_create(parent);lv_obj_set_pos(obj,x,y);lv_obj_set_width(obj,width);
  lv_obj_set_style_text_font(obj,&lv_font_montserrat_20,0);
  lv_label_set_long_mode(obj,LV_LABEL_LONG_WRAP);set_display_text(obj,text);return obj;
}
void SidecarDisplay::setup(){
  root_=page_(lv_layer_top(),0x141319);lv_obj_add_flag(root_,LV_OBJ_FLAG_HIDDEN);
  menu_=page_(root_,0x141319);lv_obj_set_style_text_color(menu_,lv_color_hex(0xF5F3EF),0);
  heading_=label_(menu_,24,16,288,"Room controls");
  lv_obj_set_height(heading_,48);lv_label_set_long_mode(heading_,LV_LABEL_LONG_DOT);
  previous_=lv_btn_create(menu_);next_=lv_btn_create(menu_);
  for(auto *button:{previous_,next_}){
    lv_obj_set_size(button,56,48);lv_obj_set_pos(button,button==previous_?332:400,12);
    label_(button,5,2,30,button==previous_?"<":">");
    lv_obj_add_event_cb(button,navigate_,LV_EVENT_CLICKED,this);
  }
  for(size_t i=0;i<6;i++){
    auto *button=lv_btn_create(menu_);buttons_[i]=button;
    lv_obj_set_pos(button,24+(i%2)*222,72+(i/2)*128);lv_obj_set_size(button,210,112);
    lv_obj_set_style_radius(button,20,0);lv_obj_set_style_pad_all(button,0,0);
    lv_obj_set_style_bg_color(button,lv_color_hex(0x292530),0);
    labels_[i]=label_(button,16,12,178,"");values_[i]=label_(button,16,72,178,"Unavailable");
    lv_obj_set_height(labels_[i],48);lv_label_set_long_mode(labels_[i],LV_LABEL_LONG_DOT);
    lv_obj_set_height(values_[i],28);lv_label_set_long_mode(values_[i],LV_LABEL_LONG_DOT);
    lv_obj_add_event_cb(button,tap_,LV_EVENT_CLICKED,this);
    lv_obj_add_event_cb(button,long_press_,LV_EVENT_LONG_PRESSED,this);
    lv_obj_add_state(button,LV_STATE_DISABLED);
  }
  detail_=page_(menu_,0x141319);lv_obj_add_flag(detail_,LV_OBJ_FLAG_HIDDEN);
  detail_title_=label_(detail_,24,24,360,"");lv_obj_set_height(detail_title_,72);lv_label_set_long_mode(detail_title_,LV_LABEL_LONG_DOT);
  detail_close_=lv_btn_create(detail_);lv_obj_set_pos(detail_close_,404,12);lv_obj_set_size(detail_close_,56,48);
  label_(detail_close_,0,0,32,"X");lv_obj_add_event_cb(detail_close_,detail_event_,LV_EVENT_CLICKED,this);
  label_(detail_,24,120,280,"Brightness");detail_value_=label_(detail_,330,120,120,"");
  detail_slider_=lv_slider_create(detail_);lv_obj_set_pos(detail_slider_,48,190);lv_obj_set_size(detail_slider_,384,16);
  lv_obj_set_ext_click_area(detail_slider_,16);lv_slider_set_range(detail_slider_,0,100);
  lv_obj_add_event_cb(detail_slider_,detail_event_,LV_EVENT_VALUE_CHANGED,this);
  lv_obj_add_event_cb(detail_slider_,detail_event_,LV_EVENT_RELEASED,this);
  detail_feedback_=label_(detail_,24,260,432,"");
  detail_toggle_=lv_btn_create(detail_);lv_obj_set_pos(detail_toggle_,144,330);lv_obj_set_size(detail_toggle_,192,64);
  detail_toggle_label_=label_(detail_toggle_,8,4,152,"Turn on");
  lv_obj_add_event_cb(detail_toggle_,detail_event_,LV_EVENT_CLICKED,this);
  music_=page_(root_,0x141319);lv_obj_set_style_text_color(music_,lv_color_hex(0xF5F3EF),0);
  static_assert(LV_COLOR_DEPTH==16,"Sidecar artwork requires RGB565");
  artwork_pixels_=static_cast<uint8_t*>(heap_caps_malloc(240*240*2,MALLOC_CAP_SPIRAM|MALLOC_CAP_8BIT));
  placeholder_=label_(music_,120,120,240,"No album art");
  cover_=lv_image_create(music_);lv_obj_set_pos(cover_,120,16);
  lv_obj_add_flag(cover_,LV_OBJ_FLAG_HIDDEN);
  artwork_descriptor_.header.magic=LV_IMAGE_HEADER_MAGIC;
  artwork_descriptor_.header.stride=240*2;
  artwork_descriptor_.header.cf=LV_COLOR_FORMAT_RGB565;
  artwork_descriptor_.header.w=240;artwork_descriptor_.header.h=240;
  artwork_descriptor_.data_size=240*240*2;artwork_descriptor_.data=artwork_pixels_;
  track_=label_(music_,24,264,432,"");artist_=label_(music_,24,316,432,"");
  lv_obj_set_height(track_,48);lv_label_set_long_mode(track_,LV_LABEL_LONG_DOT);
  lv_obj_set_height(artist_,28);lv_label_set_long_mode(artist_,LV_LABEL_LONG_DOT);
  media_previous_=lv_btn_create(music_);media_play_=lv_btn_create(music_);media_next_=lv_btn_create(music_);
  int column=0;
  for(auto *button:{media_previous_,media_play_,media_next_}){
    lv_obj_set_pos(button,118+column*86,352);lv_obj_set_size(button,72,48);lv_obj_set_style_pad_all(button,8,0);
    auto *label=label_(button,0,0,56,column==0?"<<":column==1?"Play":">>");
    if(column==1)play_label_=label;
    lv_obj_add_event_cb(button,media_tap_,LV_EVENT_CLICKED,this);++column;
  }
  media_volume_=lv_slider_create(music_);lv_obj_set_pos(media_volume_,90,420);lv_obj_set_size(media_volume_,300,12);
  lv_slider_set_range(media_volume_,0,100);lv_obj_add_event_cb(media_volume_,media_tap_,LV_EVENT_RELEASED,this);
  media_feedback_=label_(music_,24,448,432,"");render_media_();
  voice_=page_(root_,0xF5F3EF);lv_obj_set_style_text_color(voice_,lv_color_hex(0x333136),0);
  auto *scroll=lv_obj_create(voice_);lv_obj_set_pos(scroll,24,56);lv_obj_set_size(scroll,432,252);
  lv_obj_set_style_pad_all(scroll,0,0);lv_obj_set_style_border_width(scroll,0,0);
  lv_obj_set_style_bg_opa(scroll,LV_OPA_TRANSP,0);lv_obj_set_scroll_dir(scroll,LV_DIR_VER);
  answer_=label_(scroll,0,0,410,"");speaker_=label_(voice_,24,326,432,"");
  command_=label_(voice_,24,360,432,"");lv_obj_set_height(command_,72);
  lv_label_set_long_mode(command_,LV_LABEL_LONG_DOT);
  auto *close=lv_btn_create(voice_);lv_obj_set_pos(close,412,4);lv_obj_set_size(close,56,48);
  label_(close,8,2,30,"X");lv_obj_add_event_cb(close,dismiss_,LV_EVENT_CLICKED,this);
  const uint32_t colors[]={0x91B76D,0xDEAD52,0xA599D0,0x72BDD6};
  for(int i=0;i<4;i++){
    auto *bar=lv_obj_create(voice_);activity_bars_[i]=bar;lv_obj_set_pos(bar,40+i*100,454);lv_obj_set_size(bar,100,5);
    lv_obj_set_style_border_width(bar,0,0);lv_obj_set_style_radius(bar,0,0);
    lv_obj_set_style_bg_color(bar,lv_color_hex(colors[i]),0);
  }
}
void SidecarDisplay::dismiss_(lv_event_t *event){
  auto *self=static_cast<SidecarDisplay*>(lv_event_get_user_data(event));self->policy_.dismiss();
}
void SidecarDisplay::set_connected(bool connected){
  connected_=connected;policy_.connected(connected);
  if(!connected){
    pending_tile_.clear();tap_tile_.clear();feedback_tile_.clear();
    clear_artwork();
    level_.reset();level_turn_.clear();media_controls_={};tap_value_.reset();detail_id_.clear();
    if(root_)render_media_();
    for(auto &page:pages_)for(auto &tile:page.tiles){tile.available=tile.active=false;tile.value="Offline";}
    if(root_)render_page_();
  }
}
void SidecarDisplay::tap_(lv_event_t *event){
  auto *self=static_cast<SidecarDisplay*>(lv_event_get_user_data(event));
  if(!self->connected_||!self->pending_tile_.empty()||self->pages_.empty()||!self->detail_id_.empty())return;
  const auto &tiles=self->pages_[self->page_index_].tiles;
  for(size_t i=0;i<tiles.size();i++)if(lv_event_get_target(event)==self->buttons_[i]){
    const auto &tile=tiles[i];
    if(!tile.available||(tile.kind!="toggle"&&tile.kind!="action"))return;
    if(tile.can_brightness){self->detail_id_=tile.id;self->render_detail_();self->show_menu();return;}
    self->pending_tile_=self->tap_tile_=tile.id;
    self->tap_action_=tile.kind=="action"?"activate":tile.active?"off":"on";
    self->pending_at_=now_ms();self->feedback_tile_.clear();self->render_page_();self->show_menu();return;
  }
}
bool SidecarDisplay::take_tap(std::string &tile,std::string &action,std::optional<double> &value){
  if(!connected_||tap_tile_.empty())return false;
  tile=std::move(tap_tile_);tap_tile_.clear();action=std::move(tap_action_);value=tap_value_;tap_value_.reset();return true;
}
void SidecarDisplay::action_result(const std::string &status){
  if(pending_tile_.empty())return;
  feedback_tile_=pending_tile_;feedback_=status=="accepted"?"Sent":status=="failed"?"Failed":"Unavailable";
  pending_tile_.clear();tap_tile_.clear();feedback_until_=now_ms()+2000;
  if(root_){render_page_();render_media_();}
}
void SidecarDisplay::navigate_(lv_event_t *event){
  auto *self=static_cast<SidecarDisplay*>(lv_event_get_user_data(event));
  if(self->pages_.empty())return;
  if(lv_event_get_target(event)==self->previous_){
    self->page_index_=(self->page_index_+self->pages_.size()-1)%self->pages_.size();
  }else self->page_index_=(self->page_index_+1)%self->pages_.size();
  self->render_page_();self->show_menu();
}
void SidecarDisplay::render_page_(){
  if(pages_.empty()){
    set_display_text(heading_,"No room pages");
    for(auto *button:buttons_)lv_obj_add_flag(button,LV_OBJ_FLAG_HIDDEN);
  }else{
    const auto &page=pages_[page_index_];set_display_text(heading_,page.title.c_str());
    for(size_t i=0;i<6;i++){
      if(i>=page.tiles.size()){lv_obj_add_flag(buttons_[i],LV_OBJ_FLAG_HIDDEN);continue;}
      lv_obj_clear_flag(buttons_[i],LV_OBJ_FLAG_HIDDEN);
      const auto &tile=page.tiles[i];set_display_text(labels_[i],tile.label.c_str());
      set_display_text(values_[i],tile.id==pending_tile_?"Sending...":tile.id==feedback_tile_?feedback_.c_str():tile.value.c_str());
      if(connected_&&pending_tile_.empty()&&tile.available&&(tile.kind=="toggle"||tile.kind=="action"))lv_obj_clear_state(buttons_[i],LV_STATE_DISABLED);
      else lv_obj_add_state(buttons_[i],LV_STATE_DISABLED);
      lv_obj_set_style_bg_color(buttons_[i],lv_color_hex(tile.available&&tile.active?0xCB771C:0x292530),0);
    }
  }
  for(auto *button:{previous_,next_}){
    if(pages_.size()>1)lv_obj_clear_state(button,LV_STATE_DISABLED);
    else lv_obj_add_state(button,LV_STATE_DISABLED);
  }
  render_detail_();
}
bool SidecarDisplay::set_pages(const std::vector<sidecar::Page> &pages){
  // Cached labels may be restored offline; states and touch actions remain gated.
  if(!root_)return false;
  sidecar::MenuModel check;if(!check.replace(1,pages))return false;
  pending_tile_.clear();tap_tile_.clear();feedback_tile_.clear();
  detail_id_.clear();pages_=check.pages();page_index_=0;render_page_();
  if(!pages_.empty())show_menu();
  return true;
}
bool SidecarDisplay::set_state(const sidecar::TileState &state){
  if(!root_||!connected_||state.value.size()>128)return false;
  for(size_t p=0;p<pages_.size();p++)for(size_t t=0;t<pages_[p].tiles.size();t++){
    auto &tile=pages_[p].tiles[t];if(tile.id!=state.id)continue;
    tile.value=state.value;tile.available=state.available;tile.active=state.available&&state.active;
    tile.can_brightness=state.available&&state.can_brightness&&tile.kind=="toggle";tile.brightness=state.brightness;
    if(p==page_index_)render_page_();
    return true;
  }
  return false;
}
bool SidecarDisplay::set_menu(const std::string &title,const std::array<std::string,6> &labels){
  if(!root_||!connected_||title.size()>128)return false;
  for(const auto &label:labels)if(label.size()>128)return false;
  set_display_text(heading_,title.c_str());
  for(size_t i=0;i<6;i++)set_display_text(labels_[i],labels[i].c_str());
  return true;
}
bool SidecarDisplay::set_tile(size_t index,const std::string &value,bool available,bool active){
  if(!root_||!connected_||index>=6||value.size()>128)return false;
  set_display_text(values_[index],value.c_str());
  lv_obj_set_style_bg_color(buttons_[index],lv_color_hex(available&&active?0xCB771C:0x292530),0);return true;
}
bool SidecarDisplay::set_voice(const std::string &turn,const std::string &speaker,const std::string &command,const std::string &answer,bool active){
  if(!root_||!connected_||speaker.size()>128||command.size()>2048||answer.size()>16000)return false;
  if(!active){level_.reset();level_turn_.clear();}
  if(!policy_.voice(turn,active))return !active;
  if(level_turn_!=turn){level_.reset();level_turn_=turn;}
  set_display_text(speaker_,speaker.c_str());set_display_text(command_,command.c_str());
  set_display_text(answer_,answer.c_str());return true;
}
void SidecarDisplay::set_level(const std::string &turn,double value){
  if(!root_||!connected_||turn!=level_turn_||policy_.view(now_ms())!=sidecar::ViewPolicy::View::VOICE)return;
  level_.sample(value,now_ms());
}
void SidecarDisplay::render_level_(){
  auto now=now_ms();if(now-animation_at_<33)return;animation_at_=now;
  double target=policy_.view(now)==sidecar::ViewPolicy::View::VOICE?level_.value(now):0;
  animated_level_+=(target-animated_level_)*0.35;
  int width=48+static_cast<int>(352*animated_level_);width=(width/4)*4;
  if(width==drawn_width_)return;drawn_width_=width;
  for(size_t i=0;i<4;i++){
    lv_obj_set_pos(activity_bars_[i],(480-width)/2+i*(width/4),454);
    lv_obj_set_width(activity_bars_[i],width/4);
  }
}
bool SidecarDisplay::set_music(const std::string &title,const std::string &artist,bool playing){
  if(!root_||!connected_||title.size()>512||artist.size()>512)return false;
  policy_.music(playing);set_display_text(track_,title.c_str());set_display_text(artist_,artist.c_str());return true;
}
const sidecar::Tile *SidecarDisplay::detail_tile_() const {
  for(const auto &page:pages_)for(const auto &tile:page.tiles)if(tile.id==detail_id_)return &tile;
  return nullptr;
}
void SidecarDisplay::render_detail_(){
  if(!detail_)return;
  const auto *tile=detail_tile_();
  if(!connected_||!tile){lv_obj_add_flag(detail_,LV_OBJ_FLAG_HIDDEN);return;}
  lv_obj_clear_flag(detail_,LV_OBJ_FLAG_HIDDEN);set_display_text(detail_title_,tile->label.c_str());
  if(tile->available&&tile->can_brightness&&pending_tile_.empty())lv_obj_clear_state(detail_slider_,LV_STATE_DISABLED);
  else lv_obj_add_state(detail_slider_,LV_STATE_DISABLED);
  if(tile->available&&pending_tile_.empty())lv_obj_clear_state(detail_toggle_,LV_STATE_DISABLED);
  else lv_obj_add_state(detail_toggle_,LV_STATE_DISABLED);
  set_display_text(detail_toggle_label_,tile->active?"Turn off":"Turn on");
  if(pending_tile_!=detail_id_&&!lv_slider_is_dragged(detail_slider_))lv_slider_set_value(detail_slider_,static_cast<int>(tile->brightness+0.5),LV_ANIM_OFF);
  const auto value=std::to_string(lv_slider_get_value(detail_slider_))+"%";set_display_text(detail_value_,value.c_str());
  set_display_text(detail_feedback_,pending_tile_==detail_id_?"Sending...":feedback_tile_==detail_id_?feedback_.c_str():!tile->available?"Unavailable":"Drag to adjust");
}
void SidecarDisplay::long_press_(lv_event_t *event){
  auto *self=static_cast<SidecarDisplay*>(lv_event_get_user_data(event));
  if(!self->connected_||!self->pending_tile_.empty()||self->pages_.empty())return;
  const auto &tiles=self->pages_[self->page_index_].tiles;
  for(size_t i=0;i<tiles.size();i++)if(lv_event_get_target(event)==self->buttons_[i]&&tiles[i].available&&tiles[i].can_brightness){
    self->detail_id_=tiles[i].id;self->render_detail_();self->show_menu();return;
  }
}
void SidecarDisplay::detail_event_(lv_event_t *event){
  auto *self=static_cast<SidecarDisplay*>(lv_event_get_user_data(event));
  if(lv_event_get_target(event)==self->detail_close_){self->detail_id_.clear();self->render_detail_();self->show_menu();return;}
  const auto *tile=self->detail_tile_();
  if(!self->connected_||!tile||!tile->available||!self->pending_tile_.empty())return;
  if(lv_event_get_target(event)==self->detail_toggle_){
    self->pending_tile_=self->tap_tile_=tile->id;self->tap_action_=tile->active?"off":"on";self->tap_value_.reset();
    self->pending_at_=now_ms();self->feedback_tile_.clear();self->render_page_();self->render_media_();self->show_menu();return;
  }
  if(!tile->can_brightness)return;
  const int value=lv_slider_get_value(self->detail_slider_);self->show_menu();
  const auto label=std::to_string(value)+"%";set_display_text(self->detail_value_,label.c_str());
  if(lv_event_get_code(event)!=LV_EVENT_RELEASED)return;
  self->pending_tile_=self->tap_tile_=tile->id;self->tap_action_="brightness";self->tap_value_=value;
  self->pending_at_=now_ms();self->feedback_tile_.clear();self->render_page_();self->render_media_();
}
void SidecarDisplay::set_media_controls(const sidecar::MediaControls &controls){
  media_controls_=controls;policy_.music(controls.active);if(root_)render_media_();
}
void SidecarDisplay::render_media_(){
  if(!media_play_)return;
  const bool ready=connected_&&pending_tile_.empty()&&media_controls_.available;
  const auto enable=[](lv_obj_t *obj,bool on){if(on)lv_obj_clear_state(obj,LV_STATE_DISABLED);else lv_obj_add_state(obj,LV_STATE_DISABLED);};
  enable(media_previous_,ready&&media_controls_.previous);enable(media_next_,ready&&media_controls_.next);
  enable(media_play_,ready&&(media_controls_.playing?media_controls_.pause:media_controls_.play));
  enable(media_volume_,ready&&media_controls_.volume);
  set_display_text(play_label_,media_controls_.playing?"Pause":"Play");
  if(!lv_slider_is_dragged(media_volume_))lv_slider_set_value(media_volume_,static_cast<int>(media_controls_.volume_level*100+0.5),LV_ANIM_OFF);
  set_display_text(media_feedback_,pending_tile_=="music"?"Sending...":feedback_tile_=="music"?feedback_.c_str():"");
}
void SidecarDisplay::media_tap_(lv_event_t *event){
  auto *self=static_cast<SidecarDisplay*>(lv_event_get_user_data(event));
  if(!self->connected_||!self->pending_tile_.empty())return;
  auto *target=lv_event_get_target(event);std::string action;std::optional<double> value;
  if(target==self->media_previous_)action="previous";
  else if(target==self->media_next_)action="next";
  else if(target==self->media_play_)action=self->media_controls_.playing?"pause":"play";
  else if(target==self->media_volume_){action="volume";value=lv_slider_get_value(self->media_volume_)/100.0;}
  if(!self->media_controls_.allows(action,value))return;
  self->pending_tile_=self->tap_tile_="music";self->tap_action_=action;self->tap_value_=value;
  self->pending_at_=now_ms();self->feedback_tile_.clear();self->render_media_();self->render_page_();
}
bool SidecarDisplay::set_artwork(const uint8_t *pixels,size_t size){
  if(!connected_||!cover_||!artwork_pixels_||!pixels||size!=240*240*2)return false;
  // The descriptor and backing pixels live for the component's entire lifetime.
  // Main-loop ownership prevents LVGL from drawing while this buffer changes.
  lv_image_cache_drop(&artwork_descriptor_);
  std::memcpy(artwork_pixels_,pixels,size);
  lv_image_set_src(cover_,&artwork_descriptor_);lv_obj_invalidate(cover_);
  lv_obj_clear_flag(cover_,LV_OBJ_FLAG_HIDDEN);lv_obj_add_flag(placeholder_,LV_OBJ_FLAG_HIDDEN);
  return true;
}
void SidecarDisplay::clear_artwork(){
  if(cover_)lv_obj_add_flag(cover_,LV_OBJ_FLAG_HIDDEN);
  if(placeholder_)lv_obj_clear_flag(placeholder_,LV_OBJ_FLAG_HIDDEN);
}
void SidecarDisplay::show_menu(){if(!pages_.empty())policy_.interact(now_ms());}
void SidecarDisplay::loop(){
  if(!root_)return;
  if(!pending_tile_.empty()&&now_ms()-pending_at_>=6000)action_result("unavailable");
  if(!feedback_tile_.empty()&&now_ms()>=feedback_until_){feedback_tile_.clear();render_page_();render_media_();}
  render_level_();
  auto view=policy_.view(now_ms());
  if(view==rendered_)return;
  rendered_=view;
  if(view==sidecar::ViewPolicy::View::CLOCK){lv_obj_add_flag(root_,LV_OBJ_FLAG_HIDDEN);return;}
  lv_obj_clear_flag(root_,LV_OBJ_FLAG_HIDDEN);
  lv_obj_add_flag(menu_,LV_OBJ_FLAG_HIDDEN);lv_obj_add_flag(music_,LV_OBJ_FLAG_HIDDEN);lv_obj_add_flag(voice_,LV_OBJ_FLAG_HIDDEN);
  auto *page=view==sidecar::ViewPolicy::View::VOICE?voice_:view==sidecar::ViewPolicy::View::MUSIC?music_:menu_;
  lv_obj_clear_flag(page,LV_OBJ_FLAG_HIDDEN);
}
}
