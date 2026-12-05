// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include <cstdint>
#include <cmath>
#include <string>
#include <vector>
#include <set>
namespace sidecar {
struct Tile {std::string id,label,kind,value="Unavailable";bool available=false,active=false,can_brightness=false;double brightness=0;std::string target,icon,confirm_message,confirm_yes,confirm_no;unsigned confirm=0;uint32_t color=0x313131,active_color=0xFF8C00;};
struct Page {std::string id,title;std::vector<Tile> tiles;unsigned grid=0,saver=3,timeout=60;};
struct TileState {std::string id,value;bool available=false,active=false,can_brightness=false;double brightness=0;};
class MenuModel {
 public:
  void reset(){pages_.clear();revision_=0;}
  bool replace(uint64_t revision,const std::vector<Page> &pages){
    if(revision==0||revision<=revision_||revision>9007199254740991ULL||pages.size()>3)return false;
    for(size_t p=0;p<pages.size();p++){
      const auto &page=pages[p];
      if(page.id!="p"+std::to_string(p)||page.title.empty()||page.title.size()>128||page.tiles.size()>(page.grid? page.grid:6)|| (page.grid!=0&&(page.grid!=6&&page.grid!=9))||(page.grid&&page.tiles.size()!=page.grid)||page.saver>3||page.timeout<10||page.timeout>3600)return false;
      for(size_t t=0;t<page.tiles.size();t++){
        const auto &tile=page.tiles[t];
        if(tile.id!=page.id+"t"+std::to_string(t)||tile.label.empty()||tile.label.size()>128)return false;
        if(tile.kind!="toggle"&&tile.kind!="action"&&tile.kind!="media"&&tile.kind!="status"&&tile.kind!="empty"&&tile.kind!="subpage"&&tile.kind!="playback"&&tile.kind!="clock")return false;
        if(tile.confirm>3||tile.confirm_message.size()>256||tile.confirm_yes.size()>64||tile.confirm_no.size()>64)return false;
        if(tile.color>0xFFFFFF||tile.active_color>0xFFFFFF||tile.icon.size()>80||tile.target.size()>2)return false;
        if(tile.kind=="subpage"&&(tile.target.size()!=2||tile.target[0]!='p'||tile.target[1]<'0'||size_t(tile.target[1]-'0')>=pages.size()||tile.target==page.id))return false;
      }
    }
    pages_=pages;revision_=revision;
    for(auto &page:pages_)for(auto &tile:page.tiles){tile.value="Unavailable";tile.available=tile.active=tile.can_brightness=false;tile.brightness=0;}
    return true;
  }
  bool apply(uint64_t revision,const std::vector<TileState> &states){
    if(revision==0||revision!=revision_)return false;
    size_t count=0;std::set<std::string> ids;
    for(const auto &page:pages_)for(const auto &tile:page.tiles){ids.insert(tile.id);count++;}
    if(states.size()!=count)return false;
    // Validate the entire snapshot before mutating any visible state.
    for(const auto &state:states)if(state.value.size()>128||!std::isfinite(state.brightness)||state.brightness<0||state.brightness>100||ids.erase(state.id)!=1)return false;
    for(auto &page:pages_)for(auto &tile:page.tiles)for(const auto &state:states)if(tile.id==state.id){
      tile.value=state.value;tile.available=state.available;tile.active=state.available&&state.active;
      tile.can_brightness=state.available&&state.can_brightness&&tile.kind=="toggle";tile.brightness=state.brightness;
    }
    return true;
  }
  uint64_t revision()const{return revision_;}
  const std::vector<Page> &pages()const{return pages_;}
 private:
  uint64_t revision_{0};std::vector<Page> pages_;
};
}
