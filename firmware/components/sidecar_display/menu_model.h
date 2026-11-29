// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include <cstdint>
#include <string>
#include <vector>
#include <set>
namespace sidecar {
struct Tile {std::string id,label,kind,value="Unavailable";bool available=false,active=false;};
struct Page {std::string id,title;std::vector<Tile> tiles;};
struct TileState {std::string id,value;bool available=false,active=false;};
class MenuModel {
 public:
  void reset(){pages_.clear();revision_=0;}
  bool replace(uint64_t revision,const std::vector<Page> &pages){
    if(revision==0||revision<=revision_||revision>9007199254740991ULL||pages.size()>3)return false;
    for(size_t p=0;p<pages.size();p++){
      const auto &page=pages[p];
      if(page.id!="p"+std::to_string(p)||page.title.empty()||page.title.size()>128||page.tiles.size()>6)return false;
      for(size_t t=0;t<page.tiles.size();t++){
        const auto &tile=page.tiles[t];
        if(tile.id!=page.id+"t"+std::to_string(t)||tile.label.empty()||tile.label.size()>128)return false;
        if(tile.kind!="toggle"&&tile.kind!="action"&&tile.kind!="media"&&tile.kind!="status")return false;
      }
    }
    pages_=pages;revision_=revision;
    for(auto &page:pages_)for(auto &tile:page.tiles){tile.value="Unavailable";tile.available=tile.active=false;}
    return true;
  }
  bool apply(uint64_t revision,const std::vector<TileState> &states){
    if(revision==0||revision!=revision_)return false;
    size_t count=0;std::set<std::string> ids;
    for(const auto &page:pages_)for(const auto &tile:page.tiles){ids.insert(tile.id);count++;}
    if(states.size()!=count)return false;
    // Validate the entire snapshot before mutating any visible state.
    for(const auto &state:states)if(state.value.size()>128||ids.erase(state.id)!=1)return false;
    for(auto &page:pages_)for(auto &tile:page.tiles)for(const auto &state:states)if(tile.id==state.id){
      tile.value=state.value;tile.available=state.available;tile.active=state.available&&state.active;
    }
    return true;
  }
  uint64_t revision()const{return revision_;}
  const std::vector<Page> &pages()const{return pages_;}
 private:
  uint64_t revision_{0};std::vector<Page> pages_;
};
}
