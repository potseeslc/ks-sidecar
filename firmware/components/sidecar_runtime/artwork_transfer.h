// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include <cstddef>
#include <cstdint>
#include <string>
namespace sidecar {
// Non-owning staging buffer. Caller allocates explicitly in PSRAM and publishes
// only after verifying the complete raster's SHA256 against id().
class ArtworkTransfer {
 public:
  static constexpr size_t BYTES=240*240*2,CHUNK=8192;
  bool begin(const std::string &id,uint8_t *buffer,size_t capacity,uint64_t now){
    reset();if(!valid_id(id)||!buffer||capacity!=BYTES)return false;
    id_=id;buffer_=buffer;started_=now;active_=true;return true;
  }
  bool append(const std::string &id,size_t offset,const std::string &hex,uint64_t now){
    if(!active_||id!=id_||expired(now)||offset!=received_||hex.empty()||hex.size()%2||
       hex.size()>CHUNK*2||hex.size()/2>BYTES-received_){reset();return false;}
    const size_t remaining=BYTES-received_,expected=remaining<CHUNK?remaining:CHUNK;
    if(hex.size()!=expected*2){reset();return false;}
    // Validate before touching even the staging bytes.
    for(char c:hex)if(nibble(c)<0){reset();return false;}
    for(size_t i=0;i<expected;i++)buffer_[received_+i]=static_cast<uint8_t>((nibble(hex[i*2])<<4)|nibble(hex[i*2+1]));
    received_+=expected;return true;
  }
  bool complete(uint64_t now)const{return active_&&!expired(now)&&received_==BYTES;}
  bool expired(uint64_t now)const{return active_&&now-started_>=15000;}
  const std::string &id()const{return id_;}
  size_t received()const{return received_;}
  void reset(){id_.clear();buffer_=nullptr;received_=0;started_=0;active_=false;}
  static bool valid_id(const std::string &id){if(id.size()!=64)return false;for(char c:id)if(nibble(c)<0)return false;return true;}
 private:
  static int nibble(char c){return c>='0'&&c<='9'?c-'0':c>='a'&&c<='f'?c-'a'+10:-1;}
  std::string id_;uint8_t *buffer_{nullptr};size_t received_{0};uint64_t started_{0};bool active_{false};
};
}
