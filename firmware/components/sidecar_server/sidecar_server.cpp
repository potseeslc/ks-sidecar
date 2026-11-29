// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#include "sidecar_server.h"
#include "esphome/components/wifi/wifi_component.h"
#include "esphome/core/log.h"
#include <cstring>
#include <new>
#include "esp_random.h"
#include "esp_timer.h"
#include "mbedtls/sha256.h"
namespace esphome::sidecar_server {
static uint64_t now_ms(){return static_cast<uint64_t>(esp_timer_get_time()/1000);}
static bool valid_hex(const std::string &value){
  if(value.size()!=64)return false;
  for(char c:value)if(!((c>='0'&&c<='9')||(c>='a'&&c<='f')))return false;
  return true;
}
static std::string hex(const unsigned char *bytes,size_t size){
  const char *digits="0123456789abcdef";std::string result;result.reserve(size*2);
  for(size_t i=0;i<size;i++){result+=digits[bytes[i]>>4];result+=digits[bytes[i]&15];}return result;
}
void SidecarServer::setup(){
  preference_=global_preferences->make_preference<Credential>(0x4b534331UL,true);
  if(preference_.load(&credential_)&&credential_.version==1 &&
     credential_.token[64]==0&&valid_hex(credential_.token))gate_=sidecar::PairingGate(true);
  else std::memset(&credential_,0,sizeof(credential_));
}
void SidecarServer::open_pairing(){
  std::lock_guard<std::mutex> lock(mutex_);
  // A saved credential may outlive a timed-out delivery. Require physical
  // Forget before replacing it, including after an interrupted claim response.
  if(credential_.version!=1&&identity_->ready()&&gate_.open(now_ms()))claim_code_.clear();
}
void SidecarServer::approve_pairing(){
  std::lock_guard<std::mutex> lock(mutex_);
  const uint64_t approved_at=now_ms();
  if(gate_.state(approved_at)!=sidecar::PairingGate::State::PENDING)return;
  unsigned char token[32];esp_fill_random(token,sizeof(token));
  Credential next{};next.version=1;std::string encoded=hex(token,sizeof(token));
  std::memcpy(next.token,encoded.c_str(),65);
  // Persistence happens on ESPHome's main thread, before credential delivery.
  if(preference_.save(&next)&&global_preferences->sync()){
    // The physical approval was within the window. Flash latency must not
    // invalidate that decision while the mutex excludes other transitions.
    credential_=next;gate_.approve(approved_at);
  }
}
void SidecarServer::cancel_pairing(){
  std::lock_guard<std::mutex> lock(mutex_);
  // Once persisted, require explicit Forget rather than silently revoking access.
  if(credential_.version==1)return;
  gate_.cancel();claim_code_.clear();
}
void SidecarServer::forget_pairing(){
  int fd=-1;
  {
    std::lock_guard<std::mutex> lock(mutex_);Credential empty{};
    if(preference_.save(&empty)&&global_preferences->sync()){
      credential_=empty;gate_.unpair();claim_code_.clear();
      fd=connection_fd_;connection_closing_=true;inbox_.disconnect();outgoing_.clear();outgoing_bytes_=0;
    }
  }
  if(fd>=0&&server_)httpd_sess_trigger_close(server_,fd);
}
std::string SidecarServer::pairing_text(){
  std::lock_guard<std::mutex> lock(mutex_);
  if(!identity_->ready())return "Preparing panel identity...";
  auto state=gate_.state(now_ms());
  if(credential_.version==1&&state==sidecar::PairingGate::State::CLOSED)
    return "Pairing delivery expired.\nTap Forget host, then pair again.";
  if(state==sidecar::PairingGate::State::PAIRED)return "Paired to Kiosk Satellite\nWaiting for the host connection";
  std::string result="Certificate fingerprint\n";const auto &fp=identity_->fingerprint();
  for(size_t i=0;i<fp.size();i+=16)result+=fp.substr(i,16)+"\n";
  if(state==sidecar::PairingGate::State::PENDING)result+="Compare request: "+claim_code_+"\nThen tap Approve";
  else if(state==sidecar::PairingGate::State::APPROVED)result+="Approved. Finish on the host.";
  else if(state==sidecar::PairingGate::State::OPEN)result+="Pairing open for two minutes";
  else result+="Tap Pair to begin";
  return result;
}
void SidecarServer::loop() {
  int expired_fd=-1;
  {
    std::lock_guard<std::mutex> lock(mutex_);
    if(connection_fd_>=0&&!connection_closing_&&now_ms()-last_frame_ms_>=10000){
      expired_fd=connection_fd_;connection_closing_=true;inbox_.disconnect();outgoing_.clear();outgoing_bytes_=0;
    }
  }
  if(expired_fd>=0&&server_)httpd_sess_trigger_close(server_,expired_fd);
  bool schedule=false;
  {
    std::lock_guard<std::mutex> lock(mutex_);
    if(server_&&!work_scheduled_&&!outgoing_.empty()){
      work_scheduled_=true;schedule=true;
    }
  }
  if(schedule&&httpd_queue_work(server_,send_work_,this)!=ESP_OK){
    std::lock_guard<std::mutex> lock(mutex_);work_scheduled_=false;
  }
  if(attempted_||!identity_->ready()||!wifi::global_wifi_component->is_connected())return;
  attempted_=true;
  httpd_ssl_config_t config=HTTPD_SSL_CONFIG_DEFAULT();
  config.port_secure=8443;
  config.httpd.stack_size=8192;
  config.httpd.max_open_sockets=2;
  config.httpd.lru_purge_enable=true;
  config.httpd.recv_wait_timeout=3;
  config.httpd.send_wait_timeout=3;
  config.servercert=reinterpret_cast<const unsigned char*>(identity_->certificate());
  config.servercert_len=std::strlen(identity_->certificate())+1;
  config.prvtkey_pem=reinterpret_cast<const unsigned char*>(identity_->private_key());
  config.prvtkey_len=std::strlen(identity_->private_key())+1;
  if(httpd_ssl_start(&server_,&config)!=ESP_OK){mark_failed();ESP_LOGE("sidecar_server","TLS listener failed");return;}
  httpd_uri_t route{};route.uri="/identity";route.method=HTTP_GET;
  route.handler=identity_handler_;route.user_ctx=this;
  if(httpd_register_uri_handler(server_,&route)!=ESP_OK){on_shutdown();mark_failed();return;}
  route.uri="/pair/request";route.method=HTTP_POST;route.handler=pair_handler_;
  if(httpd_register_uri_handler(server_,&route)!=ESP_OK){on_shutdown();mark_failed();return;}
  route.uri="/pair/claim";
  if(httpd_register_uri_handler(server_,&route)!=ESP_OK){on_shutdown();mark_failed();return;}
  route.uri="/sidecar";route.method=HTTP_GET;route.handler=ws_handler_;
  route.is_websocket=true;route.handle_ws_control_frames=true;
  route.ws_pre_handshake_cb=ws_auth_;
  if(httpd_register_uri_handler(server_,&route)!=ESP_OK){on_shutdown();mark_failed();}
}
esp_err_t SidecarServer::identity_handler_(httpd_req_t *request) {
  auto *self=static_cast<SidecarServer*>(request->user_ctx);
  bool available;
  {std::lock_guard<std::mutex> lock(self->mutex_);auto state=self->gate_.state(now_ms());
   available=state==sidecar::PairingGate::State::OPEN||state==sidecar::PairingGate::State::PENDING;}
  std::string body="{\"product\":\"ks-sidecar\",\"protocol\":1,\"pairing_available\":"+std::string(available?"true":"false")+",\"fingerprint\":\""+self->identity_->fingerprint()+"\"}";
  httpd_resp_set_type(request,"application/json");
  httpd_resp_set_hdr(request,"Cache-Control","no-store");
  return httpd_resp_send(request,body.data(),body.size());
}
esp_err_t SidecarServer::pair_handler_(httpd_req_t *request){
  auto *self=static_cast<SidecarServer*>(request->user_ctx);
  // Small fixed-size body; no JSON parser or attacker-selected allocation.
  if(request->content_len!=64)return httpd_resp_send_err(request,HTTPD_400_BAD_REQUEST,"Invalid claim");
  char buffer[64];size_t read=0;uint64_t deadline=now_ms()+3000;
  while(read<sizeof(buffer)){
    int n=httpd_req_recv(request,buffer+read,sizeof(buffer)-read);
    if(n<=0||now_ms()>deadline)return ESP_FAIL;
    read+=static_cast<size_t>(n);
  }
  std::string claim(buffer,sizeof(buffer));
  if(!valid_hex(claim))return httpd_resp_send_err(request,HTTPD_400_BAD_REQUEST,"Invalid claim");
  const bool requesting=std::strcmp(request->uri,"/pair/request")==0;
  // Calculate the display code before changing policy state. A crypto failure
  // must not leave a pending claim that the person cannot compare.
  std::string code;
  if(requesting){
    unsigned char hash[32];
    if(mbedtls_sha256(reinterpret_cast<const unsigned char*>(claim.data()),claim.size(),hash,0)!=0)return ESP_FAIL;
    code=hex(hash,6);
  }
  std::string response;
  const char *error=nullptr;
  httpd_err_code_t error_status=HTTPD_403_FORBIDDEN;
  {
    std::lock_guard<std::mutex> lock(self->mutex_);uint64_t now=now_ms();
    if(now-self->last_request_<500){
      error="Please wait";error_status=HTTPD_400_BAD_REQUEST;
    } else {
      self->last_request_=now;
      if(requesting){
        if(!self->gate_.claim(claim,now))error="Pairing closed or busy";
        else {
          self->claim_code_=code;
          response="{\"request_code\":\""+code+"\"}";
        }
      } else {
        if(self->credential_.version!=1||!self->gate_.finish(claim,now))
          error="Physical approval required";
        else response="{\"credential\":\""+std::string(self->credential_.token)+"\"}";
      }
    }
  }
  // Socket writes can block until send_wait_timeout. Never hold the UI/policy
  // mutex while sending either successful replies or rejections.
  if(error)return httpd_resp_send_err(request,error_status,error);
  httpd_resp_set_type(request,"application/json");httpd_resp_set_hdr(request,"Cache-Control","no-store");
  return httpd_resp_send(request,response.data(),response.size());
}
bool SidecarServer::take_frame(uint64_t &generation,std::string &frame){
  std::lock_guard<std::mutex> lock(mutex_);return inbox_.pop(generation,frame);
}
bool SidecarServer::current_connection(uint64_t generation){
  std::lock_guard<std::mutex> lock(mutex_);return inbox_.current(generation);
}
uint64_t SidecarServer::active_connection(){
  std::lock_guard<std::mutex> lock(mutex_);
  return inbox_.current(connection_generation_)?connection_generation_:0;
}
void SidecarServer::reject_connection(uint64_t generation){
  int fd=-1;
  {
    std::lock_guard<std::mutex> lock(mutex_);
    if(inbox_.current(generation)){
      fd=connection_fd_;connection_closing_=true;inbox_.disconnect();outgoing_.clear();outgoing_bytes_=0;
    }
  }
  if(fd>=0&&server_)httpd_sess_trigger_close(server_,fd);
}
bool SidecarServer::send_text(uint64_t generation,const std::string &message){
  std::lock_guard<std::mutex> lock(mutex_);
  if(!inbox_.current(generation)||message.empty()||message.size()>4096||
     outgoing_.size()>=4||message.size()>16384-outgoing_bytes_)return false;
  outgoing_.push_back({generation,message});outgoing_bytes_+=message.size();return true;
}
void SidecarServer::send_work_(void *opaque){
  auto *self=static_cast<SidecarServer*>(opaque);Reply reply;int fd=-1;
  {
    std::lock_guard<std::mutex> lock(self->mutex_);
    if(!self->outgoing_.empty()){
      reply=std::move(self->outgoing_.front());self->outgoing_.pop_front();
      self->outgoing_bytes_-=reply.text.size();
      if(self->inbox_.current(reply.generation))fd=self->connection_fd_;
    }
  }
  // This callback runs on the HTTP server task. Socket writes never block LVGL
  // or hold its shared mutex. The socket slot stays reserved until close cleanup.
  if(fd>=0){
    httpd_ws_frame_t frame{};frame.type=HTTPD_WS_TYPE_TEXT;
    frame.payload=reinterpret_cast<uint8_t*>(reply.text.data());frame.len=reply.text.size();
    if(httpd_ws_send_frame_async(self->server_,fd,&frame)!=ESP_OK)self->reject_connection(reply.generation);
  }
  {std::lock_guard<std::mutex> lock(self->mutex_);self->work_scheduled_=false;}
}
esp_err_t SidecarServer::ws_auth_(httpd_req_t *request){
  auto *self=static_cast<SidecarServer*>(request->user_ctx);
  // Reject before the HTTP upgrade, not after an unauthenticated WebSocket opens.
  // Exact header length prevents token truncation and attacker-sized allocation.
  char authorization[72]{};
  if(httpd_req_get_hdr_value_len(request,"Authorization")!=71||
     httpd_req_get_hdr_value_str(request,"Authorization",authorization,sizeof(authorization))!=ESP_OK||
     std::memcmp(authorization,"Bearer ",7)!=0)return ESP_FAIL;
  std::lock_guard<std::mutex> lock(self->mutex_);
  if(self->credential_.version!=1||self->connection_fd_>=0)return ESP_FAIL;
  volatile unsigned difference=0;
  for(size_t i=0;i<64;i++)difference=difference|static_cast<unsigned>(authorization[i+7]^self->credential_.token[i]);
  if(difference!=0)return ESP_FAIL;
  auto *context=new(std::nothrow) Connection{self,0};
  if(!context)return ESP_ERR_NO_MEM;
  context->generation=self->inbox_.connect();
  self->connection_generation_=context->generation;self->connection_closing_=false;
  self->connection_fd_=httpd_req_to_sockfd(request);self->last_frame_ms_=now_ms();
  request->sess_ctx=context;request->free_ctx=ws_closed_;
  return ESP_OK;
}
void SidecarServer::ws_closed_(void *opaque){
  auto *context=static_cast<Connection*>(opaque);
  if(!context)return;
  auto *self=context->owner;
  {
    std::lock_guard<std::mutex> lock(self->mutex_);
    if(self->connection_generation_==context->generation){
      self->connection_fd_=-1;self->connection_closing_=false;self->inbox_.disconnect();self->outgoing_.clear();self->outgoing_bytes_=0;
    }
  }
  delete context;
}
esp_err_t SidecarServer::ws_handler_(httpd_req_t *request){
  auto *self=static_cast<SidecarServer*>(request->user_ctx);
  auto *context=static_cast<Connection*>(request->sess_ctx);
  if(!context)return ESP_FAIL;
  {
    std::lock_guard<std::mutex> lock(self->mutex_);
    if(!self->inbox_.current(context->generation))return ESP_FAIL;
  }
  if(request->method==HTTP_GET)return ESP_OK;
  httpd_ws_frame_t frame{};
  if(httpd_ws_recv_frame(request,&frame,0)!=ESP_OK)return ESP_FAIL;
  // Reject declared size/opcode/fragmentation before allocating payload memory.
  if(!frame.final||frame.len>sidecar::FrameInbox::MAX_FRAME)return ESP_FAIL;
  if(frame.type==HTTPD_WS_TYPE_CLOSE)return ESP_FAIL;
  if(frame.type!=HTTPD_WS_TYPE_TEXT&&frame.type!=HTTPD_WS_TYPE_PING&&frame.type!=HTTPD_WS_TYPE_PONG)return ESP_FAIL;
  if(frame.type!=HTTPD_WS_TYPE_TEXT&&frame.len>125)return ESP_FAIL;
  std::string payload(frame.len,'\0');frame.payload=reinterpret_cast<uint8_t*>(payload.data());
  if(frame.len&&httpd_ws_recv_frame(request,&frame,frame.len)!=ESP_OK)return ESP_FAIL;
  {
    std::lock_guard<std::mutex> lock(self->mutex_);
    if(!self->inbox_.current(context->generation))return ESP_FAIL;
    self->last_frame_ms_=now_ms();
    if(frame.type==HTTPD_WS_TYPE_TEXT&&!self->inbox_.push(context->generation,std::move(payload)))return ESP_FAIL;
  }
  if(frame.type==HTTPD_WS_TYPE_PING){frame.type=HTTPD_WS_TYPE_PONG;return httpd_ws_send_frame(request,&frame);}
  return ESP_OK;
}
void SidecarServer::on_shutdown(){if(server_){httpd_ssl_stop(server_);server_=nullptr;}}
}
