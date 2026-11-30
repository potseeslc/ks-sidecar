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
  bad=saved;bad.pages[0].tiles[0].kind=4;assert(!bad.decode(out));
  bad=saved;std::memset(bad.pages[0].title,'x',129);assert(!bad.decode(out));
  bad=saved;bad.pages[0].title[0]=char(0xff);assert(!bad.decode(out));
  bad=saved;bad.version=2;assert(!bad.decode(out));
  assert(saved.encode({}));assert(saved.decode(out)&&out.empty());
}
