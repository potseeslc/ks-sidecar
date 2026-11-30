#pragma once
#include <string>
#include "firmware/components/sidecar_display/media_controls.h"
#include "firmware/components/sidecar_display/menu_model.h"
namespace esphome::sidecar_display {
class SidecarDisplay {public:
  std::string tap_tile,tap_action,result;
  bool art_available=true,art_visible=false;int covers=0;
  bool artwork_available()const{return art_available;}
  bool set_artwork(const uint8_t*,size_t size){art_visible=true;++covers;return size==240*240*2;}
  void clear_artwork(){art_visible=false;}
  sidecar::MediaControls controls;std::optional<double> tap_value;
  bool take_tap(std::string &tile,std::string &action,std::optional<double> &value){if(tap_tile.empty())return false;tile=tap_tile;action=tap_action;value=tap_value;tap_value.reset();tap_tile.clear();return true;}
  void set_media_controls(const sidecar::MediaControls &v){controls=v;}
  bool allow_media_action(const std::string &action,const std::optional<double> &value)const{return controls.allows(action,value);}
  void action_result(const std::string &status){result=status;}
  bool connected=false;int voices=0,music=0;std::string answer;
  sidecar::MenuModel menu;
  bool set_pages(const std::vector<sidecar::Page> &pages){menu.reset();return menu.replace(1,pages);}
  bool set_state(const sidecar::TileState &){return true;}
  void set_connected(bool value){connected=value;}
  bool set_voice(const std::string&,const std::string&,const std::string&,const std::string &value,bool){++voices;answer=value;return true;}
  int level_updates=0;
  void set_level(const std::string &,double){++level_updates;}
  bool set_music(const std::string&,const std::string&,bool){++music;return true;}
};
}
