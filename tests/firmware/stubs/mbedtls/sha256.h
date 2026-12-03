#pragma once
#include <cstddef>
// Host crypto only; the production build links ESP-IDF's mbedTLS implementation.
#ifdef __APPLE__
#include <CommonCrypto/CommonDigest.h>
inline int mbedtls_sha256(const unsigned char *data,size_t size,unsigned char *out,int){
  return CC_SHA256(data,static_cast<CC_LONG>(size),out)?0:-1;
}
#else
#include <openssl/sha.h>
inline int mbedtls_sha256(const unsigned char *data,size_t size,unsigned char *out,int){
  return SHA256(data,size,out)?0:-1;
}
#endif

#include <vector>
struct mbedtls_sha256_context {std::vector<unsigned char> bytes;};
inline void mbedtls_sha256_init(mbedtls_sha256_context *c){c->bytes.clear();}
inline void mbedtls_sha256_free(mbedtls_sha256_context *c){c->bytes.clear();}
inline int mbedtls_sha256_starts(mbedtls_sha256_context *c,int){c->bytes.clear();return 0;}
inline int mbedtls_sha256_update(mbedtls_sha256_context *c,const unsigned char *p,size_t n){c->bytes.insert(c->bytes.end(),p,p+n);return 0;}
inline int mbedtls_sha256_finish(mbedtls_sha256_context *c,unsigned char *out){return mbedtls_sha256(c->bytes.data(),c->bytes.size(),out,0);}
