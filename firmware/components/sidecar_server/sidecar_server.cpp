// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#include "sidecar_server.h"
#include "esphome/components/wifi/wifi_component.h"
#include "esphome/core/log.h"
#include <cstring>
namespace esphome::sidecar_server {
void SidecarServer::loop() {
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
  if(httpd_register_uri_handler(server_,&route)!=ESP_OK){on_shutdown();mark_failed();}
}
esp_err_t SidecarServer::identity_handler_(httpd_req_t *request) {
  auto *self=static_cast<SidecarServer*>(request->user_ctx);
  std::string body="{\"product\":\"ks-sidecar\",\"protocol\":1,\"pairing_available\":false,\"fingerprint\":\""+self->identity_->fingerprint()+"\"}";
  httpd_resp_set_type(request,"application/json");
  httpd_resp_set_hdr(request,"Cache-Control","no-store");
  return httpd_resp_send(request,body.data(),body.size());
}
void SidecarServer::on_shutdown(){if(server_){httpd_ssl_stop(server_);server_=nullptr;}}
}
