// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include <cstdint>
#include <cstdio>
#include <string>
namespace sidecar {
struct ClockConfig {
  int32_t offset{0};
  uint32_t format24{0},dayBrightness{100},nightBrightness{10},nightEnabled{0},start{1320},end{360};
  bool valid()const{return offset>=-50400&&offset<=50400&&format24<=1&&nightEnabled<=1&&dayBrightness>=1&&dayBrightness<=100&&nightBrightness>=1&&nightBrightness<=100&&start<1440&&end<1440;}
  bool operator==(const ClockConfig &o)const{return offset==o.offset&&format24==o.format24&&dayBrightness==o.dayBrightness&&nightBrightness==o.nightBrightness&&nightEnabled==o.nightEnabled&&start==o.start&&end==o.end;}
};
class ClockPolicy {
 public:
  static bool valid_epoch(uint64_t epoch){return epoch>=1577836800ULL&&epoch<=4102444800ULL;}
  bool configure(const ClockConfig &config){if(!config.valid())return false;config_=config;return true;}
  bool update(uint64_t epoch,const ClockConfig &config,uint64_t now){if(!valid_epoch(epoch)||!configure(config))return false;epoch_=epoch;at_=now;return true;}
  const ClockConfig &config()const{return config_;}
  uint64_t current(uint64_t fallback,uint64_t now)const{return epoch_?epoch_+(now-at_)/1000:valid_epoch(fallback)?fallback:0;}
  int minute(uint64_t fallback,uint64_t now)const{
    auto epoch=current(fallback,now);if(!epoch)return -1;
    return static_cast<int>(((static_cast<int64_t>(epoch)+config_.offset)%86400)/60);
  }
  bool night(uint64_t fallback,uint64_t now)const{
    const int m=minute(fallback,now);if(m<0||!config_.nightEnabled||config_.start==config_.end)return false;
    return config_.start<config_.end?m>=static_cast<int>(config_.start)&&m<static_cast<int>(config_.end):m>=static_cast<int>(config_.start)||m<static_cast<int>(config_.end);
  }
  unsigned brightness(uint64_t fallback,uint64_t now)const{return night(fallback,now)?config_.nightBrightness:config_.dayBrightness;}
  std::string text(uint64_t fallback,uint64_t now)const{
    const int m=minute(fallback,now);if(m<0)return "--:--";
    const int hour=m/60;char out[16];
    if(config_.format24)std::snprintf(out,sizeof(out),"%02d:%02d",hour,m%60);
    else std::snprintf(out,sizeof(out),"%d:%02d %s",hour%12?hour%12:12,m%60,hour>=12?"PM":"AM");
    return out;
  }
 private:
  ClockConfig config_;uint64_t epoch_{0},at_{0};
};
}
