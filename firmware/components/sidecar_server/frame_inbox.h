// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include <cstdint>
#include <deque>
#include <string>
#include <utility>
namespace sidecar {
// Single connection generation, bounded storage, caller holds the shared mutex.
class FrameInbox {
 public:
  static constexpr size_t MAX_FRAME=20480,MAX_BYTES=32768,MAX_FRAMES=4;
  uint64_t connect(){clear_();connected_=true;return ++generation_;}
  void disconnect(){clear_();connected_=false;++generation_;}
  bool current(uint64_t generation)const{return connected_&&generation==generation_;}
  bool push(uint64_t generation,std::string frame){
    if(!current(generation)||frame.empty()||frame.size()>MAX_FRAME||
       frames_.size()>=MAX_FRAMES||frame.size()>MAX_BYTES-bytes_)return false;
    bytes_+=frame.size();frames_.push_back(std::move(frame));return true;
  }
  bool pop(uint64_t &generation,std::string &frame){
    if(!connected_||frames_.empty())return false;
    generation=generation_;frame=std::move(frames_.front());frames_.pop_front();bytes_-=frame.size();return true;
  }
 private:
  void clear_(){frames_.clear();bytes_=0;}
  uint64_t generation_{0};bool connected_{false};size_t bytes_{0};std::deque<std::string> frames_;
};
}
