#pragma once
#include <cstdlib>
#define MALLOC_CAP_SPIRAM 1
#define MALLOC_CAP_8BIT 2
inline void *heap_caps_malloc(size_t size,int){return std::malloc(size);}
inline void heap_caps_free(void *pointer){std::free(pointer);}

#define MALLOC_CAP_INTERNAL 4
inline size_t heap_caps_get_free_size(int caps){return caps & MALLOC_CAP_INTERNAL ? 70000 : 6000000;}
inline size_t heap_caps_get_minimum_free_size(int){return 60000;}
inline size_t heap_caps_get_largest_free_block(int caps){return caps & MALLOC_CAP_INTERNAL ? 32000 : 5000000;}
