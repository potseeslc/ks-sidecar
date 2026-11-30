#include "../../firmware/components/sidecar_runtime/artwork_transfer.h"
#include <cassert>
#include <vector>
int main(){
  using sidecar::ArtworkTransfer;ArtworkTransfer transfer;std::vector<uint8_t> data(ArtworkTransfer::BYTES,0);
  std::string id(64,'a'),chunk(ArtworkTransfer::CHUNK*2,'f');
  assert(!transfer.begin(id,data.data(),data.size()-1,0));
  assert(!transfer.begin(std::string(64,'A'),data.data(),data.size(),0));
  assert(transfer.begin(id,data.data(),data.size(),0));
  for(size_t offset=0;offset<data.size();offset+=ArtworkTransfer::CHUNK){
    size_t bytes=std::min(ArtworkTransfer::CHUNK,data.size()-offset);
    assert(transfer.append(id,offset,std::string(bytes*2,'f'),100));
  }
  assert(transfer.complete(14999)&&!transfer.complete(15000));
  for(auto byte:data)assert(byte==255);
  assert(transfer.begin(id,data.data(),data.size(),100));
  assert(!transfer.append(id,0,"ff",101)); // no undersized intermediate chunk
  assert(!transfer.complete(101)&&transfer.received()==0);
  assert(transfer.begin(id,data.data(),data.size(),100));
  assert(transfer.append(id,0,chunk,101));assert(!transfer.append(id,0,chunk,102)); // replay
  assert(transfer.begin(id,data.data(),data.size(),100));
  assert(!transfer.append(std::string(64,'b'),0,chunk,101)); // stale cover
  assert(transfer.begin(id,data.data(),data.size(),100));
  assert(!transfer.append(id,0,chunk,15100)); // bounded duration
  assert(transfer.begin(id,data.data(),data.size(),100));
  data[0]=12;chunk.back()='X';assert(!transfer.append(id,0,chunk,101)&&data[0]==12);
  transfer.reset();assert(transfer.id().empty()&&!transfer.complete(0));
}
