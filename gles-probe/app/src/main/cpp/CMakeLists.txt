cmake_minimum_required(VERSION 3.22.1)
project(aerogauge_gles_native LANGUAGES CXX)

add_library(aerogauge_gles_native SHARED native_probe.cpp)
find_library(log-lib log)
find_library(egl-lib EGL)
find_library(gles-lib GLESv3)

target_link_libraries(aerogauge_gles_native PRIVATE ${log-lib} ${egl-lib} ${gles-lib})
target_compile_features(aerogauge_gles_native PRIVATE cxx_std_17)
target_compile_options(aerogauge_gles_native PRIVATE -Wall -Wextra -Werror)
