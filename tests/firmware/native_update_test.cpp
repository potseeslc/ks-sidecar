#include "firmware/components/sidecar_update/ota/native_update.h"
#include <cassert>
#include "esphome/core/application.h"
#include <vector>
#include <cstring>
using esphome::sidecar_update::NativeUpdate;
namespace backend=esphome::ota;
std::vector<uint8_t> image(){
 std::vector<uint8_t> bytes(102400,0);bytes[0]=0xe9;bytes[12]=9;
 bytes[32]=0x32;bytes[33]=0x54;bytes[34]=0xcd;bytes[35]=0xab;
 std::memcpy(bytes.data()+80,"espcontrol-4848s040",sizeof("espcontrol-4848s040"));return bytes;
}
std::string digest(const std::vector<uint8_t> &bytes){
 uint8_t out[32];mbedtls_sha256(bytes.data(),bytes.size(),out,0);
 std::string s;const char *hex="0123456789abcdef";for(uint8_t b:out){s+=hex[b>>4];s+=hex[b&15];}return s;
}
void write(NativeUpdate &u,const std::vector<uint8_t> &bytes){for(size_t i=0;i<bytes.size();i+=4096)assert(u.write(bytes.data()+i,4096));}
int main(){
 auto bytes=image();const auto hash=digest(bytes);
 {backend::reset();NativeUpdate u;assert(u.begin(bytes.size()));write(u,bytes);
  assert(!u.finish(std::string(64,'0')));assert(backend::ends==0&&backend::selected==0);}
 {backend::reset();backend::valid_signature=false;NativeUpdate u;assert(u.begin(bytes.size()));write(u,bytes);
  assert(!u.finish(hash));assert(backend::ends==1&&backend::selected==0);}
 {backend::reset();NativeUpdate u;assert(u.begin(bytes.size()));write(u,bytes);
  assert(u.finish(hash));assert(backend::ends==1&&backend::selected==1);assert(!u.begin(bytes.size()));
  u.reboot();u.reboot();assert(esphome::reboots==1);}
 {backend::reset();NativeUpdate u;assert(u.begin(bytes.size()));assert(u.write(bytes.data(),4096));
  assert(!u.finish(hash));assert(backend::ends==0&&backend::selected==0);}
 {backend::reset();NativeUpdate u;assert(u.begin(bytes.size()));auto wrong=bytes;wrong[99]='x';
  assert(!u.write(wrong.data(),4096));assert(backend::writes==0);}
 {backend::reset();NativeUpdate u;assert(!u.begin(102401));assert(backend::begins==0);}
}
