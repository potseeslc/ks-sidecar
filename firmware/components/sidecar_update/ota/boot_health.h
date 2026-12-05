// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include "esphome/core/component.h"
#include "esphome/components/safe_mode/safe_mode.h"
#include "esphome/components/sidecar_runtime/sidecar_runtime.h"
#include "esphome/components/sidecar_runtime/boot_health_policy.h"
namespace esphome::sidecar_update {
class BootHealth : public Component {
 public:
  void set_runtime(sidecar_runtime::SidecarRuntime *runtime){runtime_=runtime;}
  void set_safe_mode(safe_mode::SafeModeComponent *safe){safe_=safe;}
  void setup() override;
  void loop() override;
 protected:
  sidecar_runtime::SidecarRuntime *runtime_{nullptr};
  safe_mode::SafeModeComponent *safe_{nullptr};
  sidecar::BootHealthPolicy policy_;
  bool pending_{false};
  std::string digest_;
};
}
