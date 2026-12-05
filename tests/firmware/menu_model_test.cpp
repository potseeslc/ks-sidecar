#include "../../firmware/components/sidecar_display/menu_model.h"
#include <cassert>
int main(){
  sidecar::MenuModel model;std::vector<sidecar::Page> pages;
  std::vector<sidecar::TileState> states;
  for(int p=0;p<3;p++){
    sidecar::Page page;page.id="p"+std::to_string(p);page.title="Room";
    for(int t=0;t<6;t++){
      sidecar::Tile tile;tile.id=page.id+"t"+std::to_string(t);tile.label="Light";tile.kind="toggle";
      page.tiles.push_back(tile);states.push_back({tile.id,"On",true,true});
    }
    pages.push_back(page);
  }
  assert(model.replace(1,pages));assert(model.apply(1,states));
  assert(model.pages()[2].tiles[5].active);
  auto invalid=states;invalid.back().id="unknown";assert(!model.apply(1,invalid));
  assert(model.pages()[2].tiles[5].active); // Rejected snapshot didn't partially mutate.
  invalid=states;invalid[0].active=false;invalid.back().id=invalid[0].id;
  assert(!model.apply(1,invalid));assert(model.pages()[0].tiles[0].active);
  assert(!model.replace(1,pages));assert(!model.apply(2,states));
  auto extra=pages;extra.push_back(pages[0]);assert(!model.replace(2,extra));
  extra=pages;extra[0].tiles.push_back(extra[0].tiles[0]);assert(!model.replace(2,extra));
  extra=pages;extra[0].tiles[0].kind="shell";assert(!model.replace(2,extra));
  assert(model.replace(2,pages));assert(!model.pages()[0].tiles[0].available);
  states[0].available=false;states[0].active=true;assert(model.apply(2,states));assert(!model.pages()[0].tiles[0].active);
  states[1].can_brightness=true;states[1].brightness=35;assert(model.apply(2,states));
  assert(model.pages()[0].tiles[1].can_brightness&&model.pages()[0].tiles[1].brightness==35);
  invalid=states;invalid[1].brightness=101;assert(!model.apply(2,invalid));
  assert(model.pages()[0].tiles[1].brightness==35);
  model.reset();assert(!model.apply(2,states));assert(model.replace(1,{}));assert(model.apply(1,{}));
}
