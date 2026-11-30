#pragma once
namespace esphome {
inline unsigned reboots=0;
struct Application {void safe_reboot(){++reboots;}};
inline Application App;
}
