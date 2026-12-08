# Include from the client's CMakeLists; twidget_target_sources compiles the engine's C++ into libtwidget.so
# (jni/CMakeLists.txt), the only library the isolated engine processes load. No .a of our own.
#
# The engine end is Rust, in ONE prebuilt static library (prebuild/build_twidget_rust.sh, the crate jni/twidget/rust):
# widget-sandbox's port (jni/twidget/widget-sandbox, packages/rust: the sandbox engine, the trusted validator, the
# served host's glue), twidget's renderer (jni/twidget/twidget, rust/: the litehtml fork and Gumbo ported to safe Rust,
# TwidgetCore's renderer, document, events, canvas, animations, compositor) and the JavaScript engine Nova
# (jni/twidget/nova-safe), behind the C ABI of twidget_rust.h. One library, so the process has one Rust standard library.
# The only C++ compiled here is the JNI binding (twidget-bridge.cpp); widget-sandbox's C++ core, twidget's C++
# renderer, litehtml and quickjs-ng are not.
set(_TWIDGET_BRIDGE_DIR "${CMAKE_CURRENT_LIST_DIR}")

function(twidget_target_sources target)
    if(NOT TARGET "${target}")
        message(FATAL_ERROR "Create target ${target} before attaching twidget")
    endif()
    get_target_property(attached "${target}" TWIDGET_ATTACHED)
    if(attached)
        return()
    endif()

    set(bridge_dir "${_TWIDGET_BRIDGE_DIR}")
    set(bridge_sources "${bridge_dir}/twidget-bridge.cpp")
    target_sources("${target}" PRIVATE ${bridge_sources})

    # The Rust half, every ABI: no library means no build.
    set(rust_library "${CMAKE_HOME_DIRECTORY}/prebuild/lib/${ANDROID_ABI}/libtwidget_rust.a")
    set(rust_include "${CMAKE_HOME_DIRECTORY}/prebuild/include/twidget_rust")
    foreach(required "${rust_library}" "${rust_include}/twidget_rust.h")
        if(NOT EXISTS "${required}")
            message(FATAL_ERROR "twidget: ${required} is missing: build it with prebuild/build_twidget_rust.sh")
        endif()
    endforeach()
    # What `cargo rustc -- --print native-static-libs` lists besides the libraries below: the unwinder, which the
    # NDK's clang links itself.
    set_property(TARGET "${target}" APPEND PROPERTY LINK_LIBRARIES "${rust_library}")
    # Dependency include paths belong to these sources, not unrelated client components.
    set(cxx_options "-std=c++20;-O2;-fexceptions;-frtti;-fno-fast-math;-fvisibility=hidden")
    set_source_files_properties(${bridge_sources} PROPERTIES
        INCLUDE_DIRECTORIES "${rust_include};${bridge_dir}"
        COMPILE_OPTIONS "${cxx_options}")
    find_package(Threads REQUIRED)
    # Do not mix plain/keyword target_link_libraries signatures used by the client.
    set_property(TARGET "${target}" APPEND PROPERTY LINK_LIBRARIES Threads::Threads m)
    if(ANDROID)
        set_property(TARGET "${target}" APPEND PROPERTY LINK_LIBRARIES android log dl jnigraphics)
    endif()
    set_target_properties("${target}" PROPERTIES TWIDGET_ATTACHED TRUE)
endfunction()

# The client library's share (jni/CMakeLists.txt): the JNI (twidget-client.cpp, WidgetClientNative) of widget-sandbox's
# gesture policy and twidget's CPU filter pass, which are Rust in the client's bundle (libtgrust.a, from
# jni/twidget/client: twidget_client.h), so the client process never maps libtwidget.so. An object library: its own
# flags rather than the client library's (-ffast-math -Oz), and no archive to drop the unreferenced Java_* exports.
function(twidget_client_sources target)
    add_library(twidget_client OBJECT "${_TWIDGET_BRIDGE_DIR}/twidget-client.cpp")
    target_include_directories(twidget_client PRIVATE "${_TWIDGET_BRIDGE_DIR}/client/include")
    set_target_properties(twidget_client PROPERTIES CXX_STANDARD 20 CXX_STANDARD_REQUIRED ON)
    target_compile_options(twidget_client PRIVATE -O2 -fno-fast-math -fvisibility=hidden)
    target_sources("${target}" PRIVATE $<TARGET_OBJECTS:twidget_client>)
endfunction()
