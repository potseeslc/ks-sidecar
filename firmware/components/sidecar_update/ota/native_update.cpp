// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#include "native_update.h"
#include <cstring>
#include "esphome/core/application.h"
#if !defined(CONFIG_SECURE_SIGNED_APPS_NO_SECURE_BOOT) || !defined(CONFIG_SECURE_SIGNED_ON_UPDATE_NO_SECURE_BOOT)
#error "Sidecar updates require native signed application verification"
#endif
#if !defined(CONFIG_BOOTLOADER_APP_ROLLBACK_ENABLE) || !defined(USE_OTA_ROLLBACK)
#error "Sidecar updates require application-controlled bootloader rollback"
#endif
#if defined(CONFIG_SECURE_BOOT) || defined(USE_OTA_PARTITIONS)
#error "Sidecar does not enable hardware Secure Boot or partition/bootloader OTA"
#endif
namespace esphome::sidecar_update {
bool NativeUpdate::begin(size_t size){
  if(backend_||committed_||size<100000||size>sidecar::UpdateTransfer::MAX_IMAGE||size%4096)return false;
  backend_=ota::make_ota_backend();
  if(!backend_||mbedtls_sha256_starts(&hash_,0)!=0||backend_->begin(size)!=ota::OTA_RESPONSE_OK){abort();return false;}
  expected_=size;written_=0;return true;
}
bool NativeUpdate::write(const uint8_t *data,size_t size){
  if(!backend_||!data||size==0||size>sidecar::UpdateTransfer::CHUNK||size>expected_-written_)return false;
  // Reject another board's application before writing its first block. Signature
  // validation still happens in the native backend; this header is not authority.
  if(written_==0&&(size<112||data[0]!=0xe9||data[12]!=9||data[13]!=0||
      data[32]!=0x32||data[33]!=0x54||data[34]!=0xcd||data[35]!=0xab||
      std::memcmp(data+80,"espcontrol-4848s040",sizeof("espcontrol-4848s040"))!=0))return false;
  if(backend_->write(const_cast<uint8_t*>(data),size)!=ota::OTA_RESPONSE_OK||mbedtls_sha256_update(&hash_,data,size)!=0){abort();return false;}
  written_+=size;return true;
}
bool NativeUpdate::finish(const std::string &expected){
  if(!backend_||written_!=expected_||expected.size()!=64)return false;
  uint8_t digest[32];if(mbedtls_sha256_finish(&hash_,digest)!=0){abort();return false;}
  static const char hex[]="0123456789abcdef";std::string actual;actual.reserve(64);
  for(uint8_t byte:digest){actual+=hex[byte>>4];actual+=hex[byte&15];}
  if(actual!=expected){abort();return false;}
  // IDF validates the signature before the backend selects the inactive slot.
  if(backend_->end()!=ota::OTA_RESPONSE_OK){abort();return false;}
  committed_=true;backend_.reset();return true;
}
void NativeUpdate::reboot(){
  if(committed_&&!reboot_scheduled_){reboot_scheduled_=true;set_timeout(500,[]{App.safe_reboot();});}
}
void NativeUpdate::abort(){
  if(backend_){backend_->abort();backend_.reset();}
  expected_=written_=0;
}
}
