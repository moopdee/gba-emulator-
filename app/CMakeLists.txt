cmake_minimum_required(VERSION 3.22.1)

project("gba2")

add_library(native-lib SHARED src/main/cpp/native-lib.cpp)

# Add the prebuilt libretro core
add_library(libretro SHARED IMPORTED)
set_target_properties(libretro PROPERTIES IMPORTED_LOCATION ${CMAKE_SOURCE_DIR}/src/main/jniLibs/${ANDROID_ABI}/libretro.so)

# Link the JNI wrapper against the libretro core
target_link_libraries(native-lib
    android
    log
    libretro)