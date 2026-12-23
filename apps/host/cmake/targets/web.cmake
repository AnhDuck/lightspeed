set(SUNSHINE_WEB_SOURCE_DIR "${SUNSHINE_SOURCE_ASSETS_DIR}/common/assets/web")
set(SUNSHINE_WEB_OUTPUT_DIR "${CMAKE_BINARY_DIR}/assets/web")
set(SUNSHINE_WEB_STAMP "${SUNSHINE_WEB_OUTPUT_DIR}/.build-stamp")

# npm ci creates and replaces node_modules while this target runs.  Do not use
# CONFIGURE_DEPENDS for these globs: CMake would record the generated directory
# as part of the source tree, re-run configuration on the next build, and make
# the MSI step rebuild the native targets a second time.  The committed web
# files are still explicit dependencies of the web build command below, and a
# normal configure picks up newly added files.
set(SUNSHINE_WEB_SOURCES)
file(GLOB SUNSHINE_WEB_ROOT_SOURCES
    LIST_DIRECTORIES TRUE
    "${SUNSHINE_WEB_SOURCE_DIR}/*")
list(FILTER SUNSHINE_WEB_ROOT_SOURCES EXCLUDE REGEX "/(node_modules|dist|\\.vite|\\.cache|coverage|test-results|playwright-report)/?$")  # LightSpeed: nor what the browser tests leave behind
foreach(SUNSHINE_WEB_ROOT_SOURCE IN LISTS SUNSHINE_WEB_ROOT_SOURCES)
    if(IS_DIRECTORY "${SUNSHINE_WEB_ROOT_SOURCE}")
        file(GLOB_RECURSE SUNSHINE_WEB_SUBDIR_SOURCES
            LIST_DIRECTORIES FALSE
            "${SUNSHINE_WEB_ROOT_SOURCE}/*")
        list(FILTER SUNSHINE_WEB_SUBDIR_SOURCES EXCLUDE REGEX "/(node_modules|dist|\\.vite|\\.cache|coverage)/")
        list(APPEND SUNSHINE_WEB_SOURCES ${SUNSHINE_WEB_SUBDIR_SOURCES})
    else()
        list(APPEND SUNSHINE_WEB_SOURCES "${SUNSHINE_WEB_ROOT_SOURCE}")
    endif()
endforeach()
file(GLOB_RECURSE SUNSHINE_RELEASE_NOTES "${CMAKE_SOURCE_DIR}/release_notes/*")  # LightSpeed: the page shows them
list(APPEND SUNSHINE_WEB_SOURCES ${SUNSHINE_RELEASE_NOTES})
list(REMOVE_DUPLICATES SUNSHINE_WEB_SOURCES)
# LightSpeed: tools/build.py lets CMake look again when a file was added or is gone. The pages are then made again, because this
# list is only written when it differs. Not CMAKE_CONFIGURE_DEPENDS: making the pages writes two of these files itself.
string(REPLACE "${CMAKE_SOURCE_DIR}/" "" SUNSHINE_WEB_NAMES "${SUNSHINE_WEB_SOURCES}")
file(CONFIGURE OUTPUT "${CMAKE_BINARY_DIR}/web-sources.txt" CONTENT "${SUNSHINE_WEB_NAMES}")

find_program(SUNSHINE_NPM_EXECUTABLE NAMES npm.cmd npm)

# web_ui depends on the entrypoint so deleting it rebuilds the bundle.
# Makefile generators need a build rule for each dependency, not BYPRODUCTS.
if(SUNSHINE_NPM_EXECUTABLE)
    add_custom_command(
        OUTPUT
            "${SUNSHINE_WEB_STAMP}"
            "${SUNSHINE_WEB_OUTPUT_DIR}/index.html"
        COMMAND "${SUNSHINE_NPM_EXECUTABLE}" ci --ignore-scripts --no-audit --no-fund --prefer-offline
        COMMAND "${CMAKE_COMMAND}" -E env
                "SUNSHINE_WEB_OUTPUT_DIR=${SUNSHINE_WEB_OUTPUT_DIR}"
                "${SUNSHINE_NPM_EXECUTABLE}" run build
        COMMAND "${CMAKE_COMMAND}" -E touch "${SUNSHINE_WEB_STAMP}"
        WORKING_DIRECTORY "${SUNSHINE_WEB_SOURCE_DIR}"
        DEPENDS ${SUNSHINE_WEB_SOURCES} "${CMAKE_BINARY_DIR}/web-sources.txt"
        COMMENT "Building the Vibepollo browser interface"
        USES_TERMINAL
    )
    add_custom_target(web_ui DEPENDS
        "${SUNSHINE_WEB_STAMP}"
        "${SUNSHINE_WEB_OUTPUT_DIR}/index.html")
else()
    add_custom_target(web_ui
        COMMAND "${CMAKE_COMMAND}" -E echo "npm is required to build the Vibepollo browser interface"
        COMMAND "${CMAKE_COMMAND}" -E false
        COMMENT "Unable to build the Vibepollo browser interface"
    )
endif()
