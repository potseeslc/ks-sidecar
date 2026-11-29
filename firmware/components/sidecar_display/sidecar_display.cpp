// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#include "sidecar_display.h"
#include "esp_timer.h"
namespace esphome::sidecar_display {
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
  lv_label_set_long_mode(obj,LV_LABEL_LONG_WRAP);lv_label_set_text(obj,text);return obj;
}
void SidecarDisplay::setup(){
  root_=page_(lv_layer_top(),0x141319);lv_obj_add_flag(root_,LV_OBJ_FLAG_HIDDEN);
  menu_=page_(root_,0x141319);lv_obj_set_style_text_color(menu_,lv_color_hex(0xF5F3EF),0);
  heading_=label_(menu_,24,20,432,"Room controls");
  for(size_t i=0;i<6;i++){
    auto *button=lv_btn_create(menu_);buttons_[i]=button;
    lv_obj_set_pos(button,24+(i%2)*222,64+(i/2)*132);lv_obj_set_size(button,210,120);
    lv_obj_set_style_radius(button,20,0);lv_obj_set_style_pad_all(button,0,0);
    lv_obj_set_style_bg_color(button,lv_color_hex(0x292530),0);
    labels_[i]=label_(button,16,16,178,"");values_[i]=label_(button,16,76,178,"Unavailable");
    // Input stays disabled until authenticated intent dispatch is implemented.
    lv_obj_add_state(button,LV_STATE_DISABLED);
  }
  music_=page_(root_,0x141319);lv_obj_set_style_text_color(music_,lv_color_hex(0xF5F3EF),0);
  track_=label_(music_,24,280,432,"");artist_=label_(music_,24,360,432,"");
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
    auto *bar=lv_obj_create(voice_);lv_obj_set_pos(bar,40+i*100,454);lv_obj_set_size(bar,100,5);
    lv_obj_set_style_border_width(bar,0,0);lv_obj_set_style_radius(bar,0,0);
    lv_obj_set_style_bg_color(bar,lv_color_hex(colors[i]),0);
  }
}
void SidecarDisplay::dismiss_(lv_event_t *event){
  auto *self=static_cast<SidecarDisplay*>(lv_event_get_user_data(event));self->policy_.dismiss();
}
void SidecarDisplay::set_connected(bool connected){
  connected_=connected;policy_.connected(connected);
  if(!connected&&root_)for(size_t i=0;i<6;i++)lv_label_set_text(values_[i],"Offline");
}
bool SidecarDisplay::set_menu(const std::string &title,const std::array<std::string,6> &labels){
  if(!root_||!connected_||title.size()>128)return false;
  for(const auto &label:labels)if(label.size()>128)return false;
  lv_label_set_text(heading_,title.c_str());
  for(size_t i=0;i<6;i++)lv_label_set_text(labels_[i],labels[i].c_str());
  return true;
}
bool SidecarDisplay::set_tile(size_t index,const std::string &value,bool available,bool active){
  if(!root_||!connected_||index>=6||value.size()>128)return false;
  lv_label_set_text(values_[index],available?value.c_str():"Unavailable");
  lv_obj_set_style_bg_color(buttons_[index],lv_color_hex(available&&active?0xCB771C:0x292530),0);return true;
}
bool SidecarDisplay::set_voice(const std::string &turn,const std::string &speaker,const std::string &command,const std::string &answer,bool active){
  if(!root_||!connected_||speaker.size()>128||command.size()>2048||answer.size()>16000)return false;
  if(!policy_.voice(turn,active))return !active;
  lv_label_set_text(speaker_,speaker.c_str());lv_label_set_text(command_,command.c_str());
  lv_label_set_text(answer_,answer.c_str());return true;
}
bool SidecarDisplay::set_music(const std::string &title,const std::string &artist,bool playing){
  if(!root_||!connected_||title.size()>512||artist.size()>512)return false;
  policy_.music(playing);lv_label_set_text(track_,title.c_str());lv_label_set_text(artist_,artist.c_str());return true;
}
void SidecarDisplay::show_menu(){policy_.interact(now_ms());}
void SidecarDisplay::loop(){
  if(!root_)return;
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
