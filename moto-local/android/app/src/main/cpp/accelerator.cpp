// Android 15 deprecates NNAPI. Probe only explicit accelerator devices and
// never infer LLM compatibility from a successful operation.
#include <jni.h>
#include <android/NeuralNetworks.h>
#include <array>
#include <chrono>
#include <cmath>
#include <memory>
#include <sstream>

namespace {
template<class T, void (*Free)(T*)>
struct Handle {
    T *p = nullptr;
    ~Handle() { if (p) Free(p); }
};

std::string probe(ANeuralNetworksDevice *dev) {
    Handle<ANeuralNetworksModel, ANeuralNetworksModel_free> model;
    Handle<ANeuralNetworksCompilation, ANeuralNetworksCompilation_free> compilation;
    Handle<ANeuralNetworksExecution, ANeuralNetworksExecution_free> execution;
    uint32_t shape[] = {1, 16, 16, 4};
    ANeuralNetworksOperandType tensor{ANEURALNETWORKS_TENSOR_FLOAT32, 4, shape, 0, 0};
    ANeuralNetworksOperandType scalar{ANEURALNETWORKS_INT32, 0, nullptr, 0, 0};
    int32_t act = ANEURALNETWORKS_FUSED_NONE;
    uint32_t operands[] = {0,1,2}, out = 3;
    bool supported = false;
    if (ANeuralNetworksModel_create(&model.p) ||
        ANeuralNetworksModel_addOperand(model.p, &tensor) ||
        ANeuralNetworksModel_addOperand(model.p, &tensor) ||
        ANeuralNetworksModel_addOperand(model.p, &scalar) ||
        ANeuralNetworksModel_addOperand(model.p, &tensor) ||
        ANeuralNetworksModel_setOperandValue(model.p, 2, &act, sizeof(act)) ||
        ANeuralNetworksModel_addOperation(model.p, ANEURALNETWORKS_ADD, 3, operands, 1, &out) ||
        ANeuralNetworksModel_identifyInputsAndOutputs(model.p, 2, operands, 1, &out) ||
        ANeuralNetworksModel_finish(model.p) ||
        ANeuralNetworksModel_getSupportedOperationsForDevices(model.p, &dev, 1, &supported) ||
        !supported) return "FP32 add unsupported";
    std::array<float,1024> x{}, y{}, z{};
    for (int i=0; i<1024; ++i) { x[i]=i; y[i]=2; }
    if (ANeuralNetworksCompilation_createForDevices(model.p, &dev, 1, &compilation.p) ||
        ANeuralNetworksCompilation_finish(compilation.p) ||
        ANeuralNetworksExecution_create(compilation.p, &execution.p) ||
        ANeuralNetworksExecution_setInput(execution.p,0,nullptr,x.data(),sizeof(x)) ||
        ANeuralNetworksExecution_setInput(execution.p,1,nullptr,y.data(),sizeof(y)) ||
        ANeuralNetworksExecution_setOutput(execution.p,0,nullptr,z.data(),sizeof(z)))
        return "driver setup failed";
    auto start=std::chrono::steady_clock::now();
    if (ANeuralNetworksExecution_compute(execution.p)) return "compute failed";
    auto us=std::chrono::duration_cast<std::chrono::microseconds>(std::chrono::steady_clock::now()-start).count();
    for (int i=0; i<1024; ++i) if (z[i]!=x[i]+2) return "output mismatch";
    return "1024 FP32 adds verified in "+std::to_string(us)+" us (not an LLM test)";
}
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_byteswamp_motolocal_Native_accelerators(JNIEnv *env, jclass, jboolean test) {
    uint32_t count = 0;
    std::ostringstream report;
    ANeuralNetworks_getDeviceCount(&count);
    for (uint32_t i=0; i<count; ++i) {
        ANeuralNetworksDevice *dev = nullptr;
        int32_t type = 0;
        const char *name = nullptr;
        if (ANeuralNetworks_getDevice(i,&dev) || ANeuralNetworksDevice_getType(dev,&type) ||
            type!=ANEURALNETWORKS_DEVICE_ACCELERATOR || ANeuralNetworksDevice_getName(dev,&name)) continue;
        report << name << " · " << (test ? probe(dev) : "untested") << "\n";
    }
    return env->NewStringUTF(report.str().empty() ? "No NNAPI accelerator exposed" : report.str().c_str());
}
