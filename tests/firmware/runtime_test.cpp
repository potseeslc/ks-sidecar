#include "../../firmware/components/sidecar_runtime/sidecar_runtime.h"
#include <cassert>
#include "esp_timer.h"
using namespace esphome;
struct Fixture {
  sidecar_server::SidecarServer server;sidecar_display::SidecarDisplay display;sidecar_runtime::SidecarRuntime runtime;
  Fixture(){runtime.set_server(&server);runtime.set_display(&display);runtime.setup();}
  void send(const std::string &s){server.frames.push_back(s);runtime.loop();}
  void hello(){send(R"({"type":"hello","session":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","sequence":0,"protocol":1})");}
};
std::string message(const std::string &fields){return "{\"session\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\",\"sequence\":1,"+fields+"}";}
struct UpdateBackend:sidecar::UpdateSink {
 size_t bytes=0;unsigned aborts=0,finishes=0,reboots=0;
 bool begin(size_t)override{bytes=0;return true;}
 bool write(const uint8_t *,size_t n)override{bytes+=n;return true;}
 bool finish(const std::string &)override{++finishes;return true;}
 void abort()override{++aborts;}
 void reboot()override{++reboots;}
};
std::string update_message(unsigned sequence,const std::string &fields){
 return "{\"session\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\",\"sequence\":"+std::to_string(sequence)+","+fields+"}";
}
void update_test(){
 const std::string config=R"("type":"config","revision":1,"pages":[])";
 const std::string begin=R"("type":"update_begin","board":"guition-esp32-s3-4848s040","protocol":1,"size":102400,"sha256":")"+std::string(64,'b')+"\"";
 {Fixture unavailable;unavailable.hello();unavailable.send(update_message(1,begin));assert(unavailable.server.rejected);}
 {UpdateBackend sink;Fixture f;f.runtime.set_update_sink(&sink);f.hello();
  assert(f.server.replies.front().find("signed_ota")!=std::string::npos);
  f.send(update_message(1,config));f.send(update_message(2,begin));assert(!f.display.connected);
  unsigned seq=3;
  for(size_t offset=0;offset<102400;offset+=4096){
   f.send(update_message(seq++,"\"type\":\"update_chunk\",\"offset\":"+std::to_string(offset)+",\"data\":\""+std::string(8192,'0')+"\""));
   assert(!f.server.rejected);
  }
  assert(sink.bytes==102400);f.send(update_message(seq++,R"("type":"update_finish")"));
  assert(sink.finishes==1&&f.server.replies.back().find("verified")!=std::string::npos);
  f.send(update_message(seq++,R"("type":"update_reboot")"));assert(sink.reboots==1&&!f.server.rejected);
 }
 {UpdateBackend sink;Fixture f;f.runtime.set_update_sink(&sink);f.hello();f.send(update_message(1,config));f.send(update_message(2,begin));
  f.server.generation=0;f.runtime.loop();assert(sink.aborts==1&&sink.finishes==0);}
 {UpdateBackend sink;Fixture f;f.runtime.set_update_sink(&sink);f.hello();f.send(update_message(1,config));f.send(update_message(2,begin));
  f.send(update_message(3,R"("type":"update_chunk","offset":0,"data":"zz")"));assert(f.server.rejected&&sink.aborts==1&&sink.bytes==0);}
 {UpdateBackend sink;Fixture f;f.runtime.set_update_sink(&sink);f.hello();f.send(update_message(1,config));f.send(update_message(2,begin));
  f.send(update_message(3,R"("type":"update_cancel")"));assert(sink.aborts==1&&!f.server.rejected&&f.display.connected);}
}
int main(){
  update_test();
  for(unsigned proposed: {0U,1U,2U,255U}){
    Fixture v;v.send("{\"type\":\"hello\",\"session\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\",\"sequence\":0,\"protocol\":1,\"minor\":"+std::to_string(proposed)+"}");
    assert(!v.server.rejected&&v.server.replies.front().find("\"minor\":"+std::to_string(std::min(1U,proposed)))!=std::string::npos);
  }
  for(const std::string proposed: {"-1","1.5","256","null","\"1\""}){
    Fixture v;v.send("{\"type\":\"hello\",\"session\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\",\"sequence\":0,\"protocol\":1,\"minor\":"+proposed+"}");assert(v.server.rejected);
  }
  Fixture handshake;handshake.hello();
  assert(handshake.server.replies.front().find("minor")==std::string::npos);
  assert(handshake.server.replies.size()==1);
  assert(handshake.server.replies.front().find("\"sequence\":0")!=std::string::npos);
  assert(handshake.server.replies.front().find("\"capabilities\":[\"voice\",\"music_text\",\"menus\",\"states\",\"levels\",\"music_controls\",\"config_ack\",\"clock\",\"layout_v2\",\"confirm_tiles\",\"art_rgb565\"]")!=std::string::npos);
  handshake.send(message(R"("type":"heartbeat")"));
  assert(handshake.server.replies.size()==2);
  assert(handshake.server.replies.back().find("\"sequence\":1")!=std::string::npos);
  assert(handshake.server.replies.back().find("diagnostics")==std::string::npos);
  Fixture diagnostic;
  diagnostic.send(R"({"type":"hello","session":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","sequence":0,"protocol":1,"capabilities":["diagnostics"]})");
  diagnostic.send(message(R"("type":"heartbeat")"));
  assert(diagnostic.server.replies.back().find("\"internal_free\":70000")!=std::string::npos);
  assert(diagnostic.server.replies.back().find("\"psram_free\":6000000")!=std::string::npos);
  assert(diagnostic.server.replies.back().find("\"connections\":1")!=std::string::npos);
  assert(diagnostic.server.replies.back().size()<1024);
  {UpdateBackend sink;Fixture boot;boot.runtime.set_update_sink(&sink);
   boot.runtime.set_boot_identity(std::string(64,'a'),"pending");
   boot.send(R"({"type":"hello","session":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","sequence":0,"protocol":1,"capabilities":["boot_identity"]})");
   boot.send(message(R"("type":"heartbeat")"));
   assert(boot.server.replies.back().find("\"boot_state\":\"pending\"")!=std::string::npos);
   boot.runtime.set_boot_identity(std::string(64,'a'),"valid");
   boot.send(update_message(2,R"("type":"heartbeat")"));
   assert(boot.server.replies.back().find("\"boot_state\":\"valid\"")!=std::string::npos);
   boot.server.generation=2;boot.runtime.loop();boot.hello();
   boot.send(message(R"("type":"heartbeat")"));
   assert(boot.server.replies.back().find("boot_state")==std::string::npos);
  }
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
  {Fixture custom;custom.hello();std::string pages="[";
   for(int p=0;p<3;p++){if(p)pages+=",";pages+="{\"id\":\"p"+std::to_string(p)+"\",\"title\":\"Room\",\"grid\":9,\"saver\":0,\"timeout\":20,\"tiles\":[";
    for(int t=0;t<9;t++){if(t)pages+=",";pages+="{\"id\":\"p"+std::to_string(p)+"t"+std::to_string(t)+"\",\"label\":\"Empty\",\"kind\":\"empty\",\"target\":\"\",\"icon\":\"\",\"color\":123,\"active_color\":456,\"confirm\":3,\"confirm_message\":\"Continue?\",\"confirm_yes\":\"Yes\",\"confirm_no\":\"No\"}";}pages+="]}";
   }pages+="]";custom.send(message("\"type\":\"config\",\"revision\":1,\"pages\":"+pages));assert(!custom.server.rejected&&custom.display.menu.pages()[2].tiles.size()==9);
  }
  Fixture rooms;rooms.hello();
  assert(!rooms.runtime.healthy_for_update(1000));
  auto config=message(R"("type":"config","revision":1,"pages":[{"id":"p0","title":"Game Room","tiles":[{"id":"p0t0","label":"Lights","kind":"toggle"}]}])");
  rooms.send(config);assert(!rooms.server.rejected&&rooms.display.menu.pages().size()==1);
  assert(rooms.runtime.healthy_for_update(1000));
  assert(!rooms.runtime.healthy_for_update(11000));
  assert(!rooms.runtime.healthy_for_update(999));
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

  // Actual SHA256 of a zero-filled 240x240 RGB565 raster, independently computed.
  const std::string artId="d8b443032200e143b1c49820b6d78c32d519553a3f63a38f48e8bc31da084f0a";
  auto envelope=[](int seq,const std::string &fields){return "{\"session\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\",\"sequence\":"+std::to_string(seq)+","+fields+"}";};
  auto musicArt=[&](int seq,const std::string &id){return envelope(seq,"\"type\":\"music\",\"title\":\"Track\",\"artist\":\"Artist\",\"playing\":true,\"art_id\":\""+id+"\"");};
  auto beginArt=[&](int seq,const std::string &id){return envelope(seq,"\"type\":\"art_begin\",\"format\":\"rgb565le\",\"width\":240,\"height\":240,\"id\":\""+id+"\"");};
  auto endArt=[&](int seq,const std::string &id){return envelope(seq,"\"type\":\"art_end\",\"id\":\""+id+"\"");};
  auto fillArt=[&](Fixture &f,int seq,const std::string &id){
    for(size_t offset=0;offset<240*240*2;offset+=8192){
      size_t bytes=std::min<size_t>(8192,240*240*2-offset);
      f.send(envelope(seq++,"\"type\":\"art_chunk\",\"id\":\""+id+"\",\"offset\":"+std::to_string(offset)+",\"data\":\""+std::string(bytes*2,'0')+"\""));
      assert(!f.server.rejected&&!f.display.art_visible);
    }
    return seq;
  };
  Fixture art;art.hello();art.send(musicArt(1,artId));art.send(beginArt(2,artId));
  int seq=fillArt(art,3,artId);art.send(endArt(seq++,artId));
  assert(!art.server.rejected&&art.display.covers==1&&art.display.art_visible);
  art.send(musicArt(seq++,""));assert(!art.display.art_visible);
  art.send(beginArt(seq++,artId));assert(art.server.rejected); // stale image after track clear
  Fixture badHash;badHash.hello();std::string wrong(64,'a');
  badHash.send(musicArt(1,wrong));badHash.send(beginArt(2,wrong));
  seq=fillArt(badHash,3,wrong);badHash.send(endArt(seq,wrong));
  assert(badHash.server.rejected&&badHash.display.covers==0);
  Fixture incomplete;incomplete.hello();incomplete.send(musicArt(1,artId));incomplete.send(beginArt(2,artId));
  incomplete.send(endArt(3,artId));assert(incomplete.server.rejected&&incomplete.display.covers==0);
  Fixture unavailable;unavailable.display.art_available=false;unavailable.hello();
  assert(unavailable.server.replies.front().find("art_rgb565")==std::string::npos);
  unavailable.send(musicArt(1,artId));unavailable.send(beginArt(2,artId));assert(unavailable.server.rejected);
  Fixture expiry;expiry.hello();expiry.send(musicArt(1,artId));expiry.send(beginArt(2,artId));
  seq=fillArt(expiry,3,artId);sidecar_test_time_us+=15000000;
  expiry.send(endArt(seq,artId));assert(expiry.server.rejected&&expiry.display.covers==0);

  Fixture media;media.hello();media.send(config);
  media.send(envelope(2,R"("type":"music","title":"Track","artist":"Artist","playing":false,"active":true,"available":true,"can_play":true,"can_pause":true,"can_previous":false,"can_next":true,"can_volume":true,"volume":0.4)"));
  assert(!media.server.rejected&&media.display.controls.active&&!media.display.controls.playing);
  media.display.tap_tile="music";media.display.tap_action="volume";media.display.tap_value=0.3;media.runtime.loop();
  assert(media.server.replies.back().find("\"tile\":\"music\"")!=std::string::npos);
  assert(media.server.replies.back().find("\"value\":0.300000")!=std::string::npos);
  const auto mediaCount=media.server.replies.size();
  media.display.tap_tile="music";media.display.tap_action="previous";media.runtime.loop();
  assert(media.server.replies.size()==mediaCount&&media.display.result=="unavailable");
  assert(!media.display.controls.allows("volume",std::optional<double>(1.1)));
  assert(!media.display.controls.allows("play",std::optional<double>(0.3)));

  Fixture dim;dim.hello();dim.send(config);
  dim.send(envelope(2,R"("type":"state","revision":1,"tiles":[{"id":"p0t0","value":"On","available":true,"active":true,"can_brightness":true,"brightness":50}])"));
  assert(!dim.server.rejected);
  dim.display.tap_tile="p0t0";dim.display.tap_action="brightness";dim.display.tap_value=35;dim.runtime.loop();
  assert(dim.server.replies.back().find("\"action\":\"brightness\"")!=std::string::npos);
  assert(dim.server.replies.back().find("\"value\":35.000000")!=std::string::npos);
  const auto dimCount=dim.server.replies.size();
  dim.display.tap_tile="p0t0";dim.display.tap_action="brightness";dim.display.tap_value=101;dim.runtime.loop();
  assert(dim.server.replies.size()==dimCount&&dim.display.result=="unavailable");
  Fixture badDim;badDim.hello();badDim.send(config);
  badDim.send(envelope(2,R"("type":"state","revision":1,"tiles":[{"id":"p0t0","value":"On","available":true,"active":true,"can_brightness":true,"brightness":101}])"));
  assert(badDim.server.rejected);

  Fixture acknowledged;
  acknowledged.send(R"({"type":"hello","session":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","sequence":0,"protocol":1,"capabilities":["config_ack"]})");
  acknowledged.send(config);
  assert(acknowledged.server.replies.size()==2&&acknowledged.server.replies.back().find("\"type\":\"config_ack\"")!=std::string::npos);
  assert(acknowledged.server.replies.back().find("\"revision\":1")!=std::string::npos);
  Fixture duplicateCaps;
  duplicateCaps.send(R"({"type":"hello","session":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","sequence":0,"protocol":1,"capabilities":["config_ack","config_ack"]})");
  assert(duplicateCaps.server.rejected);

  // Cached layout survives reboot; live states and action authority do not.
  Fixture savedMenu;savedMenu.hello();
  const auto menuBody=R"("type":"config","revision":1,"pages":[{"id":"p0","title":"Saved room","tiles":[{"id":"p0t0","label":"Lamp","kind":"toggle"}]}])";
  savedMenu.send(envelope(1,menuBody));assert(!savedMenu.server.rejected);
  const auto layoutWrites=preference_writes;
  Fixture restoredMenu;restoredMenu.server.generation=0;restoredMenu.runtime.loop();
  assert(restoredMenu.display.menu.pages().size()==1);
  assert(restoredMenu.display.menu.pages()[0].title=="Saved room");
  assert(!restoredMenu.display.connected&&!restoredMenu.display.menu.pages()[0].tiles[0].available);
  restoredMenu.server.generation=1;restoredMenu.hello();restoredMenu.send(envelope(1,menuBody));
  assert(preference_writes==layoutWrites); // identical reconnect config does not wear flash
  assert(restoredMenu.runtime.forget_menu());
  Fixture forgotten;forgotten.runtime.loop();assert(forgotten.display.menu.pages().empty());
  Fixture clock;
  clock.hello();
  const auto clockBody=R"("type":"clock","epoch":1796054400,"utc_offset":-25200,"format_24h":true,"brightness":70,"night_brightness":8,"night_enabled":true,"night_start":1320,"night_end":360)";
  auto beforeWrites=preference_writes;
  clock.send(envelope(1,clockBody));assert(!clock.server.rejected&&preference_writes==beforeWrites+1);
  clock.send(envelope(2,clockBody));assert(!clock.server.rejected&&preference_writes==beforeWrites+1);
  assert(clock.runtime.clock_text(0)=="09:00");assert(clock.runtime.backlight_percent(0)==70);
  clock.server.generation=0;clock.runtime.loop();sidecar_test_time_us+=60000000;
  assert(clock.runtime.clock_text(0)=="09:01"); // retained monotonic time while disconnected
  Fixture rebooted;assert(rebooted.runtime.clock_text(1796054400)=="09:00"); // saved offset/format, NTP fallback
}
