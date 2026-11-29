#pragma once
#include <cstdint>
#include <string>
#include <deque>
namespace esphome::sidecar_server {
class SidecarServer {public:
  uint64_t generation=1;bool rejected=false;std::deque<std::string> frames;
  uint64_t active_connection(){return generation;}
  bool current_connection(uint64_t incoming){return generation&&incoming==generation;}
  void reject_connection(uint64_t){rejected=true;generation=0;frames.clear();}
  bool take_frame(uint64_t &incoming,std::string &frame){
    if(frames.empty())return false;
    incoming=generation;frame=frames.front();frames.pop_front();return true;
  }
};
}
