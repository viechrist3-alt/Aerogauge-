#include <jni.h>
#include <EGL/egl.h>
#include <GLES3/gl32.h>

#include <string>

extern "C" JNIEXPORT jstring JNICALL
Java_io_github_viechchrist3_aerogaugeglesprobe_MainActivity_nativeDescribeCurrentContext(
    JNIEnv* env, jclass) {
    const EGLContext context = eglGetCurrentContext();
    if (context == EGL_NO_CONTEXT) {
        return env->NewStringUTF("FAIL: no current EGL context on native thread");
    }

    const GLubyte* version = glGetString(GL_VERSION);
    const GLubyte* renderer = glGetString(GL_RENDERER);
    const GLubyte* vendor = glGetString(GL_VENDOR);
    if (glGetError() != GL_NO_ERROR || version == nullptr || renderer == nullptr || vendor == nullptr) {
        return env->NewStringUTF("FAIL: native GLES query returned an error");
    }

    const std::string result =
        "PASS (NDK): " + std::string(reinterpret_cast<const char*>(version)) +
        " | " + reinterpret_cast<const char*>(renderer) +
        " | " + reinterpret_cast<const char*>(vendor);
    return env->NewStringUTF(result.c_str());
}
