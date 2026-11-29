#include "../../firmware/components/sidecar_runtime/sidecar_runtime.h"
#include <cassert>
using namespace esphome;
struct Fixture {
  sidecar_server::SidecarServer server;sidecar_display::SidecarDisplay display;sidecar_runtime::SidecarRuntime runtime;
  Fixture(){runtime.set_server(&server);runtime.set_display(&display);}
  void send(const std::string &s){server.frames.push_back(s);runtime.loop();}
  void hello(){send(R"({"type":"hello","session":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","sequence":0,"protocol":1})");}
};
std::string message(const std::string &fields){return "{\"session\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\",\"sequence\":1,"+fields+"}";}
int main(){
  Fixture handshake;handshake.hello();
  assert(handshake.server.replies.size()==1);
  assert(handshake.server.replies.front().find("\"sequence\":0")!=std::string::npos);
  assert(handshake.server.replies.front().find("\"capabilities\":[\"voice\",\"music_text\"]")!=std::string::npos);
  handshake.send(message(R"("type":"heartbeat")"));
  assert(handshake.server.replies.size()==2);
  assert(handshake.server.replies.back().find("\"sequence\":1")!=std::string::npos);
  Fixture blocked;blocked.server.writable=false;blocked.hello();
  assert(blocked.server.rejected&&!blocked.display.connected);
  Fixture good;good.hello();assert(good.display.connected);
  auto voice=message(R"("type":"voice","turn":"t1","speaker":"Guest","command":"Hello","answer":"World","active":true)");
  good.send(voice);assert(good.display.voices==1&&good.display.answer=="World");
  good.send(voice);assert(good.server.rejected&&!good.display.connected); // replay
  Fixture early;early.send(voice);assert(early.server.rejected&&early.display.voices==0);
  for(const auto &bad:{
    message(R"("type":"music","title":"A","artist":"B","playing":"true")"),
    message(R"("type":"music","type":"heartbeat","title":"A","artist":"B","playing":true)"),
    message(R"("type":"music","ti\u0074le":"A","title":"B","artist":"C","playing":true)"),
    message(R"("type":"music","title":"A\u0000hidden","artist":"B","playing":true)"),
    message(R"("type":"music","title":"A","artist":"B","playing":true)")+" trailing",
    message(R"("type":"music","title":"A","artist":"B","playing":true,"extra":{"x":1,"x":2})")
  }){
    Fixture f;f.hello();f.send(bad);assert(f.server.rejected&&f.display.music==0);
  }
  Fixture music;music.hello();music.send(message(R"("type":"music","title":"A","artist":"B","playing":true)"));
  assert(music.display.music==1&&!music.server.rejected);
  music.server.generation=0;music.runtime.loop();assert(!music.display.connected);
  music.server.generation=2;music.send(voice);assert(music.server.rejected); // fresh hello required
}
