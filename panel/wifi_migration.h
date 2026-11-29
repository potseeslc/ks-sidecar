#pragma once
#include "esphome/core/preferences.h"
#include "esphome/core/helpers.h"
#include "esphome/components/wifi/wifi_component.h"
#include <cstring>
namespace companion {
// companion1's deployed config/version, verified against its saved build data.
// No credentials are compiled into firmware, logged, or removed from NVS.
static void migrate_wifi() {
  using esphome::wifi::SavedWifiSettings;
  auto stable = esphome::global_preferences->make_preference<SavedWifiSettings>(88491487UL, true);
  SavedWifiSettings settings{};
  if (stable.load(&settings) && settings.ssid[0]) return;
  constexpr uint32_t old_key = esphome::fnv1a_hash_extend(0x94a87459U, "2026.11.1");
  auto previous = esphome::global_preferences->make_preference<SavedWifiSettings>(old_key, true);
  if (previous.load(&settings) && settings.ssid[0] &&
      std::memchr(settings.ssid, 0, sizeof(settings.ssid)) &&
      std::memchr(settings.password, 0, sizeof(settings.password))) {
    if (stable.save(&settings)) esphome::global_preferences->sync();
  }
}
}
