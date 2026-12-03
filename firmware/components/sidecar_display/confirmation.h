// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#pragma once
#include "menu_model.h"
#include <optional>
namespace sidecar {
struct Confirmation {
 std::string tile,action;std::optional<double> value;bool active=false;uint64_t expires=0;
 static bool required(const Tile &t,const std::string &action,std::optional<double> value={}){return t.confirm&&(action=="activate"||((action=="off"||(action=="brightness"&&value&&*value==0))?(t.confirm&2):(t.confirm&1)));}
 void clear(){tile.clear();action.clear();value.reset();expires=0;}
 void begin(const Tile &t,const std::string &a,std::optional<double> v,uint64_t now){tile=t.id;action=a;value=v;active=t.active;expires=now+30000;}
 bool valid(const Tile &t,bool connected,uint64_t now)const{return !tile.empty()&&tile==t.id&&connected&&t.available&&active==t.active&&now<expires;}
};
}
