// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include "esphome/core/component.h"
#include "esphome/components/sidecar_server/sidecar_server.h"
#include "esphome/components/sidecar_display/sidecar_display.h"
#include "message_guard.h"
namespace esphome::sidecar_runtime {
class SidecarRuntime : public Component {
 public:
  void set_server(sidecar_server::SidecarServer *server){server_=server;}
  void set_display(sidecar_display::SidecarDisplay *display){display_=display;}
  void loop() override;
 protected:
  sidecar_server::SidecarServer *server_{nullptr};
  sidecar_display::SidecarDisplay *display_{nullptr};
  sidecar::EnvelopeGuard guard_;
  uint64_t generation_{0},reply_sequence_{0};
  bool reply_(const std::string &type,const std::string &session,const std::string &extra="");
  bool dispatch_(const std::string &message);
};
}
