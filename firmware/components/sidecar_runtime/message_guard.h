// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include <cmath>
#include <cstdint>
#include <string>
namespace sidecar {
inline bool utf8_text(const std::string &s,size_t max_points){
  size_t points=0;
  for(size_t i=0;i<s.size();){
    uint32_t cp=static_cast<unsigned char>(s[i++]);unsigned more=0;uint32_t minimum=0;
    if(cp>=0xC2&&cp<=0xDF){cp&=31;more=1;minimum=0x80;}
    else if(cp>=0xE0&&cp<=0xEF){cp&=15;more=2;minimum=0x800;}
    else if(cp>=0xF0&&cp<=0xF4){cp&=7;more=3;minimum=0x10000;}
    else if(cp>=0x80)return false;
    for(unsigned j=0;j<more;j++){
      if(i>=s.size())return false;
      unsigned char next=s[i++];if((next&0xC0)!=0x80)return false;cp=(cp<<6)|(next&63);
    }
    if(cp<minimum||cp>0x10FFFF||(cp>=0xD800&&cp<=0xDFFF)||cp==0)return false;
    if(cp<32&&cp!='\n'&&cp!='\r'&&cp!='\t')return false;
    if(++points>max_points)return false;
  }
  return true;
}
// Bounds cJSON recursion/allocation before parsing. cJSON still validates syntax.
inline bool json_budget(const std::string &s){
  if(s.empty()||s.size()>20480||!utf8_text(s,20480))return false;
  bool quoted=false;unsigned depth=0,nodes=0;
  for(size_t i=0;i<s.size();i++){
    char c=s[i];
    if(quoted){
      if(c=='\\'){
        if(++i>=s.size())return false;
        // cJSON uses C strings: disallow embedded decoded NUL to prevent aliases.
        if(s[i]=='u'&&s.compare(i+1,4,"0000")==0)return false;
      }else if(c=='"')quoted=false;
      continue;
    }
    if(c=='"')quoted=true;
    if(c=='{'||c=='['){if(++depth>16||++nodes>256)return false;}
    if(c==','&&++nodes>256)return false;
    if(c=='}'||c==']'){if(depth==0)return false;--depth;}
  }
  return !quoted&&depth==0;
}
inline bool safe_integer(double value){return std::isfinite(value)&&value>=0&&value<=9007199254740991.0&&std::floor(value)==value;}
class EnvelopeGuard {
 public:
  bool hello(const std::string &session,double protocol,double sequence){
    if(!session_.empty()||protocol!=1||!valid_session_(session)||!safe_integer(sequence))return false;
    session_=session;sequence_=static_cast<uint64_t>(sequence);return true;
  }
  bool accept(const std::string &session,double sequence){
    if(session_.empty()||session!=session_||!safe_integer(sequence)||sequence<=sequence_)return false;
    sequence_=static_cast<uint64_t>(sequence);return true;
  }
  void reset(){session_.clear();sequence_=0;}
 private:
  std::string session_;uint64_t sequence_{0};
  static bool valid_session_(const std::string &s){
    if(s.size()!=32)return false;
    for(char c:s)if(!((c>='0'&&c<='9')||(c>='a'&&c<='f')))return false;
    return true;
  }
};
}
