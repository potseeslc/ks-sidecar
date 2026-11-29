#pragma once
#include <lvgl.h>
#include <string>
#include <cmath>
namespace companion {
static lv_obj_t *overlay=nullptr,*body=nullptr,*question=nullptr,*answer=nullptr,*status=nullptr;
static lv_obj_t *bar=nullptr,*segments[5]={};
static lv_timer_t *motion=nullptr;
static uint32_t last_update=0,animation_start=0;
static uint32_t level_at=0;
static float target_level=0,display_level=0;
static void set_level(float level) {
 if(!std::isfinite(level))return;
 target_level=level<0?0:level>1?1:level;
 level_at=esphome::millis();
}
static std::string current_phase;
static bool dismissed=false,needs_resume=false;
static bool art_hold=false;
static uint32_t saved_art_pause=0;
static bool visible() { return overlay && !lv_obj_has_flag(overlay,LV_OBJ_FLAG_HIDDEN); }
static void hide() { if(visible()) {lv_obj_add_flag(overlay,LV_OBJ_FLAG_HIDDEN);needs_resume=true;} if(motion)lv_timer_pause(motion); }
static lv_obj_t *label(lv_obj_t *parent,const lv_font_t *font,uint32_t color) {
 auto *o=lv_label_create(parent);lv_obj_set_style_text_font(o,font,0);lv_obj_set_style_text_color(o,lv_color_hex(color),0);lv_label_set_long_mode(o,LV_LABEL_LONG_WRAP);lv_obj_set_width(o,416);return o;
}
static void animate(lv_timer_t*) {
 if(!visible())return;
 const float t=(esphome::millis()-animation_start)/1000.0f;
 const bool reactive=current_phase=="listening"||current_phase=="speaking"||current_phase=="announcement";
 const float target=reactive && esphome::millis()-level_at<1000?target_level:0;
 display_level+=(target-display_level)*(target>display_level?0.65f:0.25f);
 const float speed=current_phase=="thinking"?0.8f:0.45f;
 const int shift=static_cast<int>(t*speed*384.0f)%384;
 const int height=3+static_cast<int>(18.0f*display_level);
 lv_obj_set_height(bar,height);lv_obj_set_y(bar,458-height/2);
 const uint32_t colors[]={0xa4cf40,0x75bd87,0xc78960,0x69b5d9};
 // Moving repeating stripe with clipped edges; only this small region redraws.
 for(int i=0;i<5;i++){
  int x=i*96-shift%96;
  int index=(i+shift/96)%4;
  lv_obj_set_pos(segments[i],x,0);lv_obj_set_size(segments[i],97,height);
  lv_obj_set_style_bg_color(segments[i],lv_color_hex(colors[index]),0);
 }
}
static void create(const lv_font_t *font) {
 overlay=lv_obj_create(lv_layer_top());lv_obj_set_size(overlay,480,480);lv_obj_set_pos(overlay,0,0);
 lv_obj_set_style_bg_color(overlay,lv_color_hex(0xf8f9fb),0);lv_obj_set_style_bg_opa(overlay,LV_OPA_COVER,0);lv_obj_set_style_border_width(overlay,0,0);lv_obj_set_style_radius(overlay,0,0);lv_obj_set_style_pad_all(overlay,0,0);lv_obj_remove_flag(overlay,LV_OBJ_FLAG_SCROLLABLE);
 auto *close=lv_button_create(overlay);lv_obj_set_size(close,40,40);lv_obj_set_pos(close,436,4);lv_obj_set_style_bg_opa(close,LV_OPA_TRANSP,0);lv_obj_set_style_shadow_width(close,0,0);auto *x=label(close,font,0x899198);lv_obj_set_width(x,LV_SIZE_CONTENT);lv_label_set_text(x,"X");lv_obj_center(x);lv_obj_add_event_cb(close,[](lv_event_t*){dismissed=true;hide();},LV_EVENT_CLICKED,nullptr);
 body=lv_obj_create(overlay);lv_obj_set_size(body,456,LV_SIZE_CONTENT);lv_obj_set_style_max_height(body,382,0);lv_obj_set_style_bg_opa(body,LV_OPA_TRANSP,0);lv_obj_set_style_border_width(body,0,0);lv_obj_set_style_pad_all(body,10,0);lv_obj_set_style_pad_row(body,12,0);lv_obj_set_flex_flow(body,LV_FLEX_FLOW_COLUMN);lv_obj_set_scroll_dir(body,LV_DIR_VER);lv_obj_set_scrollbar_mode(body,LV_SCROLLBAR_MODE_AUTO);lv_obj_align(body,LV_ALIGN_BOTTOM_LEFT,12,-46);
 question=label(body,font,0x53636b);
 status=label(body,font,0x7c858c);
 answer=label(body,font,0x252c32);
 bar=lv_obj_create(overlay);lv_obj_set_size(bar,384,3);lv_obj_set_pos(bar,48,458);lv_obj_set_style_pad_all(bar,0,0);lv_obj_set_style_border_width(bar,0,0);lv_obj_set_style_radius(bar,2,0);lv_obj_set_style_bg_opa(bar,LV_OPA_TRANSP,0);lv_obj_remove_flag(bar,LV_OBJ_FLAG_SCROLLABLE);
 for(int i=0;i<5;i++){segments[i]=lv_obj_create(bar);lv_obj_set_style_bg_opa(segments[i],LV_OPA_COVER,0);lv_obj_set_style_border_width(segments[i],0,0);lv_obj_set_style_radius(segments[i],0,0);lv_obj_remove_flag(segments[i],LV_OBJ_FLAG_SCROLLABLE);}
 motion=lv_timer_create(animate,40,nullptr);
 hide();needs_resume=false;
}
static void update(const std::string &phase,const std::string &speaker,const std::string &color,const std::string &command,const std::string &reply,const lv_font_t *font) {
 last_update=esphome::millis();
 if(phase=="hidden"){dismissed=false;target_level=0;display_level=0;hide();return;}
 if(!overlay)create(font);
 if(dismissed)return;
 bool was=visible();needs_resume=false;current_phase=phase;lv_obj_remove_flag(overlay,LV_OBJ_FLAG_HIDDEN);lv_obj_move_foreground(overlay);
 const std::string line=speaker.empty()?command:speaker+(command.empty()?"":"  "+command);
 lv_label_set_text(question,line.c_str());
 if(line.empty())lv_obj_add_flag(question,LV_OBJ_FLAG_HIDDEN);else lv_obj_remove_flag(question,LV_OBJ_FLAG_HIDDEN);
 const char *caption=phase=="listening"?"Listening...":phase=="thinking"?"Thinking...":reply.empty()?"":"Answer";
 lv_label_set_text(status,caption);
 if(!*caption)lv_obj_add_flag(status,LV_OBJ_FLAG_HIDDEN);else lv_obj_remove_flag(status,LV_OBJ_FLAG_HIDDEN);
 lv_label_set_text(answer,reply.c_str());
 if(reply.empty())lv_obj_add_flag(answer,LV_OBJ_FLAG_HIDDEN);else lv_obj_remove_flag(answer,LV_OBJ_FLAG_HIDDEN);
 if(!was){animation_start=esphome::millis();lv_obj_scroll_to_y(body,0,LV_ANIM_OFF);}
 lv_timer_resume(motion);animate(nullptr);
}
static void watchdog(){if(visible() && esphome::millis()-last_update>120000){hide();dismissed=false;}}
}
