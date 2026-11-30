// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#include "boot_health.h"
#include "esp_ota_ops.h"
#include "esp_timer.h"
#include "esp_app_desc.h"
#include <cstddef>
static_assert(offsetof(esp_app_desc_t,app_elf_sha256)==144,"Host image identity offset must match IDF descriptor");
#include "esphome/core/log.h"
namespace esphome::sidecar_update {
static uint64_t now_ms(){return static_cast<uint64_t>(esp_timer_get_time()/1000);}
void BootHealth::setup(){
  safe_->disable_loop();
  const auto *description=esp_app_get_description();
  static const char hex[]="0123456789abcdef";
  if(description){for(uint8_t byte:description->app_elf_sha256){digest_+=hex[byte>>4];digest_+=hex[byte&15];}}
  runtime_->set_boot_identity(digest_,"unknown");
  esp_ota_img_states_t state=ESP_OTA_IMG_UNDEFINED;
  const auto *running=esp_ota_get_running_partition();
  if(!running||esp_ota_get_state_partition(running,&state)!=ESP_OK){
    ESP_LOGE("sidecar.update","Cannot determine running image state");mark_failed();return;
  }
  pending_=state==ESP_OTA_IMG_PENDING_VERIFY;
  runtime_->set_boot_identity(digest_,pending_?"pending":state==ESP_OTA_IMG_VALID?"valid":"unknown");
  if(!pending_){safe_->enable_loop();disable_loop();return;}
  // Pending images must not be confirmed by the generic elapsed-time timer.
  policy_.start(now_ms());
}
void BootHealth::loop(){
  if(!pending_)return;
  const auto decision=policy_.observe(now_ms(),runtime_->healthy_for_update(now_ms()));
  if(decision==sidecar::BootHealthPolicy::Decision::CONFIRM){
    if(esp_ota_mark_app_valid_cancel_rollback()==ESP_OK){
      runtime_->set_boot_identity(digest_,"valid");
      safe_->mark_successful();pending_=false;disable_loop();
      ESP_LOGI("sidecar.update","Updated application passed host/layout health check");
    }else{ESP_LOGE("sidecar.update","Application health confirmation failed");esp_ota_mark_app_invalid_rollback_and_reboot();mark_failed();}
  }else if(decision==sidecar::BootHealthPolicy::Decision::ROLLBACK){
    ESP_LOGE("sidecar.update","Updated application failed host/layout health deadline");
    const auto result=esp_ota_mark_app_invalid_rollback_and_reboot();
    // A failed rollback remains unconfirmed; never fall through to success.
    if(result!=ESP_OK){ESP_LOGE("sidecar.update","Rollback unavailable; USB recovery required");mark_failed();}
  }
}
}
