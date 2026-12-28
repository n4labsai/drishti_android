#include "drishti_core.h"

#include <android/log.h>
#include <jni.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#define LOG_TAG "DrishtiJNI"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static const size_t INITIAL_DOC_BUF = 512 * 1024;
static const size_t MAX_DOC_BUF = 32 * 1024 * 1024;
static const size_t MAX_RGBA_BUF = 64 * 1024 * 1024;

static int check_blood_trap(const char *op) {
    int32_t code = blood_last_trap_code();
    if (code != 0) {
        const char *msg = blood_last_trap_msg();
        LOGE("Blood trap in %s: code=%d msg=%s", op, code, msg ? msg : "(none)");
        return 1;
    }
    return 0;
}

JNIEXPORT jstring JNICALL
Java_ai_n4labs_drishti_engine_DrishtiNative_nativeVersion(JNIEnv *env, jobject thiz) {
    (void)thiz;
    blood_thread_enter();
    uint8_t buf[64];
    memset(buf, 0, sizeof(buf));
    int64_t n = drishti_core_version(buf, sizeof(buf) - 1);
    int trapped = check_blood_trap("drishti_core_version");
    blood_thread_leave();
    if (trapped || n <= 0 || (size_t)n >= sizeof(buf)) {
        return (*env)->NewStringUTF(env, "unknown");
    }
    buf[n] = '\0';
    return (*env)->NewStringUTF(env, (const char *)buf);
}

JNIEXPORT jstring JNICALL
Java_ai_n4labs_drishti_engine_DrishtiNative_nativeDetectBytes(
    JNIEnv *env,
    jobject thiz,
    jstring jname,
    jbyteArray jprefix
) {
    (void)thiz;
    if (!jname) {
        return (*env)->NewStringUTF(env, "binary\nBIN");
    }
    const char *name = (*env)->GetStringUTFChars(env, jname, NULL);
    size_t name_len = name ? strlen(name) : 0;

    jbyte *prefix_bytes = NULL;
    jsize prefix_len = 0;
    if (jprefix) {
        prefix_len = (*env)->GetArrayLength(env, jprefix);
        if (prefix_len > 0) {
            prefix_bytes = (*env)->GetByteArrayElements(env, jprefix, NULL);
        }
    }

    blood_thread_enter();
    uint8_t out[128];
    memset(out, 0, sizeof(out));
    int64_t n = drishti_detect_bytes(
        (const uint8_t *)name,
        name_len,
        (const uint8_t *)prefix_bytes,
        (size_t)(prefix_len > 0 ? prefix_len : 0),
        out,
        sizeof(out) - 1
    );
    int trapped = check_blood_trap("drishti_detect_bytes");
    blood_thread_leave();

    if (prefix_bytes) {
        (*env)->ReleaseByteArrayElements(env, jprefix, prefix_bytes, JNI_ABORT);
    }
    if (name) {
        (*env)->ReleaseStringUTFChars(env, jname, name);
    }

    if (trapped || n <= 0 || (size_t)n >= sizeof(out)) {
        return (*env)->NewStringUTF(env, "binary\nBIN");
    }
    out[n] = '\0';
    return (*env)->NewStringUTF(env, (const char *)out);
}

JNIEXPORT jbyteArray JNICALL
Java_ai_n4labs_drishti_engine_DrishtiNative_nativeInspectDocument(
    JNIEnv *env,
    jobject thiz,
    jstring jname,
    jbyteArray jdata,
    jint part_idx,
    jint max_lines,
    jint width,
    jint flags,
    jstring jentry_path
) {
    (void)thiz;
    if (!jname || !jdata) {
        return NULL;
    }

    const char *name = (*env)->GetStringUTFChars(env, jname, NULL);
    size_t name_len = name ? strlen(name) : 0;

    const char *entry = jentry_path ? (*env)->GetStringUTFChars(env, jentry_path, NULL) : NULL;
    size_t entry_len = entry ? strlen(entry) : 0;

    jsize data_len = (*env)->GetArrayLength(env, jdata);
    jbyte *data_bytes = data_len > 0 ? (*env)->GetByteArrayElements(env, jdata, NULL) : NULL;

    size_t cap = INITIAL_DOC_BUF;
    uint8_t *out = (uint8_t *)malloc(cap);
    if (!out) {
        if (data_bytes) (*env)->ReleaseByteArrayElements(env, jdata, data_bytes, JNI_ABORT);
        if (entry) (*env)->ReleaseStringUTFChars(env, jentry_path, entry);
        if (name) (*env)->ReleaseStringUTFChars(env, jname, name);
        return NULL;
    }

    blood_thread_enter();
    int64_t needed = drishti_inspect_document(
        (const uint8_t *)name,
        name_len,
        (const uint8_t *)data_bytes,
        (size_t)(data_len > 0 ? data_len : 0),
        (uint32_t)(part_idx < 0 ? 0 : part_idx),
        (uint32_t)(max_lines < 0 ? 0 : max_lines),
        (uint32_t)(width < 0 ? 80 : width),
        (uint32_t)flags,
        (const uint8_t *)entry,
        entry_len,
        out,
        cap
    );
    int trapped = check_blood_trap("drishti_inspect_document");

    if (!trapped && needed > (int64_t)cap && (size_t)needed <= MAX_DOC_BUF) {
        uint8_t *bigger = (uint8_t *)realloc(out, (size_t)needed);
        if (bigger) {
            out = bigger;
            cap = (size_t)needed;
            needed = drishti_inspect_document(
                (const uint8_t *)name,
                name_len,
                (const uint8_t *)data_bytes,
                (size_t)(data_len > 0 ? data_len : 0),
                (uint32_t)(part_idx < 0 ? 0 : part_idx),
                (uint32_t)(max_lines < 0 ? 0 : max_lines),
                (uint32_t)(width < 0 ? 80 : width),
                (uint32_t)flags,
                (const uint8_t *)entry,
                entry_len,
                out,
                cap
            );
            trapped = check_blood_trap("drishti_inspect_document_retry");
        } else {
            needed = -1;
        }
    }
    blood_thread_leave();

    if (data_bytes) {
        (*env)->ReleaseByteArrayElements(env, jdata, data_bytes, JNI_ABORT);
    }
    if (entry) {
        (*env)->ReleaseStringUTFChars(env, jentry_path, entry);
    }
    if (name) {
        (*env)->ReleaseStringUTFChars(env, jname, name);
    }

    jbyteArray result = NULL;
    if (!trapped && needed > 0 && (size_t)needed <= cap) {
        result = (*env)->NewByteArray(env, (jsize)needed);
        if (result) {
            (*env)->SetByteArrayRegion(env, result, 0, (jsize)needed, (const jbyte *)out);
        }
    }
    free(out);
    return result;
}

JNIEXPORT jbyteArray JNICALL
Java_ai_n4labs_drishti_engine_DrishtiNative_nativeDecodeImage(
    JNIEnv *env,
    jobject thiz,
    jstring jname,
    jbyteArray jdata,
    jstring jentry_path,
    jint max_dim,
    jint expected_bytes,
    jintArray jout_meta
) {
    (void)thiz;
    if (!jname || !jdata) {
        return NULL;
    }

    const char *name = (*env)->GetStringUTFChars(env, jname, NULL);
    size_t name_len = name ? strlen(name) : 0;

    const char *entry = jentry_path ? (*env)->GetStringUTFChars(env, jentry_path, NULL) : NULL;
    size_t entry_len = entry ? strlen(entry) : 0;

    jsize data_len = (*env)->GetArrayLength(env, jdata);
    jbyte *data_bytes = data_len > 0 ? (*env)->GetByteArrayElements(env, jdata, NULL) : NULL;

    uint32_t meta[5] = {0, 0, 0, 0, 0};
    size_t cap = (expected_bytes > 0 && (size_t)expected_bytes <= MAX_RGBA_BUF)
        ? (size_t)expected_bytes
        : (size_t)(2 * 1024 * 1024);
    uint8_t *rgba = (uint8_t *)malloc(cap);

    blood_thread_enter();
    int64_t needed = drishti_decode_image(
        (const uint8_t *)name,
        name_len,
        (const uint8_t *)data_bytes,
        (size_t)(data_len > 0 ? data_len : 0),
        (const uint8_t *)entry,
        entry_len,
        (uint32_t)(max_dim < 0 ? 0 : max_dim),
        meta,
        5,
        rgba,
        rgba ? cap : 0
    );
    int trapped = check_blood_trap("drishti_decode_image");

    if (!trapped && needed > (int64_t)cap && (size_t)needed <= MAX_RGBA_BUF) {
        uint8_t *bigger = (uint8_t *)realloc(rgba, (size_t)needed);
        if (bigger) {
            rgba = bigger;
            cap = (size_t)needed;
            needed = drishti_decode_image(
                (const uint8_t *)name,
                name_len,
                (const uint8_t *)data_bytes,
                (size_t)(data_len > 0 ? data_len : 0),
                (const uint8_t *)entry,
                entry_len,
                (uint32_t)(max_dim < 0 ? 0 : max_dim),
                meta,
                5,
                rgba,
                cap
            );
            trapped = check_blood_trap("drishti_decode_image_retry");
        } else {
            needed = -1;
        }
    }
    blood_thread_leave();

    if (data_bytes) {
        (*env)->ReleaseByteArrayElements(env, jdata, data_bytes, JNI_ABORT);
    }
    if (entry) {
        (*env)->ReleaseStringUTFChars(env, jentry_path, entry);
    }
    if (name) {
        (*env)->ReleaseStringUTFChars(env, jname, name);
    }

    if (jout_meta && (*env)->GetArrayLength(env, jout_meta) >= 5) {
        jint jmeta[5];
        for (int i = 0; i < 5; i++) {
            jmeta[i] = (jint)meta[i];
        }
        (*env)->SetIntArrayRegion(env, jout_meta, 0, 5, jmeta);
    }

    jbyteArray result = NULL;
    if (!trapped && rgba && needed > 0 && (size_t)needed <= cap) {
        result = (*env)->NewByteArray(env, (jsize)needed);
        if (result) {
            (*env)->SetByteArrayRegion(env, result, 0, (jsize)needed, (const jbyte *)rgba);
        }
    }
    free(rgba);
    return result;
}

JNIEXPORT jbyteArray JNICALL
Java_ai_n4labs_drishti_engine_DrishtiNative_nativeExtractZipEntry(
    JNIEnv *env,
    jobject thiz,
    jstring jname,
    jbyteArray jdata,
    jstring jentry_path
) {
    (void)thiz;
    if (!jname || !jdata || !jentry_path) {
        return NULL;
    }

    const char *name = (*env)->GetStringUTFChars(env, jname, NULL);
    size_t name_len = name ? strlen(name) : 0;
    const char *entry = (*env)->GetStringUTFChars(env, jentry_path, NULL);
    size_t entry_len = entry ? strlen(entry) : 0;

    jsize data_len = (*env)->GetArrayLength(env, jdata);
    jbyte *data_bytes = data_len > 0 ? (*env)->GetByteArrayElements(env, jdata, NULL) : NULL;

    size_t cap = INITIAL_DOC_BUF;
    uint8_t *out = (uint8_t *)malloc(cap);
    if (!out) {
        if (data_bytes) (*env)->ReleaseByteArrayElements(env, jdata, data_bytes, JNI_ABORT);
        if (entry) (*env)->ReleaseStringUTFChars(env, jentry_path, entry);
        if (name) (*env)->ReleaseStringUTFChars(env, jname, name);
        return NULL;
    }

    blood_thread_enter();
    int64_t needed = drishti_extract_zip_entry(
        (const uint8_t *)name,
        name_len,
        (const uint8_t *)data_bytes,
        (size_t)(data_len > 0 ? data_len : 0),
        (const uint8_t *)entry,
        entry_len,
        out,
        cap
    );
    int trapped = check_blood_trap("drishti_extract_zip_entry");

    if (!trapped && needed > (int64_t)cap && (size_t)needed <= MAX_DOC_BUF) {
        uint8_t *bigger = (uint8_t *)realloc(out, (size_t)needed);
        if (bigger) {
            out = bigger;
            cap = (size_t)needed;
            needed = drishti_extract_zip_entry(
                (const uint8_t *)name,
                name_len,
                (const uint8_t *)data_bytes,
                (size_t)(data_len > 0 ? data_len : 0),
                (const uint8_t *)entry,
                entry_len,
                out,
                cap
            );
            trapped = check_blood_trap("drishti_extract_zip_entry_retry");
        } else {
            needed = -1;
        }
    }
    blood_thread_leave();

    if (data_bytes) (*env)->ReleaseByteArrayElements(env, jdata, data_bytes, JNI_ABORT);
    if (entry) (*env)->ReleaseStringUTFChars(env, jentry_path, entry);
    if (name) (*env)->ReleaseStringUTFChars(env, jname, name);

    jbyteArray result = NULL;
    if (!trapped && needed >= 0 && (size_t)needed <= cap) {
        result = (*env)->NewByteArray(env, (jsize)needed);
        if (result && needed > 0) {
            (*env)->SetByteArrayRegion(env, result, 0, (jsize)needed, (const jbyte *)out);
        }
    }
    free(out);
    return result;
}

JNIEXPORT jlong JNICALL
Java_ai_n4labs_drishti_engine_DrishtiNative_nativeProcessRssBytes(JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    FILE *f = fopen("/proc/self/statm", "r");
    if (!f) {
        return 0;
    }
    unsigned long size_pages = 0;
    unsigned long rss_pages = 0;
    int n = fscanf(f, "%lu %lu", &size_pages, &rss_pages);
    fclose(f);
    if (n != 2) {
        return 0;
    }
    long page_size = sysconf(_SC_PAGESIZE);
    if (page_size <= 0) {
        page_size = 4096;
    }
    return (jlong)((uint64_t)rss_pages * (uint64_t)page_size);
}
