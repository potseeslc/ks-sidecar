#include "../../firmware/components/sidecar_runtime/message_guard.h"
#include <cassert>
#include <limits>
int main(){
  using namespace sidecar;
  assert(utf8_text("Hello\nworld",11));assert(!utf8_text("Hello",4));
  assert(utf8_text("\xf0\x9f\x8e\xb5",1));assert(!utf8_text("\xf0\x9f\x8e\xb5",0));
  assert(!utf8_text("\xc0\xaf",2));assert(!utf8_text("\xed\xa0\x80",1));
  assert(!utf8_text("\xf4\x90\x80\x80",1));assert(!utf8_text("\xe2\x82",2));
  assert(!utf8_text(std::string("a\0b",3),3));
  assert(json_budget("{\"answer\":\"a, b { c }\"}"));
  assert(json_budget("{\"answer\":\"\\\\u0000\"}")); // Literal backslash, not NUL.
  assert(!json_budget("{\"answer\":\"\\u0000\"}"));
  assert(!json_budget(std::string(17,'[')+std::string(17,']')));
  assert(!json_budget(std::string(20481,' ')));
  assert(!json_budget("{\"open\":\"unterminated}"));
  std::string wide="[0";for(int i=0;i<257;i++)wide+=",0";wide+="]";assert(!json_budget(wide));
  EnvelopeGuard gate;std::string a(32,'a'),b(32,'b');
  assert(!gate.accept(a,1));assert(!gate.hello(a,2,0));assert(!gate.hello("short",1,0));
  assert(!gate.hello(a,1,-1));assert(gate.hello(a,1,0));assert(!gate.hello(a,1,1));
  assert(!gate.accept(b,1));assert(!gate.accept(a,0));assert(gate.accept(a,1));
  assert(!gate.accept(a,1));assert(!gate.accept(a,1.5));
  assert(!gate.accept(a,std::numeric_limits<double>::infinity()));
  assert(!gate.accept(a,std::numeric_limits<double>::quiet_NaN()));
  assert(gate.accept(a,9007199254740991.0));assert(!gate.accept(a,9007199254740992.0));
  gate.reset();assert(!gate.accept(a,2));assert(gate.hello(b,1,0));assert(!gate.accept(a,3));
}
