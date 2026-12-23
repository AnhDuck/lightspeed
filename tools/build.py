"""The only way to build LightSpeed. It leaves the PC usable: someone may be working on it meanwhile.

  python tools/build.py android              # build, and install on the test phone if this PC has one
  python tools/build.py android --no-install
  python tools/build.py android --release    # the one for other people: smaller, and checked before a release
  python tools/build.py android --test '*QuickestConnectionTest'   # run app tests, no phone needed
  python tools/build.py host [target]        # build the PC program, day-to-day: quick to build, slower to run
  python tools/build.py host --release       # the real one, for installing, for speed measurements and for a release
  python tools/build.py host "src/config.cpp^"                     # compile one file of it, to see whether it does
  python tools/build.py host-tests [name]    # build and run the PC program's unit tests, all or the matching ones

The release builds and all tests of a kind belong on GitHub's computers: python tools/ci.py. Here they need --here and the reason,
such as --here "to race it": installing something on our own devices or measuring it. Any other build stops after MINUTES_HERE.

Every build runs inside a Windows job object, so these hold whatever the build tools try:
  * the whole build together can never use more than MEMORY_LIMIT_GB
  * it runs at the lowest priority, or below normal on a PC only used for development (one that has
    the file ~/.lightspeed/dev-only-pc), so whatever else is open still gets the processor first
  * nothing it started survives it, including when the build is cancelled
Only one build runs at a time; a second one waits. The number of compilers is capped in
apps/host/CMakeLists.txt and apps/android/gradle.properties, not here, so it cannot be overridden
from a command line. Ten compilers and Gradle at once took 9 GB and froze a PC, so keep these limits.

The day-to-day build of the PC program goes to a folder of its own (ls-build/host-daily, the release build is ls-build/host).
It carries a mark: the speed tools and the installers refuse it (tools/daily.py).

A new output folder for the PC program (LS_BUILD) gets a link "source" to the checkout it is made for, and compiles
through that. So every checkout has the same paths, and a file that any of them compiled before comes out of the shared
compiler cache in a moment. An output folder only ever builds the checkout it was made for.
"""
import _winapi
import argparse
import atexit
import ctypes
import json
import os
import re
import shutil
import subprocess
import sys
import threading
import time
from ctypes import wintypes
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import web_pages  # noqa: E402
try:
    import spent  # noqa: E402    our own time budget; the public copy has neither this nor phone.py
except ImportError:
    spent = None

ROOT = Path(__file__).resolve().parent.parent
MEMORY_LIMIT_GB = 5
MINUTES_HERE = 8            # GitHub makes and tests everything in about 7
ON_GITHUB = os.environ.get("GITHUB_ACTIONS") == "true"      # nobody works on those computers: all 4 cores and 16 GB are for this
MSYS = os.environ.get("LS_MSYS", (Path.home() / "scratch/ls-msys/msys64").as_posix())
BUILDS = Path.home() / "scratch/ls-build"
HOST_OUT = Path(os.environ.get("LS_BUILD") or BUILDS / "host").as_posix()        # the release build; the others are named after it
DAILY_OUT = HOST_OUT + "-daily"
_JAVA = [Path.home() / "scratch/ls-jdk21", *sorted(Path("C:/Program Files/Eclipse Adoptium").glob("jdk-21*"), reverse=True)]
JAVA_HOME = os.environ.get("LS_JAVA_HOME") or next((p.as_posix() for p in _JAVA if p.exists()), "")
PHONE = ROOT / "tools/phone.py"
DEV_ONLY_PC = Path.home() / ".lightspeed" / "dev-only-pc"
APK = "apps/android/app/build/outputs/apk/nonRoot_game/release/app-nonRoot_game-arm64-v8a-release.apk"

HOST_SCRIPT = """
set -e
# RELEASE_DATE is compiled into every file, so a changing one would rebuild everything each time
export RELEASE_DATE=2026-12-22T01:39:02Z
export BUILD_VERSION={version} BRANCH=main COMMIT=lightspeed PROCESSOR_ARCHITECTURE=AMD64 PROGRAMFILES='C:/Program Files'
# DEPEND: goes by the list of headers the compiler writes anyway, instead of first reading them all itself (10 of 32 s, n = 1)
export CCACHE_DIR='{cache}' CCACHE_MAXSIZE=5G CCACHE_BASEDIR='{out}' CCACHE_DEPEND=1 {cache_options}
{upgrade}[ -f '{out}/build.ninja' ] || cmake -G Ninja -S '{source}' -B '{out}' \
  -DCMAKE_BUILD_TYPE=Release $(command -v ccache >/dev/null && echo -DCMAKE_C_COMPILER_LAUNCHER=ccache -DCMAKE_CXX_COMPILER_LAUNCHER=ccache) {options}
# Several of the largest files at once can run out of memory, so whatever failed is tried again two at a
# time, and then alone. Going straight to one at a time took far too long when many had failed.
# Code that is simply wrong is not tried again: it would only fail three times.
log='{out}/last-build.log'
build() {{ ninja {jobs} "$@" -C '{out}' {target} 2>&1 | tee "$log"; return ${{PIPESTATUS[0]}}; }}
memory() {{ ! grep -q ' error: ' "$log" || grep -qiE 'out of memory|memory exhausted|not enough memory|cannot allocate|bad_alloc|paging file' "$log"; }}
build -k 0 || {{ memory && build -k 0 -j 2; }} || {{ memory && build -j 1; }}
"""
HOST_OPTIONS = "-DBUILD_TESTS=OFF -DBUILD_DOCS=OFF -DSUNSHINE_ENABLE_PYROWAVE=OFF -DSUNSHINE_ENABLE_WEBRTC=OFF"
DAILY_OPTIONS = HOST_OPTIONS + " -DLIGHTSPEED_DAILY=ON"
TEST_OPTIONS = "-DLIGHTSPEED_TEST_HEADERS=ON"

k32 = ctypes.WinDLL("kernel32", use_last_error=True)
k32.CreateJobObjectW.restype = k32.CreateMutexW.restype = k32.GetCurrentProcess.restype = wintypes.HANDLE
k32.AssignProcessToJobObject.argtypes = [wintypes.HANDLE, wintypes.HANDLE]
k32.SetInformationJobObject.argtypes = [wintypes.HANDLE, ctypes.c_int, ctypes.c_void_p, wintypes.DWORD]
k32.WaitForSingleObject.argtypes = [wintypes.HANDLE, wintypes.DWORD]
k32.TerminateJobObject.argtypes = [wintypes.HANDLE, wintypes.UINT]
k32.QueryInformationJobObject.argtypes = [wintypes.HANDLE, ctypes.c_int, ctypes.c_void_p, wintypes.DWORD, ctypes.c_void_p]


class BasicLimits(ctypes.Structure):
    _fields_ = [("PerProcessUserTimeLimit", ctypes.c_int64), ("PerJobUserTimeLimit", ctypes.c_int64),
                ("LimitFlags", wintypes.DWORD), ("MinimumWorkingSetSize", ctypes.c_size_t),
                ("MaximumWorkingSetSize", ctypes.c_size_t), ("ActiveProcessLimit", wintypes.DWORD),
                ("Affinity", ctypes.c_size_t), ("PriorityClass", wintypes.DWORD), ("SchedulingClass", wintypes.DWORD)]


class ExtendedLimits(ctypes.Structure):
    _fields_ = [("Basic", BasicLimits), ("Io", ctypes.c_uint64 * 6), ("ProcessMemoryLimit", ctypes.c_size_t),
                ("JobMemoryLimit", ctypes.c_size_t), ("PeakProcessMemoryUsed", ctypes.c_size_t),
                ("PeakJobMemoryUsed", ctypes.c_size_t)]


class Used(ctypes.Structure):
    _fields_ = [("User", ctypes.c_int64), ("Kernel", ctypes.c_int64), ("rest", ctypes.c_int64 * 4)]


PRIORITY, JOB_MEMORY, KILL_ON_CLOSE, IDLE_PRIORITY, BELOW_NORMAL_PRIORITY = 0x20, 0x200, 0x2000, 0x40, 0x4000


def contain(memory_gb=14 if ON_GITHUB else MEMORY_LIMIT_GB):
    """Put this process, and so everything it starts, in a job that cannot exceed the limits."""
    job = k32.CreateJobObjectW(None, None)
    limits = ExtendedLimits()
    limits.Basic.LimitFlags = PRIORITY | JOB_MEMORY | KILL_ON_CLOSE
    limits.Basic.PriorityClass = BELOW_NORMAL_PRIORITY if DEV_ONLY_PC.exists() else IDLE_PRIORITY
    limits.JobMemoryLimit = int(memory_gb * 1024 ** 3)
    if not k32.SetInformationJobObject(job, 9, ctypes.byref(limits), ctypes.sizeof(limits)) or \
            not k32.AssignProcessToJobObject(job, k32.GetCurrentProcess()):
        sys.exit(f"Could not limit the build (Windows error {ctypes.get_last_error()}), so it was not started.")
    return job  # the handle closes when this process ends, which ends everything in the job


def stop_after(minutes, job):
    """A day-to-day build that turns out to be a big one goes to GitHub instead of filling this PC."""
    def stop():
        print(f"STOPPED after {minutes:g} min: this is too much for this PC. GitHub's computers do all of it in about 7: commit, then python tools/ci.py\n"
              "The program it made comes with --get. What was compiled here is kept, so the same command goes on from there.\n"
              'Only if it must be made here: add --here "the reason"', flush=True)
        k32.TerminateJobObject(job, 1)
    timer = threading.Timer(minutes * 60, stop)
    timer.daemon = True
    timer.start()


def report(job, asked, began):
    """What the build took. Processor time says more than the clock: other work on the PC can double the clock."""
    used, most = Used(), ExtendedLimits()
    k32.QueryInformationJobObject(job, 1, ctypes.byref(used), ctypes.sizeof(used), None)
    k32.QueryInformationJobObject(job, 9, ctypes.byref(most), ctypes.sizeof(most), None)
    waited = f" after waiting {began - asked:.0f} s for another build" if began - asked > 2 else ""
    print(f"Took {time.time() - began:.0f} s{waited}; {(used.User + used.Kernel) / 1e7:.0f} s of processor time, "
          f"at most {most.PeakJobMemoryUsed / 1024 ** 3:.1f} GB of memory.", flush=True)


def one_at_a_time():
    mutex = k32.CreateMutexW(None, False, "Local\\LightSpeedBuild")
    if k32.WaitForSingleObject(mutex, 0) not in (0, 0x80):
        print("Another LightSpeed build is running; waiting for it to finish.", flush=True)
        k32.WaitForSingleObject(mutex, 0xFFFFFFFF)
    return mutex


def source_for(out):
    """The path this folder compiles this checkout through."""
    cache, link = out / "CMakeCache.txt", out / "source"
    if cache.exists():  # the folder keeps building the checkout it was made for, whichever one asks
        made_for = Path(re.search(r"^CMAKE_HOME_DIRECTORY:INTERNAL=(.*)$", cache.read_text(encoding="utf-8"), re.M)[1])
        if ROOT not in made_for.resolve().parents:
            sys.exit(f"{out} builds {made_for.resolve()}, not this checkout. Set LS_BUILD to a folder of its own.")
        if link not in made_for.parents:
            return ROOT     # made before there was a compiler cache; delete CMakeCache.txt and build.ninja to start using it
    out.mkdir(parents=True, exist_ok=True)
    if not os.path.lexists(link):
        _winapi.CreateJunction(str(ROOT), str(link))
    if link.resolve() != ROOT:
        sys.exit(f"{link} leads to {link.resolve()}, not to this checkout. Set LS_BUILD to a folder of its own.")
    return link


def run_in_msys(script):
    env = {**os.environ, "MSYSTEM": "UCRT64", "CHERE_INVOKING": "1", "MSYS2_PATH_TYPE": "minimal"}
    env.pop("PSMODULEPATH", None)       # started from PowerShell 7 this names its modules, and then Windows PowerShell lacks Get-FileHash
    return subprocess.run([f"{MSYS}/usr/bin/bash.exe", "-lc", script], env=env).returncode


def npm_for(out):
    """Stands in for npm: web pages made before from the same files are copied (tools/web_pages.py)."""
    if npm := shutil.which("npm.cmd"):
        call = out / "npm.cmd"
        text = f'@"{sys.executable}" "{ROOT / "tools/web_pages.py"}" "{npm}" "{BUILDS / "web-pages"}" %*\n'
        if not call.exists() or call.read_text() != text:
            call.write_text(text)
        return f" -DSUNSHINE_NPM_EXECUTABLE='{call.as_posix()}'"
    return ""


def page_files_differ(out, source):
    """Ninja stops at a deleted file and doesn't see a new one, until CMake has made its list again."""
    listed = Path(out, "web-sources.txt")
    return listed.exists() and set(listed.read_text(encoding="utf-8").split(";")) != \
        {path.relative_to(source).as_posix() for path in web_pages.files(web_pages.parts(source), tests=True)}


def build_host(target, out=None, folder="apps/host", options=HOST_OPTIONS):
    out = Path(out or HOST_OUT)
    source = source_for(out) / folder
    upgrade = cache_options = ""
    jobs = "-j 4" if ON_GITHUB else ""      # there without the pools of apps/host/CMakeLists.txt
    if "-DLIGHTSPEED_" in options:
        # Without the first it doesn't keep files with precompiled headers. Without the second it doesn't know what c++.exe is, and
        # then only takes such headers when no file in them has a new date, which in a new folder is never
        cache_options = "CCACHE_SLOPPINESS=pch_defines,time_macros CCACHE_COMPILERTYPE=gcc CCACHE_PCH_EXTSUM=true"
    if "-DLIGHTSPEED_DAILY" in options:
        jobs = "-j 3"       # one of its big files and two others fit in the memory limit; see apps/host/cmake/daily/daily.cmake
    if folder == "apps/host":
        npm, cache = npm_for(out), out / "CMakeCache.txt"
        options += npm
        if cache.exists() and (npm and (out / "npm.cmd").as_posix() not in cache.read_text(encoding="utf-8") or page_files_differ(out, source)):
            upgrade = f"cmake {npm} '{out.as_posix()}'\n"       # the first is a folder from before 2026-12-23
    target = re.sub(r"(\S+)\^", lambda m: f"{(source / m[1]).as_posix()}^" if (source / m[1]).exists() else m[0], target)
    version = (ROOT / "apps/host/lightspeed-version.txt").read_text().strip()
    return run_in_msys(HOST_SCRIPT.format(out=out.as_posix(), source=source.as_posix(), target=target, version=version,
                                          options=options, cache=(BUILDS / "ccache").as_posix(),
                                          upgrade=upgrade, cache_options=cache_options, jobs=jobs))


def test_host(name):
    """The PC program's unit tests, which don't need the program itself. Compiles only the matching ones."""
    out, folder = Path(HOST_OUT + "-tests"), "apps/host/tests"
    if code := build_host("build.ninja", out, folder, TEST_OPTIONS):      # so that new tests are known
        return code
    known = re.findall(r"^build ((?:\w+/)*(test_\w+)\.exe)\b", (out / "build.ninja").read_text(encoding="utf-8"), re.M)
    wanted = [path for path, short in known if re.search(name, short)]
    code = wanted and build_host(" ".join(wanted), out, folder, TEST_OPTIONS)
    if code:
        print("Some of these tests don't compile, see above. Running the others.", flush=True)
    return run_in_msys(f"ctest --test-dir '{out.as_posix()}' -R '{name}' -j {4 if ON_GITHUB else 2} --timeout 120 --output-on-failure --no-tests=error") or code


def host_inputs(targets="sunshine sunshinesvc", out=HOST_OUT):
    """Every file that goes into these programs, as ninja knows it."""
    ninja = f"{MSYS}/ucrt64/bin/ninja.exe"
    r = subprocess.run([ninja, "-C", out, "--quiet", "-t", "inputs", *targets.split()], capture_output=True, text=True)
    if r.returncode or not r.stdout.strip():
        sys.exit(f"Can't tell what the PC program is made of: {r.stderr.strip() or 'nothing found'}")
    return [line.replace("\\", "/") for line in r.stdout.splitlines()]


def compiled_tests():
    """(their folder, the unit tests that are compiled for exactly this code, how many there are in all). Compiles nothing: -n only says what would be done."""
    ours = lambda out: (m := re.search(r"^CMAKE_HOME_DIRECTORY:INTERNAL=(.*)$", (out / "CMakeCache.txt").read_text(encoding="utf-8"), re.M)) \
        and Path(m[1]).resolve() == (ROOT / "apps/host/tests").resolve()
    # LS_BUILD may say another folder than the one they were compiled in for this checkout
    out = next((out for out in (Path(HOST_OUT + "-tests"), *BUILDS.glob("*-tests")) if (out / "build.ninja").exists() and ours(out)), None)
    if not out:
        return None, [], 0
    known = re.findall(r"^build ((?:\w+/)*(test_\w+)\.exe)\b", (out / "build.ninja").read_text(encoding="utf-8"), re.M)
    env = {**os.environ, "PATH": f"{MSYS}/ucrt64/bin;{os.environ['PATH']}"}
    up_to_date = lambda exe: "no work to do" in subprocess.run([f"{MSYS}/ucrt64/bin/ninja.exe", "-C", str(out), "-n", exe],
                                                               capture_output=True, text=True, env=env).stdout
    return out, [name for exe, name in known if (out / exe).exists() and up_to_date(exe)], len(known)


def host_links(out=HOST_OUT):
    """{program: (its compiled files in order, the options and libraries it is put together with)}"""
    found = {}
    for block in re.split(r"^build ", (Path(out) / "build.ninja").read_text(encoding="utf-8"), flags=re.M)[1:]:
        if m := re.match(r"(\S+\.(?:exe|dll))\b.*?: \w*_LINKER__\S+ (.*)", block):
            if (Path(out) / m[1]).exists():
                files = re.findall(r"\S+\.obj", m[2].split(" | ")[0])
                found[m[1]] = files, re.findall(r"^  ((?:LINK_|FLAGS).*?) *$", block, re.M)
    return found


def gradle(*args):
    env = {**os.environ, "JAVA_HOME": JAVA_HOME}
    sdk = Path(os.environ["LOCALAPPDATA"], "Android/Sdk")       # where Android Studio puts it; a new checkout has no local.properties to say so
    if "ANDROID_HOME" not in env and sdk.exists():
        env["ANDROID_HOME"] = str(sdk)
    if ON_GITHUB:
        args = ["-Dorg.gradle.workers.max=4", "-Dorg.gradle.jvmargs=-Xmx4g", *args]
    # --profile writes how long each step took to apps/android/build/reports/profile
    return subprocess.run([str(ROOT / "apps/android/gradlew.bat"), "--console=plain", "-q", "--profile", *args], cwd=ROOT / "apps/android", env=env).returncode


def build_android(install, release=False):
    code = gradle(*([] if release else ["-Pquick"]), "assembleNonRoot_gameRelease")
    if code:
        return code
    folder = (ROOT / (APK if release else APK.replace("/build/", "/build-quick/"))).parent
    # Gradle says what it made: without the signing key the name is another one
    app = folder / json.loads((folder / "output-metadata.json").read_text(encoding="utf-8"))["elements"][0]["outputFile"]
    if not install or not PHONE.exists():
        print(f"The app: {app}")
        return 0
    return subprocess.run([sys.executable, str(PHONE), "install", str(app)]).returncode


def test_android(tests):
    return gradle("-Pquick", ":app:testNonRoot_gameReleaseUnitTest", "--tests", tests)      # quick, so that it shares its compiled code with the day-to-day app


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("what", choices=["host", "host-tests", "android"])
    ap.add_argument("target", nargs="?", help="host: what to build; host-tests: which tests, as a regular expression")
    ap.add_argument("--release", action="store_true", help="the real thing for other people, slower to build")
    ap.add_argument("--no-install", action="store_true")
    ap.add_argument("--test", metavar="NAME", help="android: run the matching tests instead of building the app")
    ap.add_argument("--here", metavar="WHY", help="a release build, all tests or a long build on this PC instead of on GitHub's")
    a = ap.parse_args()
    if spent and not a.here and (a.release and not a.target or a.what == "host-tests" and a.target in (None, ".", ".*") or a.test and re.fullmatch(r"[*.]*(com\.limelight\.)?\*(Test)?", a.test)):
        sys.exit("This is the whole set, up to half an hour of this PC. GitHub's computers do it, all parts at the same time: python tools/ci.py\n"
                 "What it built comes with --get. Only what must be installed or measured here is built here: add --here \"the reason\"")
    asked = time.time()
    lock, job, began = one_at_a_time(), contain(), time.time()
    atexit.register(report, job, asked, began)
    if spent:
        spent.start("app tests" if a.test else f"build {a.what}")
        if not a.here:
            stop_after(MINUTES_HERE, job)
    if a.what == "host":
        target = a.target or "sunshine sunshinesvc"
        if not a.release and "package" in target:
            sys.exit("An installer is made of the release build. Add --release")
        code = build_host(target) if a.release else build_host(target, DAILY_OUT, options=DAILY_OPTIONS)
        if not code and not a.release:
            print(f"Day-to-day build, in {DAILY_OUT}. To install it or measure its speed, build it with --release.")
        sys.exit(code)
    if a.what == "host-tests":
        sys.exit(test_host(a.target or "."))
    sys.exit(test_android(a.test) if a.test else build_android(not a.no_install, a.release))
