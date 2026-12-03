#pragma once
#include <cstdint>
inline int64_t sidecar_test_time_us=1000000;
inline int64_t esp_timer_get_time(){return sidecar_test_time_us;}
