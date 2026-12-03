#include "../../firmware/components/sidecar_display/activity_level.h"
#include <cassert>
#include <limits>
int main(){
  sidecar::ActivityLevel level;
  assert(level.value(0)==0);assert(!level.sample(-1,0));assert(!level.sample(1.1,0));
  assert(!level.sample(std::numeric_limits<double>::quiet_NaN(),0));
  assert(!level.sample(std::numeric_limits<double>::infinity(),0));
  assert(level.sample(1,100));assert(!level.sample(0,224));assert(level.value(224)==1);
  assert(level.sample(0.5,225));assert(level.value(475)==0.5);
  assert(level.value(725)==0.25);assert(level.value(975)==0);
  level.reset();assert(level.value(975)==0);assert(level.sample(0,976));
}
