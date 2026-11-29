// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
#include "sidecar_identity.h"
#include "esphome/components/wifi/wifi_component.h"
#include "esphome/core/log.h"
#include "esp_random.h"
#include "mbedtls/pk.h"
#include "mbedtls/x509_crt.h"
#include "mbedtls/sha256.h"
#include <cstring>

namespace esphome::sidecar_identity {
static int random_bytes(void *,unsigned char *out,size_t len) {esp_fill_random(out,len);return 0;}
struct Crypto {
  mbedtls_pk_context key;
  mbedtls_x509_crt parsed;
  mbedtls_x509write_cert writer;
  Crypto(){mbedtls_pk_init(&key);mbedtls_x509_crt_init(&parsed);mbedtls_x509write_crt_init(&writer);}
  ~Crypto(){mbedtls_x509write_crt_free(&writer);mbedtls_x509_crt_free(&parsed);mbedtls_pk_free(&key);}
};
void SidecarIdentity::setup() {
  // Stable preference independent of firmware build hash. Never touches Wi-Fi.
  preference_=global_preferences->make_preference<Stored>(0x4b534931UL,true);
}
void SidecarIdentity::loop() {
  if(attempted_ || !wifi::global_wifi_component->is_connected())return;
  // The RF subsystem is running, providing entropy to ESP-IDF's hardware RNG.
  attempted_=true;
  bool loaded=preference_.load(&stored_);
  if(loaded) {
    if(!validate_()){ESP_LOGE("sidecar_identity","Saved identity invalid; refusing automatic replacement");mark_failed();return;}
  } else {
    if(!generate_()||!validate_()||!preference_.save(&stored_)||!global_preferences->sync()) {
      ESP_LOGE("sidecar_identity","Identity initialization failed");mark_failed();return;
    }
  }
  ready_=true;
  ESP_LOGI("sidecar_identity","Persistent panel identity ready");
}
bool SidecarIdentity::generate_() {
  Crypto c;
  std::memset(&stored_,0,sizeof(stored_));
  if(mbedtls_pk_setup(&c.key,mbedtls_pk_info_from_type(MBEDTLS_PK_ECKEY))!=0)return false;
  if(mbedtls_ecp_gen_key(MBEDTLS_ECP_DP_SECP256R1,mbedtls_pk_ec(c.key),random_bytes,nullptr)!=0)return false;
  if(mbedtls_pk_write_key_pem(&c.key,reinterpret_cast<unsigned char*>(stored_.key),sizeof(stored_.key))!=0)return false;
  mbedtls_x509write_crt_set_version(&c.writer,MBEDTLS_X509_CRT_VERSION_3);
  mbedtls_x509write_crt_set_md_alg(&c.writer,MBEDTLS_MD_SHA256);
  mbedtls_x509write_crt_set_subject_key(&c.writer,&c.key);
  mbedtls_x509write_crt_set_issuer_key(&c.writer,&c.key);
  unsigned char serial[16];random_bytes(nullptr,serial,sizeof(serial));serial[0]=(serial[0]&0x7f)|1;
  if(mbedtls_x509write_crt_set_serial_raw(&c.writer,serial,sizeof(serial))!=0 ||
     mbedtls_x509write_crt_set_subject_name(&c.writer,"CN=KS Sidecar")!=0 ||
     mbedtls_x509write_crt_set_issuer_name(&c.writer,"CN=KS Sidecar")!=0 ||
     mbedtls_x509write_crt_set_validity(&c.writer,"20200101000000","20991231235959")!=0 ||
     mbedtls_x509write_crt_set_basic_constraints(&c.writer,0,-1)!=0 ||
     mbedtls_x509write_crt_set_key_usage(&c.writer,MBEDTLS_X509_KU_DIGITAL_SIGNATURE)!=0)return false;
  if(mbedtls_x509write_crt_pem(&c.writer,reinterpret_cast<unsigned char*>(stored_.certificate),sizeof(stored_.certificate),random_bytes,nullptr)!=0)return false;
  stored_.version=1;return true;
}
bool SidecarIdentity::validate_() {
  if(stored_.version!=1 || !std::memchr(stored_.key,0,sizeof(stored_.key)) ||
     !std::memchr(stored_.certificate,0,sizeof(stored_.certificate)))return false;
  Crypto c;
  if(mbedtls_pk_parse_key(&c.key,reinterpret_cast<const unsigned char*>(stored_.key),std::strlen(stored_.key)+1,nullptr,0,random_bytes,nullptr)!=0 ||
     mbedtls_x509_crt_parse(&c.parsed,reinterpret_cast<const unsigned char*>(stored_.certificate),std::strlen(stored_.certificate)+1)!=0 ||
     mbedtls_pk_check_pair(&c.parsed.pk,&c.key,random_bytes,nullptr)!=0)return false;
  unsigned char digest[32];
  if(mbedtls_sha256(c.parsed.raw.p,c.parsed.raw.len,digest,0)!=0)return false;
  static const char hex[]="0123456789ABCDEF";fingerprint_.clear();fingerprint_.reserve(64);
  for(auto b:digest){fingerprint_+=hex[b>>4];fingerprint_+=hex[b&15];}
  return true;
}
}
