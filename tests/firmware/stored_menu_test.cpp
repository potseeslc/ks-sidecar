// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#include "../../firmware/components/sidecar_runtime/stored_menu.h"
#include <cassert>
int main(){
  sidecar::StoredMenu saved;
  sidecar::Tile tile;tile.id="p0t0";tile.label="Lamp";tile.kind="toggle";tile.value="On";tile.available=true;
  sidecar::Page page;page.id="p0";page.title="Room";page.tiles={tile};
  assert(saved.encode({page}));std::vector<sidecar::Page> out;assert(saved.decode(out));
  assert(out[0].tiles[0].label=="Lamp"&&!out[0].tiles[0].available&&out[0].tiles[0].value=="Unavailable");
  auto bad=saved;bad.count=4;assert(!bad.decode(out));assert(out[0].title=="Room");
  bad=saved;bad.pages[0].tiles[0].kind=99;assert(!bad.decode(out));
  bad=saved;std::memset(bad.pages[0].title,'x',129);assert(!bad.decode(out));
  bad=saved;bad.pages[0].title[0]=char(0xff);assert(!bad.decode(out));
  bad=saved;bad.version=99;assert(!bad.decode(out));
  assert(saved.encode({}));assert(saved.decode(out)&&out.empty());
  page.grid=9;page.saver=0;page.timeout=15;page.tiles.clear();
  for(int i=0;i<9;i++){tile.id="p0t"+std::to_string(i);tile.color=0x123456;page.tiles.push_back(tile);}
  assert(saved.encode({page}));assert(saved.decode(out));
  assert(out[0].grid==9&&out[0].saver==0&&out[0].timeout==15&&out[0].tiles[8].color==0x123456);
  bad=saved;bad.pages[0].grid=6;assert(!bad.decode(out));
}
