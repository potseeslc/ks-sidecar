// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#include "../../firmware/components/sidecar_runtime/clock_policy.h"
#include <cassert>
int main(){
  sidecar::ClockPolicy p;sidecar::ClockConfig c;
  const uint64_t midnight=1577836800;
  assert(p.text(0,0)=="--:--");assert(p.brightness(0,0)==100);
  c.nightEnabled=1;c.dayBrightness=70;c.nightBrightness=8;
  assert(p.configure(c));
  assert(p.text(midnight,0)=="12:00 AM");assert(p.text(midnight+43200,0)=="12:00 PM");
  assert(p.night(midnight+22*3600,0));assert(p.night(midnight+6*3600-1,0));
  assert(!p.night(midnight+6*3600,0));assert(!p.night(midnight+22*3600-1,0));
  c.format24=1;c.offset=-7*3600;assert(p.update(midnight+7*3600,c,100));
  assert(p.text(0,100)=="00:00");assert(p.text(0,60100)=="00:01");assert(p.brightness(0,100)==8);
  auto bad=c;bad.dayBrightness=0;assert(!p.update(midnight+43200,bad,100));
  assert(p.text(0,100)=="00:00");assert(!p.update(0,c,100));
  c.start=60;c.end=120;assert(p.configure(c));
  assert(p.night(0,3600100));assert(!p.night(0,7200100));
  c.start=c.end;assert(p.configure(c));assert(!p.night(0,3600100));
  c.offset=50401;assert(!p.configure(c));
}
