// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include "esphome/core/component.h"
#include "esphome/components/sidecar_identity/sidecar_identity.h"
#include "esp_https_server.h"
namespace esphome::sidecar_server {
class SidecarServer : public Component {
 public:
  void set_identity(sidecar_identity::SidecarIdentity *identity){identity_=identity;}
  void loop() override;
  void on_shutdown() override;
 protected:
  sidecar_identity::SidecarIdentity *identity_{nullptr};
  httpd_handle_t server_{nullptr};
  bool attempted_{false};
  static esp_err_t identity_handler_(httpd_req_t *request);
};
}
