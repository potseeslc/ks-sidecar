#include "../../firmware/components/sidecar_server/frame_inbox.h"
#include <cassert>
int main(){
  sidecar::FrameInbox q;uint64_t received=0;std::string frame;
  assert(!q.push(0,"unauthenticated"));
  auto first=q.connect();assert(!q.push(first,""));
  assert(!q.push(first,std::string(q.MAX_FRAME+1,'x')));
  assert(q.push(first,std::string(q.MAX_FRAME,'x')));
  assert(!q.push(first,std::string(q.MAX_BYTES-q.MAX_FRAME+1,'x')));
  assert(q.push(first,std::string(q.MAX_BYTES-q.MAX_FRAME,'y')));
  assert(!q.push(first,"overflow"));assert(q.pop(received,frame));
  assert(received==first&&frame.size()==q.MAX_FRAME);
  q.disconnect();assert(!q.pop(received,frame));assert(!q.current(first));
  auto next=q.connect();assert(next!=first);assert(!q.push(first,"old connection"));
  for(size_t i=0;i<q.MAX_FRAMES;i++)assert(q.push(next,"small"));
  assert(!q.push(next,"too many"));
  for(size_t i=0;i<q.MAX_FRAMES;i++){assert(q.pop(received,frame));assert(received==next&&frame=="small");}
  assert(!q.pop(received,frame));
}
