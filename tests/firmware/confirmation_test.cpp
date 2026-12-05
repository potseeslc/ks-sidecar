#include "../../firmware/components/sidecar_display/confirmation.h"
#include <cassert>
int main(){
 sidecar::Tile t;t.id="p0t8";t.kind="toggle";t.available=true;t.confirm=1;
 assert(sidecar::Confirmation::required(t,"on"));assert(sidecar::Confirmation::required(t,"brightness"));assert(!sidecar::Confirmation::required(t,"off"));
 t.confirm=2;assert(sidecar::Confirmation::required(t,"brightness",0));assert(!sidecar::Confirmation::required(t,"brightness",20));assert(sidecar::Confirmation::required(t,"off"));assert(!sidecar::Confirmation::required(t,"on"));
 t.confirm=3;assert(sidecar::Confirmation::required(t,"activate"));
 sidecar::Confirmation c;c.begin(t,"on",{},100);assert(c.valid(t,true,101));assert(!c.valid(t,false,101));assert(!c.valid(t,true,30100));
 t.active=true;assert(!c.valid(t,true,102));t.active=false;t.available=false;assert(!c.valid(t,true,102));t.available=true;t.id="p0t7";assert(!c.valid(t,true,102));
 c.clear();assert(!c.valid(t,true,102));
}
