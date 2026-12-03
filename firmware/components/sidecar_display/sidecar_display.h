// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include "esphome/core/component.h"
#include "esphome/components/lvgl/lvgl_esphome.h"
#include "view_policy.h"
#include "menu_model.h"
#include "activity_level.h"
#include "media_controls.h"
#include "confirmation.h"
#include <array>
#include <string>
namespace esphome::sidecar_display {
// All setters must run on ESPHome's main thread, never the HTTP server thread.
// No remote messages or actions are accepted by this rendering component itself.
class SidecarDisplay : public Component {
 public:
  float get_setup_priority() const override{return 200.0f;}
  void setup() override;
  void set_fonts(const lv_font_t *body,const lv_font_t *icons,const lv_font_t *value,const lv_font_t *small){body_font_=body;icon_font_=icons;value_font_=value;small_font_=small;}
  void loop() override;
  void set_connected(bool connected);
  bool set_pages(const std::vector<sidecar::Page> &pages);
  bool set_state(const sidecar::TileState &state);
  bool set_menu(const std::string &title,const std::array<std::string,6> &labels);
  bool set_tile(size_t index,const std::string &value,bool available,bool active);
  bool set_voice(const std::string &turn,const std::string &speaker,const std::string &command,const std::string &answer,bool active);
  void set_level(const std::string &turn,double value);
  bool set_music(const std::string &title,const std::string &artist,bool playing);
  bool artwork_available() const {return artwork_pixels_!=nullptr;}
  bool set_artwork(const uint8_t *pixels,size_t size);
  void clear_artwork();
  void show_menu();
  void open_home();
  void begin_manage(){manage_visible_=true;if(root_)lv_obj_add_flag(root_,LV_OBJ_FLAG_HIDDEN);}
  bool take_manage(){bool value=manage_requested_;manage_requested_=false;return value;}
  bool take_tap(std::string &tile,std::string &action,std::optional<double> &value);
  void set_media_controls(const sidecar::MediaControls &controls);
  bool allow_media_action(const std::string &action,const std::optional<double> &value) const {return media_controls_.allows(action,value);}
  void action_result(const std::string &status);

 protected:
  const lv_font_t *body_font_{&lv_font_montserrat_20},*icon_font_{&lv_font_montserrat_20},*value_font_{&lv_font_montserrat_20},*small_font_{&lv_font_montserrat_16};
  sidecar::ViewPolicy policy_;
  sidecar::Confirmation confirmation_;
  lv_obj_t *confirm_panel_{nullptr},*confirm_title_{nullptr},*confirm_text_{nullptr},*confirm_accept_{nullptr},*confirm_cancel_{nullptr},*confirm_accept_text_{nullptr},*confirm_cancel_text_{nullptr};
  void cancel_confirmation_();
  void request_action_(const sidecar::Tile &tile,const std::string &action,std::optional<double> value={},bool confirmed=false);
  static void confirm_event_(lv_event_t *event);
  lv_obj_t *dashboard_{nullptr},*rooms_{nullptr},*climate_{nullptr},*climate_text_{nullptr},*media_panel_{nullptr};
  std::array<lv_obj_t*,9> home_buttons_{},home_values_{},home_labels_{},home_icons_{};
  std::array<lv_obj_t*,3> room_buttons_{},room_labels_{};
  bool manage_requested_{false},manage_visible_{false};
  uint64_t track_until_{0};
  std::string music_title_,music_artist_;
  void render_home_();
  static void home_tap_(lv_event_t *event);
  static void artwork_tap_(lv_event_t *event);

  sidecar::ViewPolicy::View rendered_{sidecar::ViewPolicy::View::CLOCK};
  lv_obj_t *root_{nullptr},*menu_{nullptr},*voice_{nullptr},*music_{nullptr};
  lv_obj_t *heading_{nullptr},*speaker_{nullptr},*command_{nullptr},*answer_{nullptr};
  lv_obj_t *track_{nullptr},*artist_{nullptr},*cover_{nullptr},*placeholder_{nullptr};
  uint8_t *artwork_pixels_{nullptr};
  lv_image_dsc_t artwork_descriptor_{};
  sidecar::MediaControls media_controls_;
  std::optional<double> tap_value_;
  lv_obj_t *media_previous_{nullptr},*media_play_{nullptr},*media_next_{nullptr},*media_volume_{nullptr},*media_feedback_{nullptr},*play_label_{nullptr};
  void render_media_();
  std::string detail_id_;
  lv_obj_t *detail_{nullptr},*detail_title_{nullptr},*detail_value_{nullptr},*detail_brightness_label_{nullptr},*detail_slider_{nullptr},*detail_feedback_{nullptr},*detail_close_{nullptr},*detail_toggle_{nullptr},*detail_toggle_label_{nullptr};
  const sidecar::Tile *detail_tile_() const;
  void render_detail_();
  static void long_press_(lv_event_t *event);
  static void detail_event_(lv_event_t *event);
  static void media_tap_(lv_event_t *event);
  std::array<lv_obj_t*,6> buttons_{},labels_{},values_{};
  bool connected_{false};
  std::string pending_tile_,tap_tile_,tap_action_,feedback_tile_,feedback_;
  uint64_t pending_at_{0},feedback_until_{0};
  static void tap_(lv_event_t *event);
  sidecar::ActivityLevel level_;
  std::string level_turn_;
  std::array<lv_obj_t*,4> activity_bars_{};
  uint64_t animation_at_{0};
  int drawn_width_{-1};
  double animated_level_{0};
  void render_level_();
  std::vector<sidecar::Page> pages_;
  size_t page_index_{0};
  lv_obj_t *previous_{nullptr},*next_{nullptr};
  void render_page_();
  static void navigate_(lv_event_t *event);
  lv_obj_t *label_(lv_obj_t *parent,int x,int y,int width,const char *text);
  static lv_obj_t *page_(lv_obj_t *parent,uint32_t color);
  static void dismiss_(lv_event_t *event);
};
}
