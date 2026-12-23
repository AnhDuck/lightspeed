# LightSpeed: the day-to-day build (python tools/build.py host). Quick to build, slower to run.
#
# Never for a release or a speed measurement: it carries a mark, and tools/daily.py refuses it there. The release build
# (build.py host --release) uses nothing of this file, so its compiler commands are the same as without it.
#
# Where the time went (2026-12-22, a laptop from 2017): 45 of the 66 seconds of a small file like upnp.cpp are reading 3,200 headers,
# 2,500 of them Boost (n = 1). Here the compiler reads those once, for all files of both programs together.
# -O1 and not -O0: without any optimisation the biggest file took longer, because there is five times as much to write.

option(LIGHTSPEED_DAILY "Quick to build, slower to run: for trying things out, never for a release or for measuring speed" OFF)

if(LIGHTSPEED_DAILY)
    foreach(_language IN ITEMS C CXX)
        set(CMAKE_${_language}_FLAGS_RELEASE "-O1 -DNDEBUG")
    endforeach()
    # A compiler needs 1.0 to 1.4 GB here for most files and up to 2.4 for the ones in _big below (n = 90 files), so one of those
    # and two others fit in the same 5 GB. build.py passes -j 3, which counts both pools together.
    set_property(GLOBAL PROPERTY JOB_POOLS compile=3 link=1 big=1)
endif()

# Whether a file gets to Boost.Log, Boost.Asio or nlohmann/json, itself or through our own headers. Only decides about
# speed: loading the shared headers takes seconds, which a file that needs none of them can do without.
function(_lightspeed_is_heavy file result)
    get_filename_component(file "${file}" ABSOLUTE)
    string(MD5 _key "${file}")
    get_property(_known GLOBAL PROPERTY LIGHTSPEED_HEAVY_${_key})
    if("${_known}" STREQUAL "")
        set_property(GLOBAL PROPERTY LIGHTSPEED_HEAVY_${_key} OFF)      # so that headers in a circle end
        set(_known OFF)
        file(STRINGS "${file}" _lines REGEX "^[ \t]*#[ \t]*include")
        if("${_lines}" MATCHES "<(boost/(log|asio|process|property_tree|format|beast)|nlohmann/|Simple-Web-Server/)|\"([a-z./_]*/)?(logging|utility|platform/common|thread_safe)\\.h\"")     # these four by name: opening every header took 13 s
            set(_known ON)
        else()
            get_filename_component(_here "${file}" DIRECTORY)
            set(_inner OFF)
            foreach(_line IN LISTS _lines)
                if(_line MATCHES "\"([^\"]+)\"")
                    foreach(_folder IN ITEMS "${_here}" "${CMAKE_SOURCE_DIR}")
                        if(EXISTS "${_folder}/${CMAKE_MATCH_1}")
                            _lightspeed_is_heavy("${_folder}/${CMAKE_MATCH_1}" _inner)
                            break()
                        endif()
                    endforeach()
                    if(_inner)
                        set(_known ON)
                        break()
                    endif()
                endif()
            endforeach()
        endif()
        set_property(GLOBAL PROPERTY LIGHTSPEED_HEAVY_${_key} ${_known})
    endif()
    set(${result} ${_known} PARENT_SCOPE)
endfunction()

# These never run beside each other: with three at a time they ran out of memory and had to start over (2026-12-22)
set(_lightspeed_big nvhttp confighttp confighttp_playnite webrtc_stream process stream video update platform/windows/display_helper_integration
        platform/windows/playnite_integration platform/windows/virtual_display_sunshine)

# Compiles the files of a program as two groups of their own, in the same way as before:
# * the big ones, because CMake can only give a whole target a pool;
# * the others, because every file of a target waits for whatever the target waits for. For the PC program that is the web pages
#   and three helper programs, minutes in which nothing could be compiled. Only putting it together needs those.
function(_lightspeed_in_groups target)
    get_target_property(_sources ${target} SOURCES)
    foreach(_name IN LISTS _lightspeed_big)
        list(APPEND _names "${CMAKE_SOURCE_DIR}/src/${_name}.cpp")
    endforeach()
    foreach(_source IN LISTS _sources)
        get_filename_component(_path "${_source}" ABSOLUTE)
        if(_path IN_LIST _names)
            list(APPEND _big "${_source}")
        elseif(_source MATCHES "\\.(c|cpp)$")
            list(APPEND _code "${_source}")
        else()
            list(APPEND _rest "${_source}")
        endif()
    endforeach()
    foreach(_group IN ITEMS big code)
        add_library(${target}_${_group} OBJECT ${_${_group}})
        list(APPEND _rest $<TARGET_OBJECTS:${target}_${_group}>)
        foreach(_property IN ITEMS INCLUDE_DIRECTORIES COMPILE_DEFINITIONS COMPILE_OPTIONS LINK_LIBRARIES CXX_STANDARD)
            get_target_property(_value ${target} ${_property})
            if(_value)
                set_property(TARGET ${target}_${_group} PROPERTY ${_property} "${_value}")
            endif()
        endforeach()
        target_precompile_headers(${target}_${_group} REUSE_FROM lightspeed_headers)
        add_dependencies(${target}_${_group} lightspeed_headers_sum)
    endforeach()
    set_target_properties(${target}_big PROPERTIES JOB_POOL_COMPILE big)
    set_property(TARGET ${target} PROPERTY SOURCES ${_rest})
    set_target_properties(${target} PROPERTIES LINKER_LANGUAGE CXX)
    foreach(_name IN ITEMS nvhttp confighttp)     # without tidying their memory these need more than 2.5 GB
        set_property(SOURCE "${CMAKE_SOURCE_DIR}/src/${_name}.cpp" TARGET_DIRECTORY ${target}
                APPEND PROPERTY COMPILE_OPTIONS --param=ggc-min-expand=15 --param=ggc-min-heapsize=32768)
    endforeach()
endfunction()

# Call it once the program has all its files and libraries.
function(lightspeed_daily target)
    if(NOT LIGHTSPEED_DAILY)
        return()
    endif()
    if(NOT TARGET lightspeed_headers)
        add_library(lightspeed_headers OBJECT "${CMAKE_SOURCE_DIR}/cmake/daily/headers.cpp")
        target_link_libraries(lightspeed_headers PRIVATE ${Boost_LIBRARIES})
        target_include_directories(lightspeed_headers PRIVATE "${CMAKE_SOURCE_DIR}/cmake/daily")
        target_compile_options(lightspeed_headers PRIVATE -fpch-preprocess ${SUNSHINE_COMPILE_OPTIONS})
        # by name, not by path: every checkout then makes the same file, and so shares it through the compiler cache
        target_precompile_headers(lightspeed_headers PRIVATE <common_headers.h>)
        # The compiler cache reads this instead of all 900 MB of shared headers again for every file (CCACHE_PCH_EXTSUM in build.py)
        get_target_property(_folder lightspeed_headers BINARY_DIR)
        set(_shared "${_folder}/CMakeFiles/lightspeed_headers.dir/cmake_pch.hxx.gch")
        add_custom_command(OUTPUT "${_shared}.sum" COMMAND "${CMAKE_COMMAND}" -E sha256sum "${_shared}" > "${_shared}.sum" DEPENDS "${_shared}" VERBATIM)
        add_custom_target(lightspeed_headers_sum DEPENDS "${_shared}.sum")
        # The library for screens took 470 s for 24 small files, most of it reading these two (n = 1)
        foreach(_library IN ITEMS libdisplaydevice_windows libdisplaydevice_common)
            target_precompile_headers(${_library} PRIVATE <nlohmann/json.hpp>)
            target_compile_options(${_library} PRIVATE -fpch-preprocess)
        endforeach()
        target_precompile_headers(libdisplaydevice_windows PRIVATE <display_device/windows/types.h>)
        set_source_files_properties("${CMAKE_SOURCE_DIR}/third-party/libdisplaydevice/src/common/logging.cpp"
                TARGET_DIRECTORY libdisplaydevice_common PROPERTIES SKIP_PRECOMPILE_HEADERS ON)     # defines something before its first header
    endif()
    target_sources(${target} PRIVATE "${CMAKE_SOURCE_DIR}/cmake/daily/mark.cpp")      # needs no shared headers, so the loop below leaves them out
    target_precompile_headers(${target} REUSE_FROM lightspeed_headers)
    get_target_property(_sources ${target} SOURCES)
    # audio.cpp defines INITGUID before the first Windows header, and that has to stay the first. The others have a BOOST_LOG of their own.
    set(_own "/platform/windows/(audio|display_helper_v2/(golden_health|snapshot|snapshot_codec))\\.cpp$")
    set(_with 0)
    foreach(_source IN LISTS _sources)
        if(_source MATCHES "\\.(c|cpp)$")
            set(_heavy OFF)
            if(_source MATCHES "\\.cpp$" AND NOT _source MATCHES "${_own}")
                _lightspeed_is_heavy("${_source}" _heavy)
            endif()
            if(_heavy)
                math(EXPR _with "${_with} + 1")
                # only these: the compiler cache doesn't keep a file that has this option and no shared headers
                set_property(SOURCE "${_source}" TARGET_DIRECTORY ${target} APPEND PROPERTY COMPILE_OPTIONS -fpch-preprocess)
            else()
                set_source_files_properties("${_source}" TARGET_DIRECTORY ${target} PROPERTIES SKIP_PRECOMPILE_HEADERS ON)
            endif()
        endif()
    endforeach()
    if(target STREQUAL "sunshine")
        _lightspeed_in_groups(${target})
    else()
        add_dependencies(${target} lightspeed_headers_sum)
    endif()
    message(STATUS "Day-to-day build: ${_with} files of ${target} share their headers")
endfunction()
