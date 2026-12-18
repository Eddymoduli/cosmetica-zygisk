cmake_minimum_required(VERSION 3.28)
project(cosmetica C CXX)

set(CMAKE_CXX_STANDARD 23)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

if (NOT DEFINED LS_PLANT_DIR)
    message(FATAL_ERROR "LS_PLANT_DIR is required")
endif()
if (NOT DEFINED DOBBY_DIR)
    message(FATAL_ERROR "DOBBY_DIR is required")
endif()

set(LSPLANT_BUILD_SHARED OFF CACHE BOOL "" FORCE)
add_subdirectory("${LS_PLANT_DIR}/lsplant/src/main/jni" lsplant_build)

add_library(dobby STATIC IMPORTED)
set_target_properties(dobby PROPERTIES
    IMPORTED_LOCATION "${DOBBY_DIR}/lib/libdobby.a"
    INTERFACE_INCLUDE_DIRECTORIES "${DOBBY_DIR}/include")

add_library(xdl STATIC
    xdl/xdl.c
    xdl/xdl_iterate.c
    xdl/xdl_linker.c
    xdl/xdl_lzma.c
    xdl/xdl_util.c)
target_include_directories(xdl PUBLIC xdl/include)

add_library(cosmetica SHARED cosmetica.cpp)
target_compile_options(cosmetica PRIVATE -O2 -Wall -Wno-unused-function)
target_link_libraries(cosmetica PRIVATE lsplant_static dex_builder_static dobby xdl log)
