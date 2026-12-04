#include <jni.h>
#include <stdlib.h>
#include <string.h>

/*
 * Reference JNI Adapter for GNU LibreDWG (`libredwg`).
 * Compile into `libredwg_jni.so` (Android NDK) or `redwg_jni.dll` / `libredwg_jni.so` (Desktop)
 * against LibreDWG headers (`dwg.h`, `dwg_api.h`) and place inside `app/src/main/jniLibs/<abi>/`.
 * When absent, Mobile CAD seamlessly uses its built-in pure-Kotlin binary DWG engine (R13–R2025).
 */
#ifdef HAVE_LIBREDWG
#include <dwg.h>
#include <dwg_api.h>
#endif

JNIEXPORT jbyteArray JNICALL
Java_com_example_cad_io_DefaultDwgSdkBridge_convertDwgToDxf(
    JNIEnv *env,
    jobject thiz,
    jbyteArray dwgBytes
) {
    (void)thiz;
#ifdef HAVE_LIBREDWG
    jsize len = (*env)->GetArrayLength(env, dwgBytes);
    jbyte *buf = (*env)->GetByteArrayElements(env, dwgBytes, NULL);
    if (!buf || len <= 0) {
        if (buf) (*env)->ReleaseByteArrayElements(env, dwgBytes, buf, JNI_ABORT);
        return NULL;
    }

    Dwg_Data dwg;
    Bit_Chain dat = {0};
    memset(&dwg, 0, sizeof(Dwg_Data));
    dat.chain = (unsigned char *)buf;
    dat.size = (unsigned long)len;
    dat.byte = 0;
    dat.bit = 0;

    int err = dwg_decode(&dat, &dwg);
    (*env)->ReleaseByteArrayElements(env, dwgBytes, buf, JNI_ABORT);
    if (err >= DWG_ERR_CRITICAL) {
        dwg_free(&dwg);
        return NULL;
    }

    Bit_Chain dxfOut = {0};
    err = dwg_write_dxf(&dxfOut, &dwg);
    dwg_free(&dwg);
    if (err >= DWG_ERR_CRITICAL || !dxfOut.chain || dxfOut.size == 0) {
        if (dxfOut.chain) free(dxfOut.chain);
        return NULL;
    }

    jbyteArray result = (*env)->NewByteArray(env, (jsize)dxfOut.size);
    if (result) {
        (*env)->SetByteArrayRegion(env, result, 0, (jsize)dxfOut.size, (const jbyte *)dxfOut.chain);
    }
    free(dxfOut.chain);
    return result;
#else
    (void)dwgBytes;
    jclass exClass = (*env)->FindClass(env, "java/lang/UnsupportedOperationException");
    if (exClass) (*env)->ThrowNew(env, exClass, "libredwg_jni built without HAVE_LIBREDWG");
    return NULL;
#endif
}

JNIEXPORT jbyteArray JNICALL
Java_com_example_cad_io_DefaultDwgSdkBridge_convertDxfToDwg(
    JNIEnv *env,
    jobject thiz,
    jbyteArray dxfBytes,
    jstring versionCode
) {
    (void)thiz;
#ifdef HAVE_LIBREDWG
    jsize len = (*env)->GetArrayLength(env, dxfBytes);
    jbyte *buf = (*env)->GetByteArrayElements(env, dxfBytes, NULL);
    if (!buf || len <= 0) {
        if (buf) (*env)->ReleaseByteArrayElements(env, dxfBytes, buf, JNI_ABORT);
        return NULL;
    }

    Dwg_Data dwg;
    Bit_Chain dxfIn = {0};
    memset(&dwg, 0, sizeof(Dwg_Data));
    dxfIn.chain = (unsigned char *)buf;
    dxfIn.size = (unsigned long)len;
    const char *verStr = versionCode ? (*env)->GetStringUTFChars(env, versionCode, NULL) : "AC1024";
    dwg.header.version = dwg_version_from_type((char *)verStr);
    if (versionCode && verStr) (*env)->ReleaseStringUTFChars(env, versionCode, verStr);

    int err = dxf_read_file_dat(&dxfIn, &dwg);
    (*env)->ReleaseByteArrayElements(env, dxfBytes, buf, JNI_ABORT);
    if (err >= DWG_ERR_CRITICAL) {
        dwg_free(&dwg);
        return NULL;
    }

    Bit_Chain dwgOut = {0};
    err = dwg_encode(&dwg, &dwgOut);
    dwg_free(&dwg);
    if (err >= DWG_ERR_CRITICAL || !dwgOut.chain || dwgOut.size == 0) {
        if (dwgOut.chain) free(dwgOut.chain);
        return NULL;
    }

    jbyteArray result = (*env)->NewByteArray(env, (jsize)dwgOut.size);
    if (result) {
        (*env)->SetByteArrayRegion(env, result, 0, (jsize)dwgOut.size, (const jbyte *)dwgOut.chain);
    }
    free(dwgOut.chain);
    return result;
#else
    (void)dxfBytes;
    (void)versionCode;
    jclass exClass = (*env)->FindClass(env, "java/lang/UnsupportedOperationException");
    if (exClass) (*env)->ThrowNew(env, exClass, "libredwg_jni built without HAVE_LIBREDWG");
    return NULL;
#endif
}
