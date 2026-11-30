#pragma once
#include <memory>
#include <cstddef>
#include <cstdint>
namespace esphome::ota {
class OTAComponent {public:virtual ~OTAComponent()=default;template<class F> void set_timeout(unsigned,F fn){fn();}};
constexpr int OTA_RESPONSE_OK=0;
inline int begins=0,writes=0,ends=0,selected=0,aborts=0;
inline bool valid_signature=true;
class IDFOTABackend {
 public:
 int begin(size_t){++begins;return 0;}
 int write(uint8_t*,size_t){++writes;return 0;}
 int end(){++ends;if(!valid_signature)return 1;++selected;return 0;}
 void abort(){++aborts;}
};
inline std::unique_ptr<IDFOTABackend> make_ota_backend(){return std::make_unique<IDFOTABackend>();}
inline void reset(){begins=writes=ends=selected=aborts=0;valid_signature=true;}
}
