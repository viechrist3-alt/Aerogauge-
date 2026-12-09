#include <jni.h>
#include <EGL/egl.h>
#include <GLES3/gl32.h>

#include <cstdint>
#include <sstream>
#include <string>

namespace {

bool hasExtension(const char* wanted) {
    GLint count = 0;
    glGetIntegerv(GL_NUM_EXTENSIONS, &count);
    for (GLint i = 0; i < count; ++i) {
        const auto* extension = glGetStringi(GL_EXTENSIONS, static_cast<GLuint>(i));
        if (extension != nullptr && std::string(reinterpret_cast<const char*>(extension)) == wanted) {
            return true;
        }
    }
    return false;
}

GLint getInt(GLenum name) {
    GLint value = 0;
    glGetIntegerv(name, &value);
    return value;
}

} // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_io_github_viechchrist3_aerogaugeglesprobe_MainActivity_nativeDescribeCurrentContext(
    JNIEnv* env, jclass) {
    if (eglGetCurrentContext() == EGL_NO_CONTEXT) {
        return env->NewStringUTF("FAIL: no current EGL context on native thread");
    }

    while (glGetError() != GL_NO_ERROR) {
        // Clear errors left by the Java-side probe before collecting native capabilities.
    }

    const auto* version = glGetString(GL_VERSION);
    const auto* renderer = glGetString(GL_RENDERER);
    const auto* vendor = glGetString(GL_VENDOR);
    if (version == nullptr || renderer == nullptr || vendor == nullptr) {
        return env->NewStringUTF("FAIL: GLES context exists but identity query failed");
    }

    const GLint major = getInt(GL_MAJOR_VERSION);
    const GLint minor = getInt(GL_MINOR_VERSION);
    const GLint maxTexture = getInt(GL_MAX_TEXTURE_SIZE);
    const GLint maxArrayLayers = getInt(GL_MAX_ARRAY_TEXTURE_LAYERS);
    const GLint maxTextureUnits = getInt(GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS);
    const GLint maxUboBindings = getInt(GL_MAX_UNIFORM_BUFFER_BINDINGS);
    const GLint maxSsboBindings = getInt(GL_MAX_SHADER_STORAGE_BUFFER_BINDINGS);
    const GLint maxImageUnits = getInt(GL_MAX_IMAGE_UNITS);
    const GLint maxVertexAttribs = getInt(GL_MAX_VERTEX_ATTRIBS);
    const GLint maxComputeInvocations = getInt(GL_MAX_COMPUTE_WORK_GROUP_INVOCATIONS);

    GLint workGroups[3] = {0, 0, 0};
    GLint workGroupSizes[3] = {0, 0, 0};
    for (GLuint axis = 0; axis < 3; ++axis) {
        glGetIntegeri_v(GL_MAX_COMPUTE_WORK_GROUP_COUNT, axis, &workGroups[axis]);
        glGetIntegeri_v(GL_MAX_COMPUTE_WORK_GROUP_SIZE, axis, &workGroupSizes[axis]);
    }

    GLint64 maxSsboBytes = 0;
    glGetInteger64v(GL_MAX_SHADER_STORAGE_BLOCK_SIZE, &maxSsboBytes);

    const bool compute = major > 3 || (major == 3 && minor >= 1);
    const bool timerQuery = hasExtension("GL_EXT_disjoint_timer_query");
    const bool debugOutput = hasExtension("GL_KHR_debug");
    const bool astc = hasExtension("GL_KHR_texture_compression_astc_ldr");
    const GLenum error = glGetError();

    std::ostringstream out;
    out << "PASS (NDK GLES capability scan)\n"
        << "GL: " << reinterpret_cast<const char*>(version) << "\n"
        << "GPU: " << reinterpret_cast<const char*>(renderer) << "\n"
        << "Vendor: " << reinterpret_cast<const char*>(vendor) << "\n"
        << "Version parsed: " << major << "." << minor << "\n"
        << "Limits: texture=" << maxTexture
        << ", arrayLayers=" << maxArrayLayers
        << ", textureUnits=" << maxTextureUnits
        << ", vertexAttribs=" << maxVertexAttribs << "\n"
        << "Buffers: UBO bindings=" << maxUboBindings
        << ", SSBO bindings=" << maxSsboBindings
        << ", SSBO maxBytes=" << maxSsboBytes << "\n"
        << "Compute: " << (compute ? "yes" : "no")
        << ", imageUnits=" << maxImageUnits
        << ", maxInvocations=" << maxComputeInvocations
        << ", groups=" << workGroups[0] << "x" << workGroups[1] << "x" << workGroups[2]
        << ", groupSize=" << workGroupSizes[0] << "x" << workGroupSizes[1] << "x" << workGroupSizes[2] << "\n"
        << "Extensions: timerQuery=" << (timerQuery ? "yes" : "no")
        << ", KHR_debug=" << (debugOutput ? "yes" : "no")
        << ", ASTC_LDR=" << (astc ? "yes" : "no") << "\n"
        << "GL error after scan: 0x" << std::hex << static_cast<uint32_t>(error);
    if (error != GL_NO_ERROR) {
        out << " (FAIL)";
    }
    return env->NewStringUTF(out.str().c_str());
}
