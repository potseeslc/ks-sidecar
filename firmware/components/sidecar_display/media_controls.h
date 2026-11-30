// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include <cmath>
#include <optional>
#include <string>
namespace sidecar {
struct MediaControls {
  bool active{false},available{false},playing{false};
  bool play{false},pause{false},previous{false},next{false},volume{false};
  double volume_level{0};
  bool allows(const std::string &action,const std::optional<double> &value)const{
    if(!available)return false;
    if(action=="volume")return volume&&value&&std::isfinite(*value)&&*value>=0&&*value<=1;
    if(value)return false;
    return (action=="play"&&play)||(action=="pause"&&pause)||(action=="previous"&&previous)||(action=="next"&&next);
  }
};
}
