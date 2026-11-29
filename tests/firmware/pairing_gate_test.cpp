#include "../../firmware/components/sidecar_server/pairing_gate.h"
#include <cassert>
int main(){
  using sidecar::PairingGate;
  PairingGate gate;std::string a(64,'a'),b(64,'b');
  assert(!gate.claim(a,0));assert(!gate.approve(0));
  assert(gate.open(1));assert(!gate.claim("short",2));
  assert(gate.claim(a,3));assert(gate.claim(a,4));assert(!gate.claim(b,4));
  assert(!gate.authorized(a,5));assert(gate.approve(5));assert(!gate.authorized(b,6));
  assert(gate.authorized(a,6));assert(gate.finish(a,6));assert(!gate.finish(a,7));
  assert(!gate.open(8));gate.unpair();assert(gate.open(9));
  assert(gate.claim(b,10));assert(gate.approve(11));assert(!gate.authorized(b,120009));
  assert(gate.state(120009)==PairingGate::State::CLOSED);
  assert(gate.open(120010));for(int i=0;i<5;i++)assert(!gate.claim("bad",120011));
  assert(!gate.claim(a,120012));gate.cancel();assert(!gate.approve(120013));
  assert(gate.open(120014));assert(gate.claim(a,120015));gate.cancel();assert(!gate.authorized(a,120016));
}
