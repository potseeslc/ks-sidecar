#include "../../firmware/components/sidecar_display/view_policy.h"
#include <cassert>
int main(){
  using sidecar::ViewPolicy;using View=ViewPolicy::View;
  ViewPolicy p;
  p.music(true,true,0);assert(!p.voice("turn-a",true));assert(p.view(2)==View::CLOCK);
  p.connected(true);p.music(true,true,0);assert(p.view(3)==View::MUSIC);
  p.interact(4);assert(p.view(5)==View::MENU);
  assert(p.voice("turn-a",true));assert(p.view(6)==View::VOICE);
  // Frequent artwork/music metadata refreshes cannot steal the voice layer.
  for(int i=0;i<100;i++){p.music(true,i%2==0,7+i);assert(p.view(7+i)==View::VOICE);}
  p.music(true,true,0);p.dismiss();assert(p.view(108)==View::MENU);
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
  // Explicit music navigation works while paused, still yields to voice, and
  // cannot leak across disconnect. Opening controls clears that explicit mode.
  p.open_music(70001);assert(p.view(70001)==View::MUSIC);
  p.music(false,false,70002);assert(p.view(70002)==View::MUSIC);
  assert(p.voice("turn-d",true));assert(p.view(70003)==View::VOICE);
  p.voice("turn-d",false);assert(p.view(70004)==View::MUSIC);
  p.interact(70005);assert(p.view(70006)==View::MENU);
  assert(p.view(100005)==View::CLOCK);
  p.open_music(70001);p.connected(false);assert(p.view(100006)==View::CLOCK);
  p.open_music(70001);assert(p.view(100007)==View::CLOCK);
  ViewPolicy paused;paused.connected(true);
  paused.music(true,true,100);assert(paused.view(100000)==View::MUSIC);
  paused.music(true,false,100001);
  assert(paused.view(160000)==View::MUSIC);
  paused.music(true,false,150000); // metadata refresh does not reset timeout
  assert(paused.view(160001)==View::CLOCK);
  paused.open_music(170000);assert(paused.view(229999)==View::MUSIC);
  assert(paused.view(230000)==View::CLOCK);
  paused.music(true,true,240000);assert(paused.view(999999)==View::MUSIC);
  paused.music(true,false,1000000);assert(paused.view(1060000)==View::CLOCK);
  paused.voice("answer",true);assert(paused.view(1060001)==View::VOICE);
  paused.voice("answer",false);assert(paused.view(1060002)==View::CLOCK);
  paused.interact(1060003);assert(paused.view(1060004)==View::MENU);
  assert(paused.view(1090003)==View::CLOCK);
  ViewPolicy optional;optional.connected(true);optional.configure(0,10);
  optional.music(true,true,0);assert(optional.view(999999)==View::MENU);
  optional.open_music(1000000);assert(optional.view(1000001)==View::MUSIC);
  assert(optional.view(1010000)==View::MENU);
  optional.configure(1,10);optional.interact(1020000);
  assert(optional.view(1029999)==View::MENU);assert(optional.view(1030000)==View::CLOCK);
  optional.voice("question",true);assert(optional.view(1040000)==View::VOICE);
}
