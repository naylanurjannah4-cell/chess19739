cmake_minimum_required(VERSION 3.22.1)
project(stockfish_jni CXX)

set(CMAKE_CXX_STANDARD 14)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

file(GLOB SF_SRC
    ${CMAKE_CURRENT_SOURCE_DIR}/stockfish/*.cpp
    ${CMAKE_CURRENT_SOURCE_DIR}/stockfish/syzygy/*.cpp)

# main() Stockfish dijadikan fungsi biasa agar bisa dijalankan dari thread JNI
set_source_files_properties(${CMAKE_CURRENT_SOURCE_DIR}/stockfish/main.cpp
    PROPERTIES COMPILE_DEFINITIONS "main=stockfish_main")

add_library(stockfish_jni SHARED ${SF_SRC} sf_core.cpp sf_jni.cpp)

target_include_directories(stockfish_jni PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/stockfish ${CMAKE_CURRENT_SOURCE_DIR})
target_compile_definitions(stockfish_jni PRIVATE NDEBUG)
if(ANDROID_ABI STREQUAL "arm64-v8a" OR ANDROID_ABI STREQUAL "x86_64")
    target_compile_definitions(stockfish_jni PRIVATE IS_64BIT)
endif()
target_compile_options(stockfish_jni PRIVATE -O3 -w)
target_link_libraries(stockfish_jni log)
