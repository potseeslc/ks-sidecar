// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include <cstdint>
namespace sidecar {
class BootHealthPolicy {
 public:
  enum class Decision {WAIT, CONFIRM, ROLLBACK};
  static constexpr uint64_t STABLE_MS=60000, DEADLINE_MS=300000, MAX_GAP_MS=2000;
  void start(uint64_t now){started_=last_=now;stable_=0;tracking_=false;decision_=Decision::WAIT;}
  Decision observe(uint64_t now,bool usable){
    if(decision_!=Decision::WAIT)return decision_;
    if(now<last_||now<started_||now-started_>=DEADLINE_MS)return decision_=Decision::ROLLBACK;
    if(now-last_>MAX_GAP_MS)tracking_=false;
    last_=now;
    if(!usable){tracking_=false;return decision_;}
    if(!tracking_){stable_=now;tracking_=true;}
    if(now-stable_>=STABLE_MS)decision_=Decision::CONFIRM;
    return decision_;
  }
 private:
  uint64_t started_{0},last_{0},stable_{0};bool tracking_{false};Decision decision_{Decision::WAIT};
};
}
