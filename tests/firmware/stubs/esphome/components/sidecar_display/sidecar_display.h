#pragma once
#include <string>
#include "firmware/components/sidecar_display/menu_model.h"
namespace esphome::sidecar_display {
class SidecarDisplay {public:
  std::string tap_tile,tap_action,result;
  bool take_tap(std::string &tile,std::string &action){if(tap_tile.empty())return false;tile=tap_tile;action=tap_action;tap_tile.clear();return true;}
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
