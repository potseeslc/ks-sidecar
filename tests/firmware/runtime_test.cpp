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
  assert(handshake.server.replies.front().find("\"capabilities\":[\"voice\",\"music_text\",\"menus\",\"states\",\"levels\"]")!=std::string::npos);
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
  Fixture rooms;rooms.hello();
  auto config=message(R"("type":"config","revision":1,"pages":[{"id":"p0","title":"Game Room","tiles":[{"id":"p0t0","label":"Lights","kind":"toggle"}]}])");
  rooms.send(config);assert(!rooms.server.rejected&&rooms.display.menu.pages().size()==1);
  auto snapshot=message(R"("type":"state","revision":1,"tiles":[{"id":"p0t0","value":"On","available":true,"active":true}])");
  snapshot.replace(snapshot.find("\"sequence\":1"),12,"\"sequence\":2");
  rooms.send(snapshot);assert(!rooms.server.rejected);
  rooms.display.tap_tile="p0t0";rooms.display.tap_action="off";rooms.runtime.loop();
  assert(rooms.server.replies.back().find("\"type\":\"intent\"")!=std::string::npos);
  assert(rooms.server.replies.back().find("\"action\":\"off\"")!=std::string::npos);
  const auto count=rooms.server.replies.size();rooms.runtime.loop();assert(rooms.server.replies.size()==count);
  rooms.send(R"({"session":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","sequence":3,"type":"result","intent_sequence":0,"status":"failed"})");
  assert(rooms.display.result.empty()); // Wrong acknowledgement cannot resolve the pending tap.
  rooms.send(R"({"session":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","sequence":4,"type":"result","intent_sequence":1,"status":"accepted"})");
  assert(rooms.display.result=="accepted");
  rooms.display.tap_tile="p0t5";rooms.display.tap_action="off";rooms.runtime.loop();
  assert(rooms.server.replies.size()==count&&rooms.display.result=="unavailable");
  Fixture unknown;unknown.hello();unknown.send(message(R"("type":"state","revision":1,"tiles":[])"));assert(unknown.server.rejected);
  Fixture stale;stale.hello();stale.send(config);
  auto newerSequence=config;newerSequence.replace(newerSequence.find("\"sequence\":1"),12,"\"sequence\":2");
  stale.send(newerSequence);assert(stale.server.rejected); // Config revision may not repeat.
  Fixture level;level.hello();level.send(message(R"("type":"level","turn":"t1","value":0.5)"));assert(level.display.level_updates==1);
  Fixture badLevel;badLevel.hello();badLevel.send(message(R"("type":"level","turn":"t1","value":1.1)"));assert(badLevel.server.rejected&&badLevel.display.level_updates==0);
  Fixture music;music.hello();music.send(message(R"("type":"music","title":"A","artist":"B","playing":true)"));
  assert(music.display.music==1&&!music.server.rejected);
  music.server.generation=0;music.runtime.loop();assert(!music.display.connected);
  music.server.generation=2;music.send(voice);assert(music.server.rejected); // fresh hello required
}
