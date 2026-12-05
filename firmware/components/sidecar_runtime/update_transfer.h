// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include <cstddef>
#include <cstdint>
#include <string>

namespace sidecar {
// Application-only transfer policy. The adapter must target the inactive slot,
// hash received bytes and verify the native signature before selecting for boot.
// No network endpoint or flash backend is enabled merely by including this file.
class UpdateSink {
 public:
  virtual ~UpdateSink() = default;
  virtual bool begin(size_t size) = 0;
  virtual bool write(const uint8_t *data, size_t size) = 0;
  virtual bool finish(const std::string &sha256) = 0;
  virtual void abort() = 0;
  virtual void reboot() {}
};
class UpdateTransfer {
 public:
  static constexpr size_t MAX_IMAGE=0x6f0000, CHUNK=4096;
  static constexpr uint64_t IDLE_TIMEOUT=15000, TOTAL_TIMEOUT=600000;
  explicit UpdateTransfer(UpdateSink &sink):sink_(sink){}
  ~UpdateTransfer(){cancel();}
  UpdateTransfer(const UpdateTransfer &)=delete;
  UpdateTransfer &operator=(const UpdateTransfer &)=delete;
  bool begin(const std::string &session,const std::string &board,unsigned protocol,
             size_t size,const std::string &sha256,uint64_t now){
    if(active_||committed_||!hex(session,32)||!hex(sha256,64)||
       board!="guition-esp32-s3-4848s040"||protocol!=1||size<100000||
       size>MAX_IMAGE||size%4096!=0)return false;
    if(!sink_.begin(size)){sink_.abort();return false;}
    session_=session;digest_=sha256;size_=size;received_=0;
    started_=last_=now;active_=true;return true;
  }
  bool append(const std::string &session,size_t offset,const uint8_t *data,size_t count,uint64_t now){
    if(!active_||session!=session_)return false;
    const size_t remaining=size_-received_;
    const size_t expected=remaining<CHUNK?remaining:CHUNK;
    if(expired(now)||offset!=received_||!data||count!=expected||count==0){cancel();return false;}
    if(!sink_.write(data,count)){cancel();return false;}
    received_+=count;last_=now;return true;
  }
  bool finish(const std::string &session,uint64_t now){
    if(!active_||session!=session_)return false;
    if(expired(now)||received_!=size_){cancel();return false;}
    if(!sink_.finish(digest_)){cancel();return false;}
    active_=false;committed_=true;session_.clear();digest_.clear();return true;
  }
  void tick(uint64_t now){if(active_&&expired(now))cancel();}
  void disconnected(){cancel();}
  void cancel(){
    if(active_)sink_.abort();
    active_=false;session_.clear();digest_.clear();size_=received_=0;
  }
  bool active()const{return active_;}
  bool committed()const{return committed_;}
  size_t received()const{return received_;}
 private:
  static bool hex(const std::string &value,size_t length){
    if(value.size()!=length)return false;
    for(char c:value)if(!((c>='0'&&c<='9')||(c>='a'&&c<='f')))return false;
    return true;
  }
  bool expired(uint64_t now)const{
    return now<last_||now<started_||now-last_>=IDLE_TIMEOUT||now-started_>=TOTAL_TIMEOUT;
  }
  UpdateSink &sink_;
  std::string session_,digest_;
  size_t size_{0},received_{0};
  uint64_t started_{0},last_{0};
  bool active_{false},committed_{false};
};
}  // namespace sidecar
