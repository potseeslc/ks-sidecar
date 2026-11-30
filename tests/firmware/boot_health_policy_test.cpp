#include "../../firmware/components/sidecar_runtime/boot_health_policy.h"
#include <cassert>
using Policy=sidecar::BootHealthPolicy;
using Decision=Policy::Decision;
int main(){
 Policy p;p.start(0);
 for(uint64_t t=0;t<60000;t+=1000)assert(p.observe(t,true)==Decision::WAIT);
 assert(p.observe(60000,true)==Decision::CONFIRM);
 assert(p.observe(999999,false)==Decision::CONFIRM);
 p.start(0);
 for(uint64_t t=0;t<=30000;t+=1000)assert(p.observe(t,true)==Decision::WAIT);
 assert(p.observe(31000,false)==Decision::WAIT);
 for(uint64_t t=32000;t<92000;t+=1000)assert(p.observe(t,true)==Decision::WAIT);
 assert(p.observe(92000,true)==Decision::CONFIRM);
 p.start(0);assert(p.observe(0,true)==Decision::WAIT);
 assert(p.observe(60000,true)==Decision::WAIT); // No single delayed loop can confirm.
 for(uint64_t t=61000;t<120000;t+=1000)assert(p.observe(t,true)==Decision::WAIT);
 assert(p.observe(120000,true)==Decision::CONFIRM);
 p.start(0);assert(p.observe(299999,false)==Decision::WAIT);
 assert(p.observe(300000,true)==Decision::ROLLBACK);
 assert(p.observe(300001,true)==Decision::ROLLBACK);
 p.start(1000);assert(p.observe(999,true)==Decision::ROLLBACK);
}
