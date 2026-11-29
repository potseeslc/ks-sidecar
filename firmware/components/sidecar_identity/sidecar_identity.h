// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include "esphome/core/component.h"
#include "esphome/core/preferences.h"
#include <string>
namespace esphome::sidecar_identity {
class SidecarIdentity : public Component {
 public:
  void setup() override;
  void loop() override;
  bool ready() const { return ready_; }
  const std::string &fingerprint() const { return fingerprint_; }
  const char *certificate() const { return stored_.certificate; }
  const char *private_key() const { return stored_.key; }
 protected:
  struct Stored {
    uint32_t version;
    char key[1024];
    char certificate[2048];
  } stored_{};
  ESPPreferenceObject preference_;
  bool ready_{false};
  bool attempted_{false};
  std::string fingerprint_;
  bool generate_();
  bool validate_();
};
}
