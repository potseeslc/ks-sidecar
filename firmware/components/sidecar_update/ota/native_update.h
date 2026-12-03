// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include "esphome/components/ota/ota_backend_esp_idf.h"
#include "esphome/components/sidecar_runtime/update_transfer.h"
#include "mbedtls/sha256.h"
namespace esphome::sidecar_update {
class NativeUpdate : public ota::OTAComponent, public sidecar::UpdateSink {
 public:
  NativeUpdate(){mbedtls_sha256_init(&hash_);}
  ~NativeUpdate(){abort();mbedtls_sha256_free(&hash_);}
  bool begin(size_t size) override;
  bool write(const uint8_t *data,size_t size) override;
  bool finish(const std::string &sha256) override;
  void abort() override;
  void reboot() override;
 protected:
  std::unique_ptr<ota::IDFOTABackend> backend_;
  mbedtls_sha256_context hash_;
  size_t expected_{0},written_{0};
  bool committed_{false},reboot_scheduled_{false};
};
}
