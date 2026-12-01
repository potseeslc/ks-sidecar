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
  lv_obj_set_style_text_font(obj,body_font_,0);
  lv_label_set_long_mode(obj,LV_LABEL_LONG_WRAP);set_display_text(obj,text);return obj;
}
static void tile_style(lv_obj_t *obj){
  lv_obj_set_style_bg_color(obj,lv_color_hex(0x313131),0);
  lv_obj_set_style_bg_grad_dir(obj,LV_GRAD_DIR_NONE,0);
  lv_obj_set_style_shadow_width(obj,0,0);lv_obj_set_style_border_width(obj,0,0);
  lv_obj_set_style_radius(obj,26,0);lv_obj_set_style_pad_all(obj,0,0);
  lv_obj_set_style_text_color(obj,lv_color_hex(0xFFFFFF),0);
}
void SidecarDisplay::setup(){
  root_=page_(lv_layer_top(),0x000000);lv_obj_add_flag(root_,LV_OBJ_FLAG_HIDDEN);
  menu_=page_(root_,0x000000);lv_obj_set_style_text_color(menu_,lv_color_hex(0xF5F3EF),0);
  heading_=label_(menu_,132,24,216,"Room controls");
  lv_obj_set_height(heading_,48);lv_label_set_long_mode(heading_,LV_LABEL_LONG_DOT);
  previous_=lv_btn_create(menu_);next_=lv_btn_create(menu_);
  for(auto *button:{previous_,next_}){
    lv_obj_set_size(button,108,48);lv_obj_set_pos(button,button==previous_?12:360,12);tile_style(button);
    label_(button,12,12,90,button==previous_?"Back":"Rooms");
    lv_obj_add_event_cb(button,navigate_,LV_EVENT_CLICKED,this);
  }
  for(size_t i=0;i<6;i++){
    auto *button=lv_btn_create(menu_);buttons_[i]=button;
    lv_obj_set_pos(button,12+(i%2)*233,72+(i/2)*132);lv_obj_set_size(button,223,122);tile_style(button);
    lv_obj_set_style_radius(button,20,0);lv_obj_set_style_pad_all(button,0,0);
    lv_obj_set_style_bg_color(button,lv_color_hex(0x313131),0);
    labels_[i]=label_(button,16,12,178,"");values_[i]=label_(button,16,72,178,"Unavailable");
    lv_obj_set_height(labels_[i],48);lv_label_set_long_mode(labels_[i],LV_LABEL_LONG_DOT);
    lv_obj_set_height(values_[i],28);lv_label_set_long_mode(values_[i],LV_LABEL_LONG_DOT);
    lv_obj_add_event_cb(button,tap_,LV_EVENT_CLICKED,this);
    lv_obj_add_event_cb(button,long_press_,LV_EVENT_LONG_PRESSED,this);
    lv_obj_add_state(button,LV_STATE_DISABLED);
  }
  detail_=page_(menu_,0x000000);lv_obj_add_flag(detail_,LV_OBJ_FLAG_HIDDEN);
  detail_title_=label_(detail_,144,28,312,"");lv_obj_set_height(detail_title_,72);lv_label_set_long_mode(detail_title_,LV_LABEL_LONG_DOT);
  detail_close_=lv_btn_create(detail_);lv_obj_set_pos(detail_close_,12,12);lv_obj_set_size(detail_close_,112,64);tile_style(detail_close_);
  label_(detail_close_,16,20,90,"Back");lv_obj_add_event_cb(detail_close_,detail_event_,LV_EVENT_CLICKED,this);
  detail_brightness_label_=label_(detail_,24,120,280,"Brightness");detail_value_=label_(detail_,330,120,120,"");
  detail_slider_=lv_slider_create(detail_);lv_obj_set_pos(detail_slider_,48,190);lv_obj_set_size(detail_slider_,384,16);
  lv_obj_set_ext_click_area(detail_slider_,16);lv_slider_set_range(detail_slider_,0,100);
  lv_obj_add_event_cb(detail_slider_,detail_event_,LV_EVENT_VALUE_CHANGED,this);
  lv_obj_add_event_cb(detail_slider_,detail_event_,LV_EVENT_RELEASED,this);
  detail_feedback_=label_(detail_,24,260,432,"");
  detail_toggle_=lv_btn_create(detail_);lv_obj_set_pos(detail_toggle_,144,330);lv_obj_set_size(detail_toggle_,192,64);
  tile_style(detail_toggle_);
  detail_toggle_label_=label_(detail_toggle_,8,4,152,"Turn on");
  lv_obj_add_event_cb(detail_toggle_,detail_event_,LV_EVENT_CLICKED,this);
  music_=page_(root_,0x000000);lv_obj_set_style_text_color(music_,lv_color_hex(0xF5F3EF),0);
  static_assert(LV_COLOR_DEPTH==16,"Sidecar artwork requires RGB565");
  artwork_pixels_=static_cast<uint8_t*>(heap_caps_malloc(480*480*2,MALLOC_CAP_SPIRAM|MALLOC_CAP_8BIT));
  placeholder_=label_(music_,120,120,240,"No album art");
  cover_=lv_image_create(music_);lv_obj_set_pos(cover_,0,0);
  lv_obj_add_flag(cover_,LV_OBJ_FLAG_HIDDEN);
  artwork_descriptor_.header.magic=LV_IMAGE_HEADER_MAGIC;
  artwork_descriptor_.header.stride=480*2;
  artwork_descriptor_.header.cf=LV_COLOR_FORMAT_RGB565;
  artwork_descriptor_.header.w=480;artwork_descriptor_.header.h=480;
  artwork_descriptor_.data_size=480*480*2;artwork_descriptor_.data=artwork_pixels_;
  track_=label_(music_,24,24,432,"");artist_=label_(music_,24,78,432,"");
  lv_obj_add_flag(music_,LV_OBJ_FLAG_CLICKABLE);lv_obj_add_event_cb(music_,artwork_tap_,LV_EVENT_CLICKED,this);
  lv_obj_clear_flag(cover_,LV_OBJ_FLAG_CLICKABLE);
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
  media_feedback_=label_(music_,24,440,320,"");
  lv_obj_add_flag(media_previous_,LV_OBJ_FLAG_HIDDEN);lv_obj_add_flag(media_next_,LV_OBJ_FLAG_HIDDEN);
  lv_obj_add_flag(media_volume_,LV_OBJ_FLAG_HIDDEN);
  lv_obj_set_pos(media_play_,392,392);lv_obj_set_size(media_play_,68,68);tile_style(media_play_);
  lv_obj_set_style_radius(media_play_,34,0);lv_obj_set_style_bg_color(media_play_,lv_color_hex(0xEFE6CC),0);
  lv_obj_set_style_text_color(media_play_,lv_color_hex(0x202C28),0);
  lv_obj_set_style_text_font(play_label_,icon_font_,0);lv_obj_set_size(play_label_,48,48);lv_obj_center(play_label_);
  lv_obj_set_style_text_align(play_label_,LV_TEXT_ALIGN_CENTER,0);
  render_media_();
  dashboard_=page_(menu_,0x000000);
  // ESPControl 4848S040 compact grid: 5px horizontal/4px vertical
  // margins, 10px gutters, 14px content inset, equal three-by-three cells.
  for(size_t i=0;i<9;i++){
    auto *button=lv_btn_create(dashboard_);home_buttons_[i]=button;tile_style(button);
    lv_obj_set_pos(button,5+(i%3)*160,4+(i/3)*161);lv_obj_set_size(button,150,i/3==2?150:151);
    home_icons_[i]=label_(button,14,14,122,"");lv_obj_set_style_text_font(home_icons_[i],icon_font_,0);
    home_labels_[i]=label_(button,14,0,122,"");lv_obj_align(home_labels_[i],LV_ALIGN_BOTTOM_LEFT,14,-14);
    lv_obj_set_style_text_font(home_labels_[i],body_font_,0);lv_obj_set_style_text_line_space(home_labels_[i],0,0);
    home_values_[i]=label_(button,14,58,122,"");lv_obj_set_style_text_font(home_values_[i],small_font_,0);
    lv_obj_add_event_cb(button,home_tap_,LV_EVENT_SHORT_CLICKED,this);
    lv_obj_add_event_cb(button,home_tap_,LV_EVENT_LONG_PRESSED,this);
  }
  rooms_=page_(menu_,0x000000);lv_obj_add_flag(rooms_,LV_OBJ_FLAG_HIDDEN);
  auto *back=lv_btn_create(rooms_);tile_style(back);lv_obj_set_pos(back,5,4);lv_obj_set_size(back,150,151);
  auto *back_icon=label_(back,14,14,122,"");lv_obj_set_style_text_font(back_icon,icon_font_,0);lv_label_set_text(back_icon,"\U000F0141");label_(back,14,110,122,"Back");lv_obj_add_event_cb(back,artwork_tap_,LV_EVENT_CLICKED,this);
  for(size_t i=0;i<3;i++){
    auto *b=lv_btn_create(rooms_);room_buttons_[i]=b;tile_style(b);
    lv_obj_set_pos(b,5+((i+1)%3)*160,4+((i+1)/3)*161);lv_obj_set_size(b,150,151);
    auto *folder=label_(b,14,14,122,"");lv_obj_set_style_text_font(folder,icon_font_,0);lv_label_set_text(folder,"\U000F024B");
    room_labels_[i]=label_(b,14,100,122,"");lv_obj_add_event_cb(b,home_tap_,LV_EVENT_CLICKED,this);
  }
  auto *manage=lv_btn_create(rooms_);tile_style(manage);lv_obj_set_pos(manage,165,165);lv_obj_set_size(manage,150,151);
  auto *settings_icon=label_(manage,14,14,122,"");lv_obj_set_style_text_font(settings_icon,icon_font_,0);lv_label_set_text(settings_icon,"\U000F0493");label_(manage,14,85,122,"Pair host");lv_obj_add_event_cb(manage,[](lv_event_t *e){auto *self=static_cast<SidecarDisplay*>(lv_event_get_user_data(e));self->manage_requested_=true;self->begin_manage();},LV_EVENT_CLICKED,this);
  climate_=page_(menu_,0x000000);lv_obj_add_flag(climate_,LV_OBJ_FLAG_HIDDEN);
  auto *climate_back=lv_btn_create(climate_);tile_style(climate_back);lv_obj_set_pos(climate_back,12,12);lv_obj_set_size(climate_back,112,64);
  label_(climate_back,16,20,90,"Back");lv_obj_add_event_cb(climate_back,artwork_tap_,LV_EVENT_CLICKED,this);
  auto *sensor_scroll=lv_obj_create(climate_);lv_obj_set_pos(sensor_scroll,24,96);lv_obj_set_size(sensor_scroll,432,360);
  lv_obj_set_style_pad_all(sensor_scroll,0,0);lv_obj_set_style_border_width(sensor_scroll,0,0);
  lv_obj_set_style_bg_opa(sensor_scroll,LV_OPA_TRANSP,0);lv_obj_set_scroll_dir(sensor_scroll,LV_DIR_VER);
  climate_text_=label_(sensor_scroll,0,0,408,"");
  media_panel_=page_(menu_,0x000000);lv_obj_add_flag(media_panel_,LV_OBJ_FLAG_HIDDEN);
  auto *media_back=lv_btn_create(media_panel_);tile_style(media_back);lv_obj_set_pos(media_back,12,12);lv_obj_set_size(media_back,112,64);
  label_(media_back,16,20,90,"Back");lv_obj_add_event_cb(media_back,artwork_tap_,LV_EVENT_CLICKED,this);
  label_(media_panel_,144,30,312,"Playback controls");
  lv_obj_set_parent(media_previous_,media_panel_);lv_obj_set_parent(media_next_,media_panel_);
  lv_obj_set_parent(media_volume_,media_panel_);lv_obj_set_parent(media_feedback_,media_panel_);
  lv_obj_clear_flag(media_previous_,LV_OBJ_FLAG_HIDDEN);lv_obj_clear_flag(media_next_,LV_OBJ_FLAG_HIDDEN);lv_obj_clear_flag(media_volume_,LV_OBJ_FLAG_HIDDEN);
  lv_obj_set_pos(media_previous_,24,140);lv_obj_set_size(media_previous_,210,120);tile_style(media_previous_);
  lv_obj_set_pos(media_next_,246,140);lv_obj_set_size(media_next_,210,120);tile_style(media_next_);
  for(auto *button:{media_previous_,media_next_}){
    auto *label=lv_obj_get_child(button,0);lv_obj_set_width(label,170);lv_obj_center(label);
    lv_obj_set_style_text_align(label,LV_TEXT_ALIGN_CENTER,0);set_display_text(label,button==media_previous_?"Previous":"Next");
  }
  label_(media_panel_,24,306,432,"Volume");lv_obj_set_pos(media_volume_,36,368);lv_obj_set_size(media_volume_,408,16);lv_obj_set_ext_click_area(media_volume_,20);
  lv_obj_set_style_bg_color(media_volume_,lv_color_hex(0xFF8C00),LV_PART_INDICATOR);lv_obj_set_style_bg_color(media_volume_,lv_color_hex(0xFF8C00),LV_PART_KNOB);
  auto *playback=lv_btn_create(rooms_);tile_style(playback);lv_obj_set_pos(playback,325,165);lv_obj_set_size(playback,150,151);
  auto *playback_icon=label_(playback,14,14,122,"");lv_obj_set_style_text_font(playback_icon,icon_font_,0);lv_label_set_text(playback_icon,"\U000F075A");label_(playback,14,85,122,"Playback");lv_obj_add_event_cb(playback,[](lv_event_t *e){auto *self=static_cast<SidecarDisplay*>(lv_event_get_user_data(e));lv_obj_clear_flag(self->media_panel_,LV_OBJ_FLAG_HIDDEN);self->show_menu();},LV_EVENT_CLICKED,this);


  confirm_panel_=page_(menu_,0x000000);lv_obj_add_flag(confirm_panel_,LV_OBJ_FLAG_HIDDEN);
  confirm_title_=label_(confirm_panel_,24,32,432,"");confirm_text_=label_(confirm_panel_,24,116,432,"");lv_obj_set_height(confirm_text_,176);
  confirm_accept_=lv_btn_create(confirm_panel_);confirm_cancel_=lv_btn_create(confirm_panel_);
  for(auto *button:{confirm_accept_,confirm_cancel_}){lv_obj_set_pos(button,button==confirm_accept_?248:24,344);lv_obj_set_size(button,208,88);tile_style(button);lv_obj_add_event_cb(button,confirm_event_,LV_EVENT_CLICKED,this);}
  confirm_accept_text_=label_(confirm_accept_,16,24,176,"");confirm_cancel_text_=label_(confirm_cancel_,16,24,176,"");
  lv_obj_set_style_bg_color(confirm_accept_,lv_color_hex(0xFF8C00),0);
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
    cancel_confirmation_();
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
  for(size_t i=0;i<tiles.size()&&i<self->buttons_.size();i++)if(lv_event_get_target(event)==self->buttons_[i]){
    const auto &tile=tiles[i];
    if(!tile.available||(tile.kind!="toggle"&&tile.kind!="action"))return;
    if(tile.can_brightness){self->detail_id_=tile.id;self->render_detail_();self->show_menu();return;}
    self->request_action_(tile,tile.kind=="action"?"activate":tile.active?"off":"on");return;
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
  if(lv_event_get_target(event)==self->previous_)self->open_home();
  else {lv_obj_clear_flag(self->rooms_,LV_OBJ_FLAG_HIDDEN);self->show_menu();}
}
void SidecarDisplay::open_home(){
  if(!dashboard_)return;
  manage_visible_=false;rendered_=sidecar::ViewPolicy::View::CLOCK;
  detail_id_.clear();lv_obj_add_flag(detail_,LV_OBJ_FLAG_HIDDEN);
  lv_obj_add_flag(rooms_,LV_OBJ_FLAG_HIDDEN);lv_obj_add_flag(climate_,LV_OBJ_FLAG_HIDDEN);lv_obj_add_flag(media_panel_,LV_OBJ_FLAG_HIDDEN);
  lv_obj_clear_flag(dashboard_,LV_OBJ_FLAG_HIDDEN);render_home_();show_menu();
}
void SidecarDisplay::artwork_tap_(lv_event_t *event){
  static_cast<SidecarDisplay*>(lv_event_get_user_data(event))->open_home();
}
void SidecarDisplay::home_tap_(lv_event_t *event){
  auto *self=static_cast<SidecarDisplay*>(lv_event_get_user_data(event));auto *target=lv_event_get_target(event);
  self->show_menu();
  for(size_t i=0;i<self->pages_.size();i++)if(target==self->room_buttons_[i]){
    self->page_index_=i;self->open_home();return;
  }
  if(lv_event_get_code(event)==LV_EVENT_LONG_PRESSED){
    if(!self->pages_.empty())for(size_t i=0;i<self->pages_[self->page_index_].tiles.size();i++){
      const auto &tile=self->pages_[self->page_index_].tiles[i];
      if(target==self->home_buttons_[i]&&tile.kind=="toggle"){
        self->detail_id_=tile.id;self->render_detail_();return;
      }
    }
    return;
  }
  const bool custom=!self->pages_.empty()&&self->pages_[self->page_index_].grid!=0;
  if(!custom&&target==self->home_buttons_[6]){self->policy_.open_music(now_ms());return;}
  if(!custom&&target==self->home_buttons_[7]){lv_obj_clear_flag(self->media_panel_,LV_OBJ_FLAG_HIDDEN);return;}
  if(!custom&&target==self->home_buttons_[8]){lv_obj_clear_flag(self->rooms_,LV_OBJ_FLAG_HIDDEN);return;}
  if(self->pages_.empty()||!self->connected_||!self->pending_tile_.empty())return;
  const auto &tiles=self->pages_[self->page_index_].tiles;
  for(size_t i=0;i<tiles.size();i++)if(target==self->home_buttons_[i]){
    const auto &tile=tiles[i];
    if(tile.kind=="subpage"){self->page_index_=tile.target[1]-'0';self->open_home();return;}
    if(tile.kind=="media"){self->policy_.open_music(now_ms());return;}
    if(tile.kind=="playback"){lv_obj_clear_flag(self->media_panel_,LV_OBJ_FLAG_HIDDEN);return;}
    if(tile.available&&(tile.kind=="toggle"||tile.kind=="action")){
      if(tile.can_brightness){self->detail_id_=tile.id;self->render_detail_();return;}
      self->request_action_(tile,tile.kind=="action"?"activate":tile.active?"off":"on");
    }
    return;
  }
}
void SidecarDisplay::render_home_(){
  if(!dashboard_)return;
  const char *symbols[]={"\U000F0335","\U000F050F","\U000F058E","\U000F0D91","\U000F042B","\U000F05B9"};
  const bool custom=!pages_.empty()&&pages_[page_index_].grid!=0;
  const unsigned columns=custom&&pages_[page_index_].grid==6?2:3;
  for(size_t i=0;i<9;i++){
    const unsigned width=columns==2?230:150;
    lv_obj_set_pos(home_buttons_[i],5+(i%columns)*(width+10),4+(i/columns)*161);lv_obj_set_size(home_buttons_[i],width,151);
    lv_obj_set_width(home_labels_[i],width-28);lv_obj_set_width(home_icons_[i],width-28);lv_obj_set_width(home_values_[i],width-28);
    if(!custom&&i>=6)continue;
    if(pages_.empty()||i>=pages_[page_index_].tiles.size()){lv_obj_add_flag(home_buttons_[i],LV_OBJ_FLAG_HIDDEN);continue;}
    lv_obj_clear_flag(home_buttons_[i],LV_OBJ_FLAG_HIDDEN);
    const auto &tile=pages_[page_index_].tiles[i];
    if(tile.kind=="empty"){lv_obj_add_flag(home_buttons_[i],LV_OBJ_FLAG_HIDDEN);continue;}
    set_display_text(home_labels_[i],tile.label.c_str());
    lv_obj_align(home_labels_[i],LV_ALIGN_BOTTOM_LEFT,14,-14);
    // Icons selected from the configured card's role/label, never fake controls.
    const char *symbol=tile.kind=="toggle"?symbols[0]:tile.kind=="media"?symbols[5]:"\U000F024B";
    if(tile.label.find("Temperature")!=std::string::npos)symbol=symbols[1];
    else if(tile.label.find("Humidity")!=std::string::npos)symbol=symbols[2];
    else if(tile.label.find("Presence")!=std::string::npos)symbol=symbols[3];
    else if(tile.label.find("Printer")!=std::string::npos)symbol=symbols[4];
    bool numeric=tile.kind=="status"&&tile.available&&!tile.value.empty()&&((tile.value[0]>='0'&&tile.value[0]<='9')||tile.value[0]=='-');
    lv_obj_set_style_text_font(home_icons_[i],numeric?value_font_:icon_font_,0);
    if(numeric){
      auto end=tile.value.find_first_not_of("0123456789.-");
      auto number=tile.value.substr(0,end);lv_label_set_text(home_icons_[i],number.c_str());
      auto unit=end==std::string::npos?std::string():tile.value.substr(end);
      set_display_text(home_values_[i],unit.c_str());
    }else{lv_label_set_text(home_icons_[i],symbol);set_display_text(home_values_[i],tile.kind=="status"?tile.value.c_str():"");}
    // Sensor cards are quieter. Active controls retain white text, as upstream.
    uint32_t background=custom?(tile.available&&tile.active?tile.active_color:tile.color):(tile.available&&tile.active?0xFF8C00:tile.kind=="status"?0x212121:0x313131);
    lv_obj_set_style_bg_color(home_buttons_[i],lv_color_hex(background),0);
    lv_obj_set_style_text_color(home_buttons_[i],lv_color_hex(tile.available?0xFFFFFF:0x707070),0);
    if(!tile.available){set_display_text(home_values_[i],"Unavailable");}
    if(tile.kind=="subpage"||tile.kind=="media"||tile.kind=="playback")set_display_text(home_values_[i],"");
    if(tile.id==pending_tile_)set_display_text(home_values_[i],"Sending...");
    else if(tile.id==feedback_tile_)set_display_text(home_values_[i],feedback_.c_str());
  }
  const char *names[]={"Music","Playback","Settings"};
  const char *icons[]={"\U000F075A","\U000F024B","\U000F0493"};
  if(!custom)for(size_t i=6;i<9;i++){
    lv_obj_clear_flag(home_buttons_[i],LV_OBJ_FLAG_HIDDEN);
    set_display_text(home_labels_[i],names[i-6]);lv_obj_align(home_labels_[i],LV_ALIGN_BOTTOM_LEFT,14,-14);
    lv_label_set_text(home_icons_[i],icons[i-6]);set_display_text(home_values_[i],"");
  }
  for(size_t i=0;i<3;i++){
    if(i<pages_.size()){lv_obj_clear_flag(room_buttons_[i],LV_OBJ_FLAG_HIDDEN);set_display_text(room_labels_[i],pages_[i].title.c_str());}
    else lv_obj_add_flag(room_buttons_[i],LV_OBJ_FLAG_HIDDEN);
  }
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
      lv_obj_set_style_bg_color(buttons_[i],lv_color_hex(tile.available&&tile.active?0xFF8C00:0x313131),0);
      lv_obj_set_style_text_color(buttons_[i],lv_color_hex(tile.available&&tile.active?0xFFFFFF:0xFFFFFF),0);
    }
  }
  render_home_();
  render_detail_();
}
bool SidecarDisplay::set_pages(const std::vector<sidecar::Page> &pages){
  cancel_confirmation_();
  // Cached labels may be restored offline; states and touch actions remain gated.
  if(!root_)return false;
  sidecar::MenuModel check;if(!check.replace(1,pages))return false;
  pending_tile_.clear();tap_tile_.clear();feedback_tile_.clear();
  detail_id_.clear();pages_=check.pages();page_index_=0;
  if(!pages_.empty())policy_.configure(pages_[0].saver,pages_[0].timeout,pages_[0].grid!=0);
  render_page_();
  if(!pages_.empty())open_home();
  return true;
}
bool SidecarDisplay::set_state(const sidecar::TileState &state){
  if(!root_||!connected_||state.value.size()>128)return false;
  for(size_t p=0;p<pages_.size();p++)for(size_t t=0;t<pages_[p].tiles.size();t++){
    auto &tile=pages_[p].tiles[t];if(tile.id!=state.id)continue;
    if(confirmation_.tile==tile.id&&(!state.available||tile.active!=(state.available&&state.active)))cancel_confirmation_();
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
  lv_obj_set_style_bg_color(buttons_[index],lv_color_hex(available&&active?0xFF8C00:0x313131),0);return true;
}
bool SidecarDisplay::set_voice(const std::string &turn,const std::string &speaker,const std::string &command,const std::string &answer,bool active){
  if(active)cancel_confirmation_();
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
  if(title!=music_title_||artist!=music_artist_){music_title_=title;music_artist_=artist;track_until_=now_ms()+3000;}
  set_display_text(track_,title.c_str());set_display_text(artist_,artist.c_str());return true;
}
const sidecar::Tile *SidecarDisplay::detail_tile_() const {
  for(const auto &page:pages_)for(const auto &tile:page.tiles)if(tile.id==detail_id_)return &tile;
  return nullptr;
}
void SidecarDisplay::render_detail_(){
  if(!detail_)return;
  const auto *tile=detail_tile_();
  if(!connected_||!tile){lv_obj_add_flag(detail_,LV_OBJ_FLAG_HIDDEN);return;}
  lv_obj_move_foreground(detail_);lv_obj_clear_flag(detail_,LV_OBJ_FLAG_HIDDEN);set_display_text(detail_title_,tile->label.c_str());
  for(auto *obj:{detail_slider_,detail_value_,detail_brightness_label_}){
    if(tile->can_brightness)lv_obj_clear_flag(obj,LV_OBJ_FLAG_HIDDEN);else lv_obj_add_flag(obj,LV_OBJ_FLAG_HIDDEN);
  }
  if(tile->available&&tile->can_brightness&&pending_tile_.empty())lv_obj_clear_state(detail_slider_,LV_STATE_DISABLED);
  else lv_obj_add_state(detail_slider_,LV_STATE_DISABLED);
  if(tile->available&&pending_tile_.empty())lv_obj_clear_state(detail_toggle_,LV_STATE_DISABLED);
  else lv_obj_add_state(detail_toggle_,LV_STATE_DISABLED);
  set_display_text(detail_toggle_label_,tile->active?"Turn off":"Turn on");
  if(pending_tile_!=detail_id_&&!lv_slider_is_dragged(detail_slider_))lv_slider_set_value(detail_slider_,static_cast<int>(tile->brightness+0.5),LV_ANIM_OFF);
  const auto value=std::to_string(lv_slider_get_value(detail_slider_))+"%";set_display_text(detail_value_,value.c_str());
  set_display_text(detail_feedback_,pending_tile_==detail_id_?"Sending...":feedback_tile_==detail_id_?feedback_.c_str():!tile->available?"Unavailable":tile->can_brightness?"Drag to adjust":tile->active?"On":"Off");
}
void SidecarDisplay::long_press_(lv_event_t *event){
  auto *self=static_cast<SidecarDisplay*>(lv_event_get_user_data(event));
  if(!self->connected_||!self->pending_tile_.empty()||self->pages_.empty())return;
  const auto &tiles=self->pages_[self->page_index_].tiles;
  for(size_t i=0;i<tiles.size()&&i<self->buttons_.size();i++)if(lv_event_get_target(event)==self->buttons_[i]&&tiles[i].available&&tiles[i].can_brightness){
    self->detail_id_=tiles[i].id;self->render_detail_();self->show_menu();return;
  }
}
void SidecarDisplay::detail_event_(lv_event_t *event){
  auto *self=static_cast<SidecarDisplay*>(lv_event_get_user_data(event));
  if(lv_event_get_target(event)==self->detail_close_){self->detail_id_.clear();self->render_detail_();self->show_menu();return;}
  const auto *tile=self->detail_tile_();
  if(!self->connected_||!tile||!tile->available||!self->pending_tile_.empty())return;
  if(lv_event_get_target(event)==self->detail_toggle_){
    self->request_action_(*tile,tile->active?"off":"on");return;
  }
  if(!tile->can_brightness)return;
  const int value=lv_slider_get_value(self->detail_slider_);self->show_menu();
  const auto label=std::to_string(value)+"%";set_display_text(self->detail_value_,label.c_str());
  if(lv_event_get_code(event)!=LV_EVENT_RELEASED)return;
  self->request_action_(*tile,"brightness",value);
}
void SidecarDisplay::set_media_controls(const sidecar::MediaControls &controls){
  media_controls_=controls;policy_.music(controls.active,controls.playing,now_ms());if(root_)render_media_();
}
void SidecarDisplay::render_media_(){
  if(!media_play_)return;
  const bool ready=connected_&&pending_tile_.empty()&&media_controls_.available;
  const auto enable=[](lv_obj_t *obj,bool on){if(on)lv_obj_clear_state(obj,LV_STATE_DISABLED);else lv_obj_add_state(obj,LV_STATE_DISABLED);};
  enable(media_previous_,ready&&media_controls_.previous);enable(media_next_,ready&&media_controls_.next);
  enable(media_play_,ready&&(media_controls_.playing?media_controls_.pause:media_controls_.play));
  enable(media_volume_,ready&&media_controls_.volume);
  lv_label_set_text(play_label_,media_controls_.playing?"\U000F03E4":"\U000F040A");
  render_home_();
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
  if(target==self->media_play_)self->policy_.open_music(now_ms());
  else self->show_menu();
  self->pending_tile_=self->tap_tile_="music";self->tap_action_=action;self->tap_value_=value;
  self->pending_at_=now_ms();self->feedback_tile_.clear();self->render_media_();self->render_page_();
}
bool SidecarDisplay::set_artwork(const uint8_t *pixels,size_t size){
  if(!connected_||!cover_||!artwork_pixels_||!pixels||size!=240*240*2)return false;
  // The descriptor and backing pixels live for the component's entire lifetime.
  // Main-loop ownership prevents LVGL from drawing while this buffer changes.
  lv_image_cache_drop(&artwork_descriptor_);
  // Expand the existing bounded 240-square wire image to a full-screen PSRAM
  // buffer. No larger frame or decoder allocation is required on the host.
  for(size_t y=0;y<240;y++)for(size_t x=0;x<240;x++){
    const size_t src=(y*240+x)*2,dst=((y*2)*480+x*2)*2;
    for(size_t dy=0;dy<2;dy++)for(size_t dx=0;dx<2;dx++){
      artwork_pixels_[dst+dy*960+dx*2]=pixels[src];artwork_pixels_[dst+dy*960+dx*2+1]=pixels[src+1];
    }
  }
  // Artwork-derived button tint, with a contrasting play/pause glyph.
  // Sample the bounded RGB565 payload into coarse color buckets.
  unsigned counts[64]={},red[64]={},green[64]={},blue[64]={};
  for(size_t y=0;y<240;y+=8)for(size_t x=0;x<240;x+=8){
    const size_t offset=(y*240+x)*2;const unsigned pixel=pixels[offset]|(unsigned(pixels[offset+1])<<8);
    const unsigned r=((pixel>>11)&31)*255/31,g=((pixel>>5)&63)*255/63,b=(pixel&31)*255/31;
    const unsigned bucket=(r>>6)*16+(g>>6)*4+(b>>6);counts[bucket]++;red[bucket]+=r;green[bucket]+=g;blue[bucket]+=b;
  }
  unsigned dominant=0;for(unsigned i=1;i<64;i++)if(counts[i]>counts[dominant])dominant=i;
  if(counts[dominant]){
    const unsigned r=red[dominant]/counts[dominant],g=green[dominant]/counts[dominant],b=blue[dominant]/counts[dominant];
    lv_obj_set_style_bg_color(media_play_,lv_color_hex((r<<16)|(g<<8)|b),0);
    lv_obj_set_style_text_color(media_play_,lv_color_hex((299*r+587*g+114*b)>150000?0x000000:0xFFFFFF),0);
  }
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
  if(!confirmation_.tile.empty()){if(now_ms()>=confirmation_.expires)cancel_confirmation_();else show_menu();}
  if(!root_||manage_visible_)return;
  if(!pending_tile_.empty()&&now_ms()-pending_at_>=6000)action_result("unavailable");
  if(!feedback_tile_.empty()&&now_ms()>=feedback_until_){feedback_tile_.clear();render_page_();render_media_();}
  render_level_();
  for(auto *label:{track_,artist_}){
    if(now_ms()<track_until_)lv_obj_clear_flag(label,LV_OBJ_FLAG_HIDDEN);
    else lv_obj_add_flag(label,LV_OBJ_FLAG_HIDDEN);
  }
  auto view=policy_.view(now_ms());
  if(view==rendered_)return;
  rendered_=view;
  if(view==sidecar::ViewPolicy::View::CLOCK){lv_obj_add_flag(root_,LV_OBJ_FLAG_HIDDEN);return;}
  lv_obj_clear_flag(root_,LV_OBJ_FLAG_HIDDEN);
  lv_obj_add_flag(menu_,LV_OBJ_FLAG_HIDDEN);lv_obj_add_flag(music_,LV_OBJ_FLAG_HIDDEN);lv_obj_add_flag(voice_,LV_OBJ_FLAG_HIDDEN);
  auto *page=view==sidecar::ViewPolicy::View::VOICE?voice_:view==sidecar::ViewPolicy::View::MUSIC?music_:menu_;
  lv_obj_clear_flag(page,LV_OBJ_FLAG_HIDDEN);
}
void SidecarDisplay::cancel_confirmation_(){confirmation_.clear();if(confirm_panel_)lv_obj_add_flag(confirm_panel_,LV_OBJ_FLAG_HIDDEN);}
void SidecarDisplay::request_action_(const sidecar::Tile &tile,const std::string &action,std::optional<double> value,bool confirmed){
 if(!connected_||!tile.available||!pending_tile_.empty())return;
 if(!confirmed&&sidecar::Confirmation::required(tile,action,value)){
  confirmation_.begin(tile,action,value,now_ms());set_display_text(confirm_title_,tile.label.c_str());set_display_text(confirm_text_,tile.confirm_message.c_str());set_display_text(confirm_accept_text_,tile.confirm_yes.c_str());set_display_text(confirm_cancel_text_,tile.confirm_no.c_str());lv_obj_move_foreground(confirm_panel_);lv_obj_clear_flag(confirm_panel_,LV_OBJ_FLAG_HIDDEN);show_menu();return;
 }
 pending_tile_=tap_tile_=tile.id;tap_action_=action;tap_value_=value;pending_at_=now_ms();feedback_tile_.clear();render_page_();render_media_();show_menu();
}
void SidecarDisplay::confirm_event_(lv_event_t *event){
 auto *self=static_cast<SidecarDisplay*>(lv_event_get_user_data(event));
 const auto pending=self->confirmation_;self->cancel_confirmation_();self->show_menu();
 if(lv_event_get_target(event)!=self->confirm_accept_)return;
 for(const auto &page:self->pages_)for(const auto &tile:page.tiles)if(pending.valid(tile,self->connected_,now_ms())){self->request_action_(tile,pending.action,pending.value,true);return;}
}

}
