// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include <cstdint>
#include <string>
namespace sidecar {
// Main-thread presentation policy. Transport authentication is a separate gate.
class ViewPolicy {
 public:
  enum class View { CLOCK, MUSIC, MENU, VOICE };
  void connected(bool value){connected_=value;if(!value){turn_.clear();dismissed_.clear();voice_=false;music_=false;manual_music_=false;interaction_until_=0;}}
  void music(bool playing){music_=connected_&&playing;}
  void interact(uint64_t now){interaction_until_=now+30000;manual_music_=false;}
  void open_music(){interaction_until_=0;manual_music_=connected_;}
  bool voice(const std::string &turn,bool active){
    if(!connected_||turn.empty()||turn.size()>128)return false;
    if(turn!=turn_){turn_=turn;dismissed_.clear();}
    voice_=active;return active&&dismissed_!=turn_;
  }
  void dismiss(){dismissed_=turn_;voice_=false;}
  View view(uint64_t now) const {
    if(voice_&&dismissed_!=turn_)return View::VOICE;
    if(now<interaction_until_)return View::MENU;
    if(music_||manual_music_)return View::MUSIC;
    return View::CLOCK;
  }
 private:
  bool connected_{false},voice_{false},music_{false},manual_music_{false};
  uint64_t interaction_until_{0};std::string turn_,dismissed_;
};
}
