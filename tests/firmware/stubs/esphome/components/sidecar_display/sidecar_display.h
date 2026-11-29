#pragma once
#include <string>
namespace esphome::sidecar_display {
class SidecarDisplay {public:
  bool connected=false;int voices=0,music=0;std::string answer;
  void set_connected(bool value){connected=value;}
  bool set_voice(const std::string&,const std::string&,const std::string&,const std::string &value,bool){++voices;answer=value;return true;}
  bool set_music(const std::string&,const std::string&,bool){++music;return true;}
};
}
