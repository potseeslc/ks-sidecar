// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include "esphome/core/component.h"
#include "esphome/components/sidecar_server/sidecar_server.h"
#include "esphome/components/sidecar_display/sidecar_display.h"
#include "message_guard.h"
#include "artwork_transfer.h"
#include "clock_policy.h"
#include "stored_menu.h"
#include "update_transfer.h"
#include <memory>
#include "esphome/core/preferences.h"
namespace esphome::sidecar_runtime {
class SidecarRuntime : public Component {
 public:
  ~SidecarRuntime();
  void setup() override;
  bool healthy_for_update(uint64_t now) const {return ready_&&layout_applied_&&server_->current_connection(generation_)&&now>=last_valid_frame_ms_&&now-last_valid_frame_ms_<10000;}
  bool forget_menu();
  std::string clock_text(uint64_t fallback) const;
  unsigned backlight_percent(uint64_t fallback) const;
  void set_boot_identity(const std::string &digest,const std::string &state){boot_digest_=digest;boot_state_=state;}
  void set_update_sink(sidecar::UpdateSink *sink){update_sink_=sink;update_=std::make_unique<sidecar::UpdateTransfer>(*sink);}
  void set_server(sidecar_server::SidecarServer *server){server_=server;}
  void set_display(sidecar_display::SidecarDisplay *display){display_=display;}
  void loop() override;
  std::string status_text() const {return update_&&update_->committed()?"Update verified - restart pending":update_&&update_->active()?"Receiving firmware update":!ready_?"Waiting for your Kiosk Satellite":menu_.pages().empty()?"Connected · no room pages":"Connected · tap Room controls";}
 protected:
  sidecar_server::SidecarServer *server_{nullptr};
  sidecar_display::SidecarDisplay *display_{nullptr};
  sidecar::UpdateSink *update_sink_{nullptr};
  std::unique_ptr<sidecar::UpdateTransfer> update_;
  sidecar::EnvelopeGuard guard_;
  sidecar::ClockPolicy clock_;
  struct StoredClock {uint32_t version{1};sidecar::ClockConfig config;};
  ESPPreferenceObject clock_preference_;
  sidecar::MenuModel menu_;
  ESPPreferenceObject menu_preference_;
  std::vector<sidecar::Page> cached_pages_;
  bool restore_menu_{true},layout_applied_{false};
  uint64_t last_valid_frame_ms_{0};
  bool save_menu_(const std::vector<sidecar::Page> &pages);
  uint64_t generation_{0},reply_sequence_{0};
  std::string boot_digest_,boot_state_{"unknown"};
  bool boot_requested_{false};
  bool ready_{false},config_ack_requested_{false},diagnostics_requested_{false};
  uint64_t last_loop_ms_{0},max_loop_gap_ms_{0},connections_{0},rejected_frames_{0};
  std::string session_,expected_art_;
  sidecar::ArtworkTransfer artwork_;
  uint8_t *artwork_pixels_{nullptr};
  bool artwork_supported_{false};
  void clear_artwork_();
  uint64_t pending_sequence_{9007199254740992ULL};
  bool reply_(const std::string &type,const std::string &session,const std::string &extra="");
  bool dispatch_(const std::string &message);
};
}
