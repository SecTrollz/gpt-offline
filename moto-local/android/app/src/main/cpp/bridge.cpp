#include <jni.h>
#include <llama.h>
#include <ggml-backend.h>
#include <algorithm>
#include <memory>
#include <mutex>
#include <stdexcept>
#include <string>
#include <vector>

// Calls are serialized even if two activity instances overlap. No conversation
// or KV cache survives a call. mmap lets the OS reclaim cold model pages.
namespace {
std::mutex gate;
std::once_flag initialized;
void init() {
    std::call_once(initialized, [] {
        llama_log_set([](ggml_log_level, const char *, void *) {}, nullptr);
        llama_backend_init();
    });
}
ggml_backend_dev_t gpu() {
    auto dev = ggml_backend_dev_by_type(GGML_BACKEND_DEVICE_TYPE_IGPU);
    return dev ? dev : ggml_backend_dev_by_type(GGML_BACKEND_DEVICE_TYPE_GPU);
}

void check(bool ok, const char *message) {
    if (!ok) throw std::runtime_error(message);
}
std::string bytes(JNIEnv *env, jbyteArray a) {
    std::string s(env->GetArrayLength(a), '\0');
    env->GetByteArrayRegion(a, 0, s.size(), reinterpret_cast<jbyte *>(s.data()));
    return s;
}
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_byteswamp_motolocal_Native_gpu(JNIEnv *env, jclass) {
    std::lock_guard<std::mutex> lock(gate);
    init();
    auto dev = gpu();
    return env->NewStringUTF(dev ? ggml_backend_dev_description(dev) : "");
}

extern "C" JNIEXPORT jint JNICALL
Java_com_byteswamp_motolocal_Native_generate(JNIEnv *env, jclass, jbyteArray path,
        jbyteArray prompt, jint threads, jint budget, jboolean vulkan, jobject sink) {
    std::lock_guard<std::mutex> lock(gate);
    try {
        init();
        auto cls = env->GetObjectClass(sink);
        auto push = env->GetMethodID(cls, "accept", "([B)Z");
        if (!push) return 0;
        auto emit = [&](const char *p, int n) {
            jbyteArray chunk = env->NewByteArray(n);
            if (!chunk) return false;
            if (n) env->SetByteArrayRegion(chunk, 0, n, reinterpret_cast<const jbyte *>(p));
            bool go = env->CallBooleanMethod(sink, push, chunk);
            env->DeleteLocalRef(chunk);
            return !env->ExceptionCheck() && go;
        };
        if (!emit(nullptr, 0)) return 0;
        auto mp = llama_model_default_params();
        ggml_backend_dev_t devices[] = {vulkan ? gpu() : nullptr, nullptr};
        check(!vulkan || devices[0], "No compatible Vulkan device");
        mp.devices = devices;
        mp.n_gpu_layers = vulkan ? 999 : 0;
        std::unique_ptr<llama_model, decltype(&llama_model_free)> model(
            llama_model_load_from_file(bytes(env,path).c_str(), mp), llama_model_free);
        check(bool(model), "Cannot load model. Check free RAM and the selected backend.");
        const auto *vocab = llama_model_get_vocab(model.get());
        auto input = bytes(env,prompt);
        constexpr int size = 4096;
        std::vector<llama_token> tokens(size);
        int n = llama_tokenize(vocab, input.data(), input.size(), tokens.data(), size, false, true);
        check(n > 0 && n + budget <= size, "Context full. Shorten your message or clear this chat.");
        auto cp = llama_context_default_params();
        cp.n_ctx = size;
        cp.n_batch = cp.n_ubatch = 128;
        cp.n_threads = cp.n_threads_batch = std::clamp<int>(threads, 1, 6);
        cp.offload_kqv = cp.op_offload = vulkan;
        std::unique_ptr<llama_context, decltype(&llama_free)> ctx(
            llama_init_from_model(model.get(), cp), llama_free);
        check(bool(ctx), "Inference context unavailable");
        for (int i = 0; i < n; i += 128) {
            if (!emit(nullptr, 0)) return 0;
            check(llama_decode(ctx.get(), llama_batch_get_one(tokens.data()+i, std::min(128,n-i))) == 0,
                  "Prompt processing failed");
        }
        std::unique_ptr<llama_sampler, decltype(&llama_sampler_free)> sampler(
            llama_sampler_init_greedy(), llama_sampler_free);
        int count = 0;
        while (count < budget) {
            auto token = llama_sampler_sample(sampler.get(), ctx.get(), -1);
            if (llama_vocab_is_eog(vocab, token)) break;
            char piece[1024];
            int len = llama_token_to_piece(vocab, token, piece, sizeof(piece), 0, false);
            check(len >= 0, "Invalid token");
            if (!emit(piece, len)) return count;
            count++;
            if (count < budget)
                check(llama_decode(ctx.get(), llama_batch_get_one(&token,1)) == 0, "Generation failed");
        }
        return count;
    } catch (const std::exception &err) {
        if (!env->ExceptionCheck()) env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), err.what());
        return 0;
    }
}
