// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include <cstdint>
#include <string>
namespace sidecar {
// Main-thread presentation policy. Transport authentication is a separate gate.
class ViewPolicy {
 public:
  enum class View { CLOCK, MUSIC, MENU, VOICE };
  void configure(unsigned mode,unsigned seconds,bool custom=true){mode_=mode;timeout_=seconds*1000ULL;interaction_timeout_=custom?timeout_:30000;}
  void connected(bool value){connected_=value;if(!value){turn_.clear();dismissed_.clear();voice_=false;music_=false;playing_=false;manual_music_=false;interaction_until_=0;music_until_=0;}}
  void music(bool available,bool playing,uint64_t now){
    available=connected_&&available;playing=available&&playing;
    // Only a new loaded track/session or a pause starts the countdown.
    // Repeated paused metadata must not keep the screen awake indefinitely.
    if(available&&(!music_||(playing_&&!playing)))music_until_=now+timeout_;
    music_=available;playing_=playing;
  }
  void interact(uint64_t now){interaction_until_=now+interaction_timeout_;manual_music_=false;}
  void open_music(uint64_t now){interaction_until_=0;manual_music_=connected_;music_until_=now+timeout_;}
  bool voice(const std::string &turn,bool active){
    if(!connected_||turn.empty()||turn.size()>128)return false;
    if(turn!=turn_){turn_=turn;dismissed_.clear();}
    voice_=active;return active&&dismissed_!=turn_;
  }
  void dismiss(){dismissed_=turn_;voice_=false;}
  View view(uint64_t now) const {
    if(voice_&&dismissed_!=turn_)return View::VOICE;
    if(now<interaction_until_)return View::MENU;
    if(manual_music_&&now<music_until_)return View::MUSIC;
    if(mode_==0)return View::MENU;
    if((mode_==2||mode_==3)&&(playing_||(music_&&now<music_until_)))return View::MUSIC;
    return mode_==2?View::MENU:View::CLOCK;
  }
 private:
  unsigned mode_{3};uint64_t timeout_{60000},interaction_timeout_{30000};
  bool connected_{false},voice_{false},music_{false},playing_{false},manual_music_{false};
  uint64_t interaction_until_{0},music_until_{0};std::string turn_,dismissed_;
};
}
