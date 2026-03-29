cmake_minimum_required(VERSION 3.22.1)

project(voip_recorder_native C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_FLAGS "${CMAKE_CXX_FLAGS} -fexceptions -frtti")

# Find required libraries
find_library(log-lib log)
find_library(android-lib android)
find_library(OpenSLES OpenSLES)

# Include directories
include_directories(
    ${CMAKE_CURRENT_SOURCE_DIR}/include
    ${ANDROID_NDK}/sources/android/native_app_glue
)

# Main audio capture library
add_library(voip_downlink_capture SHARED
    src/audio_capturer.cpp
    src/jni_wrapper.cpp
)

# Link libraries
target_link_libraries(voip_downlink_capture
    ${log-lib}
    ${android-lib}
    ${OpenSLES}
)

# Set compiler flags for this target
target_compile_options(voip_downlink_capture PRIVATE
    -Wall
    -Wextra
    -Werror
    -Wno-error=unused-parameter
)
