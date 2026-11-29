// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include <cstdint>
#include <string>

namespace sidecar {
// Policy only: caller supplies random claims and persists credentials before finish().
// All methods must run under the server's shared mutex. No crypto or storage here.
class PairingGate {
 public:
  enum class State { CLOSED, OPEN, PENDING, APPROVED, PAIRED };
  explicit PairingGate(bool paired=false):state_(paired?State::PAIRED:State::CLOSED){}
  State state(uint64_t now){expire_(now);return state_;}
  bool open(uint64_t now) {
    expire_(now);
    if(state_==State::PAIRED)return false;
    state_=State::OPEN;deadline_=now+120000;attempts_=0;claim_.clear();return true;
  }
  bool claim(const std::string &claim,uint64_t now) {
    expire_(now);
    if(state_==State::PENDING||state_==State::APPROVED)return equal_(claim_,claim);
    if(state_!=State::OPEN||++attempts_>5||!valid_(claim))return false;
    claim_=claim;state_=State::PENDING;return true;
  }
  bool approve(uint64_t now) {
    expire_(now);if(state_!=State::PENDING)return false;
    state_=State::APPROVED;return true;
  }
  bool authorized(const std::string &claim,uint64_t now) {
    expire_(now);return state_==State::APPROVED&&equal_(claim_,claim);
  }
  bool finish(const std::string &claim,uint64_t now) {
    if(!authorized(claim,now))return false;
    state_=State::PAIRED;claim_.clear();deadline_=0;return true;
  }
  void cancel(){if(state_!=State::PAIRED){state_=State::CLOSED;claim_.clear();deadline_=0;}}
  void unpair(){state_=State::CLOSED;claim_.clear();deadline_=0;}
 private:
  State state_;uint64_t deadline_{0};unsigned attempts_{0};std::string claim_;
  void expire_(uint64_t now) {
    if(state_!=State::CLOSED&&state_!=State::PAIRED&&now>=deadline_)cancel();
  }
  static bool valid_(const std::string &s) {
    if(s.size()!=64)return false;
    for(char c:s)if(!((c>='0'&&c<='9')||(c>='a'&&c<='f')))return false;
    return true;
  }
  static bool equal_(const std::string &a,const std::string &b) {
    if(a.size()!=64||b.size()!=64)return false;
    volatile unsigned diff=0;for(unsigned i=0;i<64;i++)diff=diff|static_cast<unsigned>(a[i]^b[i]);
    return diff==0;
  }
};
}
