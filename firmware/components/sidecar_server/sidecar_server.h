// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include "esphome/core/component.h"
#include "esphome/components/sidecar_identity/sidecar_identity.h"
#include "esp_https_server.h"
#include "pairing_gate.h"
#include "frame_inbox.h"
#include <mutex>
namespace esphome::sidecar_server {
class SidecarServer : public Component {
 public:
  void set_identity(sidecar_identity::SidecarIdentity *identity){identity_=identity;}
  void setup() override;
  void loop() override;
  void open_pairing();
  void approve_pairing();
  void cancel_pairing();
  void forget_pairing();
  std::string pairing_text();
  void on_shutdown() override;
  // Consumer must validate the envelope and recheck generation before applying it.
  bool take_frame(uint64_t &generation,std::string &frame);
  bool current_connection(uint64_t generation);
  uint64_t active_connection();
  bool send_text(uint64_t generation,const std::string &message);
  void reject_connection(uint64_t generation);

 protected:
  sidecar_identity::SidecarIdentity *identity_{nullptr};
  httpd_handle_t server_{nullptr};
  bool attempted_{false};
  std::mutex mutex_;
  sidecar::PairingGate gate_;
  struct Credential {uint32_t version;char token[65];} credential_{};
  ESPPreferenceObject preference_;
  std::string claim_code_;
  uint64_t last_request_{0};
  struct Connection {SidecarServer *owner;uint64_t generation;};
  sidecar::FrameInbox inbox_;
  int connection_fd_{-1};
  uint64_t connection_generation_{0};
  bool connection_closing_{false};
  uint64_t last_frame_ms_{0};
  struct Reply {uint64_t generation;std::string text;};
  std::deque<Reply> outgoing_;
  size_t outgoing_bytes_{0};
  bool work_scheduled_{false};
  static void send_work_(void *context);
  static esp_err_t ws_auth_(httpd_req_t *request);
  static esp_err_t ws_handler_(httpd_req_t *request);
  static void ws_closed_(void *context);
  static esp_err_t pair_handler_(httpd_req_t *request);
  static esp_err_t identity_handler_(httpd_req_t *request);
};
}
