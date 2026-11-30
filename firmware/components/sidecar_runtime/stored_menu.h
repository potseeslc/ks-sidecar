// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include "../sidecar_display/menu_model.h"
#include "message_guard.h"
#include <cstring>
namespace sidecar {
// Fixed-size NVS record. Contains display labels only, never entity IDs or states.
struct StoredMenu {
  uint32_t version{1};uint8_t count{0};
  struct TileRecord {char label[129]{};uint8_t kind{0};};
  struct PageRecord {char title[129]{};uint8_t count{0};TileRecord tiles[6]{};} pages[3]{};
  bool same(const StoredMenu &other)const{return version==other.version&&count==other.count&&std::memcmp(pages,other.pages,sizeof(pages))==0;}
  static const char *kind(uint8_t n){return n==0?"toggle":n==1?"action":n==2?"media":n==3?"status":nullptr;}
  bool encode(const std::vector<Page> &source){
    MenuModel valid;if(!valid.replace(1,source))return false;
    *this=StoredMenu{};count=source.size();
    for(size_t p=0;p<source.size();++p){
      std::memcpy(pages[p].title,source[p].title.c_str(),source[p].title.size()+1);
      pages[p].count=source[p].tiles.size();
      for(size_t t=0;t<source[p].tiles.size();++t){
        const auto &tile=source[p].tiles[t];auto &out=pages[p].tiles[t];
        std::memcpy(out.label,tile.label.c_str(),tile.label.size()+1);
        out.kind=tile.kind=="toggle"?0:tile.kind=="action"?1:tile.kind=="media"?2:3;
      }
    }
    return true;
  }
  bool decode(std::vector<Page> &out)const{
    if(version!=1||count>3)return false;
    std::vector<Page> parsed;
    for(size_t p=0;p<count;++p){
      const auto &saved=pages[p];size_t length=strnlen(saved.title,sizeof(saved.title));
      if(saved.count>6||length==sizeof(saved.title)||!utf8_text(std::string(saved.title,length),32))return false;
      Page page;page.id="p"+std::to_string(p);page.title.assign(saved.title,length);
      for(size_t t=0;t<saved.count;++t){
        const auto &record=saved.tiles[t];length=strnlen(record.label,sizeof(record.label));
        if(!kind(record.kind)||length==sizeof(record.label)||!utf8_text(std::string(record.label,length),32))return false;
        Tile tile;tile.id=page.id+"t"+std::to_string(t);tile.label.assign(record.label,length);tile.kind=kind(record.kind);
        page.tiles.push_back(std::move(tile));
      }
      parsed.push_back(std::move(page));
    }
    MenuModel valid;if(!valid.replace(1,parsed))return false;out=std::move(parsed);return true;
  }
};
static_assert(sizeof(StoredMenu)<3072,"Keep the cached menu bounded");
}
