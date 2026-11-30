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
