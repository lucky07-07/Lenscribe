#pragma once
#include <cstdio>
#include <memory>
#include <stdexcept>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>
#include "gguf.h"

// The b6500 GGUF reader records ftell() as an absolute tensor offset.
// Start at the aligned, uncompressed asset in the signed base APK.
gguf_context *gguf_init_from_file_impl(FILE *, gguf_init_params);
namespace recall {
struct Slice { size_t start = 0, length = 0; };
inline thread_local Slice asset;
struct LoadingAsset {
    LoadingAsset(size_t start, size_t length) { asset = {start,length}; }
    ~LoadingAsset() { asset = {}; }
};
inline gguf_context *open_gguf(const char *path, gguf_init_params params) {
    if (!asset.length) return gguf_init_from_file(path,params);
    std::unique_ptr<FILE,decltype(&fclose)> in(fopen(path,"rb"),fclose);
    struct stat st{};
    if (!params.no_alloc || !in || fstat(fileno(in.get()), &st) || st.st_size < 0 ||
        asset.start > size_t(st.st_size) || asset.length > size_t(st.st_size) - asset.start ||
        fseek(in.get(),long(asset.start),SEEK_SET)) return nullptr;
    return gguf_init_from_file_impl(in.get(),params);
}
inline void validate_tensor(size_t offset, size_t size) {
    if (!asset.length) return;
    if (offset < asset.start || size > asset.length || offset-asset.start > asset.length-size)
        throw std::runtime_error("GGUF tensor outside APK asset");
}
// Avoid populating the entire APK. Only prefetch Qwen. The ordinary
// llama.cpp unmap_fragment path drops the unused prefix and tail.
inline void advise(void *base,size_t size) {
    if (!asset.length) return;
    if (asset.start > size || asset.length > size-asset.start)
        throw std::runtime_error("Invalid mapped APK range");
    char *start=static_cast<char *>(base)+asset.start;
    madvise(start,asset.length,MADV_WILLNEED);
    // Match MAP_POPULATE on the standalone model without touching other assets.
    // Read sequentially here so first-token work does not fault the full GGUF.
    const size_t page=size_t(getpagesize());
    const volatile char *pages=start;
    for (size_t i=0;i<asset.length;i+=page) (void)pages[i];
}
}
