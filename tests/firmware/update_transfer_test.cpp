#include "../../firmware/components/sidecar_runtime/update_transfer.h"
#include <cassert>
#include <array>
struct Sink:sidecar::UpdateSink {
  int begins=0,writes=0,finishes=0,aborts=0;
  bool begin_ok=true,write_ok=true,finish_ok=true;
  bool begin(size_t)override{++begins;return begin_ok;}
  bool write(const uint8_t *,size_t)override{++writes;return write_ok;}
  bool finish(const std::string &digest)override{++finishes;assert(digest==std::string(64,'b'));return finish_ok;}
  void abort()override{++aborts;}
};
const std::string session(32,'a'),digest(64,'b'),board="guition-esp32-s3-4848s040";
constexpr size_t image=102400;
std::array<uint8_t,4096> chunk{};
bool begin(sidecar::UpdateTransfer &u,uint64_t now=0){return u.begin(session,board,1,image,digest,now);}
void fill(sidecar::UpdateTransfer &u){for(size_t i=0;i<image;i+=chunk.size())assert(u.append(session,i,chunk.data(),chunk.size(),100+i/4096));}
int main(){
  {Sink s;sidecar::UpdateTransfer u(s);
   assert(!u.begin(session,"wrong",1,image,digest,0));assert(!u.begin(session,board,2,image,digest,0));
   assert(!u.begin(session,board,1,image+1,digest,0));assert(!u.begin(session,board,1,0x700000,digest,0));
   assert(!u.begin("bad",board,1,image,digest,0));assert(!u.begin(session,board,1,image,"bad",0));assert(s.begins==0);
   assert(begin(u));assert(!begin(u));assert(s.begins==1&&s.aborts==0);
   assert(!u.append(std::string(32,'c'),0,chunk.data(),4096,1));assert(u.active());
   fill(u);assert(u.finish(session,200));assert(u.committed()&&!u.active());
   assert(!begin(u));assert(!u.finish(session,201));assert(s.finishes==1&&s.aborts==0);}
  {Sink s;sidecar::UpdateTransfer u(s);assert(begin(u));assert(!u.finish(session,1));assert(s.finishes==0&&s.aborts==1);}
  {Sink s;sidecar::UpdateTransfer u(s);assert(begin(u));assert(u.append(session,0,chunk.data(),4096,1));
   assert(!u.append(session,0,chunk.data(),4096,2));assert(s.writes==1&&s.aborts==1);}
  {Sink s;sidecar::UpdateTransfer u(s);assert(begin(u));assert(!u.append(session,0,chunk.data(),4097,1));assert(s.writes==0);}
  {Sink s;sidecar::UpdateTransfer u(s);assert(begin(u));u.tick(15000);assert(!u.active()&&s.aborts==1);}
  {Sink s;sidecar::UpdateTransfer u(s);assert(begin(u,100));u.tick(99);assert(!u.active());}
  {Sink s;sidecar::UpdateTransfer u(s);assert(begin(u));u.disconnected();assert(!u.finish(session,1));assert(s.aborts==1);assert(begin(u,2));}
  {Sink s;s.write_ok=false;sidecar::UpdateTransfer u(s);assert(begin(u));assert(!u.append(session,0,chunk.data(),4096,1));assert(s.aborts==1);}
  {Sink s;s.finish_ok=false;sidecar::UpdateTransfer u(s);assert(begin(u));fill(u);assert(!u.finish(session,200));assert(!u.committed()&&s.aborts==1);}
  {Sink s;s.begin_ok=false;sidecar::UpdateTransfer u(s);assert(!begin(u));assert(!u.active()&&s.aborts==1);}
  {Sink s;sidecar::UpdateTransfer u(s);assert(u.begin(session,board,1,4096*80,digest,0));
   for(size_t i=0;i<59;i++)assert(u.append(session,i*4096,chunk.data(),4096,(i+1)*10000));
   assert(!u.append(session,59*4096,chunk.data(),4096,600000));assert(s.aborts==1);}
  {Sink s;{sidecar::UpdateTransfer u(s);assert(begin(u));}assert(s.aborts==1);}
}
