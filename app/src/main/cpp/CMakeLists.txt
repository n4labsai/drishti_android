cmake_minimum_required(VERSION 3.22.1)
project(drishti_jni LANGUAGES C)

# Prebuilt Blood core shared library compiled via `blood build --target android-arm64 --emit cdylib`
add_library(drishti_core SHARED IMPORTED)
set_target_properties(drishti_core PROPERTIES
    IMPORTED_LOCATION "${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libdrishti_core.so"
)

add_library(drishti_jni SHARED
    drishti_jni.c
)

target_include_directories(drishti_jni PRIVATE
    "${CMAKE_CURRENT_SOURCE_DIR}"
)

# 16 KB page alignment compatibility for Android 15+ devices
target_link_options(drishti_jni PRIVATE "-Wl,-z,max-page-size=16384")

target_link_libraries(drishti_jni
    drishti_core
    log
)
