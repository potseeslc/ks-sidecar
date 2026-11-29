#include "../../firmware/components/sidecar_display/view_policy.h"
#include <cassert>
int main(){
  using sidecar::ViewPolicy;using View=ViewPolicy::View;
  ViewPolicy p;
  p.music(true);assert(!p.voice("turn-a",true));assert(p.view(2)==View::CLOCK);
  p.connected(true);p.music(true);assert(p.view(3)==View::MUSIC);
  p.interact(4);assert(p.view(5)==View::MENU);
  assert(p.voice("turn-a",true));assert(p.view(6)==View::VOICE);
  // Frequent artwork/music metadata refreshes cannot steal the voice layer.
  for(int i=0;i<100;i++){p.music(i%2==0);assert(p.view(7+i)==View::VOICE);}
  p.music(true);p.dismiss();assert(p.view(108)==View::MENU);
  assert(!p.voice("turn-a",true));assert(p.view(109)==View::MENU);
  assert(p.voice("turn-b",true));assert(p.view(110)==View::VOICE);
  p.voice("turn-b",false);assert(p.view(30004)==View::MUSIC);
  assert(!p.voice(std::string(129,'x'),true));assert(p.view(30005)==View::MUSIC);
  p.voice("turn-c",true);p.connected(false);assert(p.view(30006)==View::CLOCK);
  p.interact(30006);assert(p.view(30006)==View::MENU); // Cached pages can be browsed offline.
  p.connected(false);
  // Reconnection needs a fresh snapshot; no stale music or voice is replayed.
  p.connected(true);assert(p.view(30007)==View::CLOCK);
  p.interact(40000);assert(p.view(69999)==View::MENU);assert(p.view(70000)==View::CLOCK);
}
