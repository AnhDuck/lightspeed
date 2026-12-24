// What FrontBufferScreen.java needs and Android has no Java call for.
#include <jni.h>
#include <dlfcn.h>
#include <stdint.h>

#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES2/gl2.h>
#include <GLES2/gl2ext.h>
#include <android/native_window_jni.h>

#include <Limelight.h>

typedef struct AHardwareBuffer AHardwareBuffer;

// Newer than the oldest Android this library loads on, so they are looked up
static AHardwareBuffer* (*bufferFromJava)(JNIEnv*, jobject);
static int32_t (*setDataSpaceOf)(ANativeWindow*, int32_t);
static EGLClientBuffer (*clientBufferOf)(const AHardwareBuffer*);
static PFNEGLCREATEIMAGEKHRPROC createImage;
static PFNEGLDESTROYIMAGEKHRPROC destroyImage;
static PFNGLEGLIMAGETARGETTEXTURE2DOESPROC imageToTexture;
static EGLBoolean (*nextFrameOf)(EGLDisplay, EGLSurface, uint64_t*);

JNIEXPORT jboolean JNICALL
Java_com_limelight_binding_video_FrontBufferScreen_load(JNIEnv *env, jclass clazz) {
    void* android = dlopen("libandroid.so", RTLD_NOW);
    if (android == NULL) {
        return JNI_FALSE;
    }
    bufferFromJava = dlsym(android, "AHardwareBuffer_fromHardwareBuffer");
    setDataSpaceOf = dlsym(android, "ANativeWindow_setBuffersDataSpace");
    clientBufferOf = (void*) eglGetProcAddress("eglGetNativeClientBufferANDROID");
    createImage = (void*) eglGetProcAddress("eglCreateImageKHR");
    destroyImage = (void*) eglGetProcAddress("eglDestroyImageKHR");
    imageToTexture = (void*) eglGetProcAddress("glEGLImageTargetTexture2DOES");
    nextFrameOf = (void*) eglGetProcAddress("eglGetNextFrameIdANDROID");
    return bufferFromJava && setDataSpaceOf && clientBufferOf && createImage && destroyImage && imageToTexture;
}

// 0 if the graphics chip doesn't take it
JNIEXPORT jlong JNICALL
Java_com_limelight_binding_video_FrontBufferScreen_imageOf(JNIEnv *env, jclass clazz, jobject buffer) {
    static const EGLint keep[] = { EGL_IMAGE_PRESERVED_KHR, EGL_TRUE, EGL_NONE };
    AHardwareBuffer* native = bufferFromJava(env, buffer);
    if (native == NULL) {
        return 0;
    }
    return (jlong) (intptr_t) createImage(eglGetDisplay(EGL_DEFAULT_DISPLAY), EGL_NO_CONTEXT,
                                          EGL_NATIVE_BUFFER_ANDROID, clientBufferOf(native), keep);
}

JNIEXPORT void JNICALL
Java_com_limelight_binding_video_FrontBufferScreen_freeImage(JNIEnv *env, jclass clazz, jlong image) {
    destroyImage(eglGetDisplay(EGL_DEFAULT_DISPLAY), (EGLImageKHR) (intptr_t) image);
}

JNIEXPORT void JNICALL
Java_com_limelight_binding_video_FrontBufferScreen_useImage(JNIEnv *env, jclass clazz, jlong image) {
    imageToTexture(GL_TEXTURE_EXTERNAL_OES, (GLeglImageOES) (intptr_t) image);
}

JNIEXPORT void JNICALL
Java_com_limelight_binding_video_FrontBufferScreen_setDataSpace(JNIEnv *env, jclass clazz, jobject surface, jint dataSpace) {
    ANativeWindow* window = ANativeWindow_fromSurface(env, surface);
    if (window != NULL) {
        setDataSpaceOf(window, dataSpace);
        ANativeWindow_release(window);
    }
}

JNIEXPORT void JNICALL
Java_com_limelight_binding_video_FrontBufferScreen_setSize(JNIEnv *env, jclass clazz, jobject surface, jint width, jint height) {
    ANativeWindow* window = ANativeWindow_fromSurface(env, surface);
    if (window != NULL) {
        ANativeWindow_setBuffersGeometry(window, width, height, 0);
        ANativeWindow_release(window);
    }
}

// Goes up by one with each picture Android's compositor gets. 0 if it can't be told
JNIEXPORT jlong JNICALL
Java_com_limelight_binding_video_FrontBufferScreen_nextFrame(JNIEnv *env, jclass clazz, jlong surface) {
    uint64_t id = 0;
    if (nextFrameOf == NULL || !nextFrameOf(eglGetDisplay(EGL_DEFAULT_DISPLAY), (EGLSurface) (intptr_t) surface, &id)) {
        return 0;
    }
    return (jlong) id;
}

JNIEXPORT void JNICALL
Java_com_limelight_binding_video_FrontBufferScreen_askForWholePicture(JNIEnv *env, jclass clazz) {
    LiRequestIdrFrame();
}
