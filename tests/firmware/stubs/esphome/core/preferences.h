#pragma once
#include <cstdint>
#include <map>
#include <vector>
#include <cstring>
namespace esphome {
inline std::map<uint32_t,std::vector<unsigned char>> preference_storage;
inline unsigned preference_writes=0;
class ESPPreferenceObject {
 public:
  uint32_t key=0;
  template<typename T> bool load(T *out)const{
    auto found=preference_storage.find(key);if(found==preference_storage.end()||found->second.size()!=sizeof(T))return false;
    std::memcpy(out,found->second.data(),sizeof(T));return true;
  }
  template<typename T> bool save(const T *value){
    const auto *bytes=reinterpret_cast<const unsigned char*>(value);preference_storage[key]={bytes,bytes+sizeof(T)};++preference_writes;return true;
  }
};
class ESPPreferences {public:
  template<typename T> ESPPreferenceObject make_preference(uint32_t key,bool){ESPPreferenceObject out;out.key=key;return out;}
  bool sync(){return true;}
};
inline ESPPreferences test_preferences;
inline ESPPreferences *global_preferences=&test_preferences;
}
