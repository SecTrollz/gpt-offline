package com.byteswamp.motolocal;

final class Native {
    static { System.loadLibrary("moto"); }
    interface Sink {
        // Empty chunks are cancellation checkpoints during prefill.
        boolean accept(byte[] piece);
    }
    static native int generate(byte[] path, byte[] prompt, int threads, int budget, boolean vulkan, Sink sink);
    static native String gpu();
    static native String accelerators(boolean test);
}
