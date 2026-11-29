// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include <cmath>
#include <cstdint>
namespace sidecar {
class ActivityLevel {
 public:
  void reset(){sampled_=false;level_=0;at_=0;}
  bool sample(double level,uint64_t now){
    if(!std::isfinite(level)||level<0||level>1)return false;
    if(sampled_&&now-at_<125)return false; // At most eight updates per second.
    sampled_=true;level_=level;at_=now;return true;
  }
  double value(uint64_t now)const{
    if(!sampled_)return 0;
    uint64_t age=now>=at_?now-at_:0;
    if(age>=750)return 0;
    if(age<=250)return level_;
    return level_*(750-age)/500.0;
  }
 private:
  bool sampled_{false};double level_{0};uint64_t at_{0};
};
}
