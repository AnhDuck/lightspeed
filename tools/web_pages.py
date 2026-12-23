"""What the PC program's build calls instead of npm, so its web pages are only made again when something in them changed.

  python tools/web_pages.py NPM STORE ci ...      # in the folder of one of the two interfaces, as npm itself would be called
  python tools/web_pages.py NPM STORE run build

build.py puts this in place of npm (SUNSHINE_NPM_EXECUTABLE); nobody calls it by hand. Ninja goes by the dates of files, and
every switch of branch and every new checkout gives them new dates. Making the pages took 5 to 9 minutes each time (2026-12-22).
This goes by what is in the files: pages made from exactly the same files, by any checkout, come out of STORE.
"""
import hashlib
import os
import re
import shutil
import subprocess
import sys
import time
from pathlib import Path

LEFT_OUT = {"node_modules", "dist", ".vite", ".cache", "coverage", "test-results", "playwright-report"}      # the same as in cmake/targets/web.cmake
TESTS = re.compile(r"e2e$|playwright")     # beside the pages, only in the interface's own folder
MADE = {"web/generated/tokens.ts", "web/styles/tokens.css"}       # every build writes these again, from files that do count
OUTPUT = {"web": "SUNSHINE_WEB_OUTPUT_DIR", "web-legacy": "SUNSHINE_LEGACY_WEB_OUTPUT_DIR"}
KEEP = 12       # different versions of the pages


def parts(host):
    """The two interfaces use each other's files, and the old one shows the release notes."""
    return [host / "src_assets/common/assets/web", host / "src_assets/common/assets/web-legacy", host / "release_notes"]


def files(folders, tests=False):
    """The files the pages are made of; with tests, also their tests."""
    for folder in folders:
        for at, inside, names in os.walk(folder):
            beside = lambda name: not tests and Path(at) == folder and TESTS.match(name)
            inside[:] = sorted(d for d in inside if d not in LEFT_OUT and not beside(d))
            yield from (Path(at, name) for name in sorted(names) if not beside(name))


def digest(folders, *more, tests=False):
    """What is in these files."""
    h = hashlib.sha256("\0".join(more).encode())
    for folder in folders:
        for path in files([folder], tests):
            if (inner := path.relative_to(folder.parent).as_posix()) not in MADE:
                data = path.read_bytes()
                h.update(f"\0{inner}\0{len(data)}\0".encode() + data)
    return h.hexdigest()


def fill(source, target):
    """target becomes exactly what source is, as Vite's emptyOutDir does."""
    if target.exists():
        for item in target.iterdir():
            shutil.rmtree(item) if item.is_dir() and not item.is_symlink() else item.unlink()
    shutil.copytree(source, target, dirs_exist_ok=True)


def install(app, node, run):
    """run is npm ci. Not needed when the packages in node_modules are still the ones the interface asks for."""
    began = time.time()
    lock = hashlib.sha256((app / "package-lock.json").read_bytes() + (app / "package.json").read_bytes() + node.encode()).hexdigest()
    mark = app / "node_modules" / ".lightspeed-installed"       # npm ci removes the whole folder, and so this
    if mark.exists() and mark.read_text() == lock:
        return 0
    code = run()
    if not code and mark.parent.is_dir():
        mark.write_text(lock)
    print(f"{app.name}: packages installed in {time.time() - began:.0f} s", flush=True)
    return code


def node_version(npm):
    return subprocess.run([str(Path(npm).with_name("node.exe" if os.name == "nt" else "node")), "--version"], capture_output=True, text=True).stdout


def packages(app, log=None):
    """For the page tests: a build that found its pages ready-made didn't install these. Gives back npm, or None if that isn't there or failed."""
    npm = shutil.which("npm.cmd" if os.name == "nt" else "npm")
    get = lambda: subprocess.run([npm, "ci", "--ignore-scripts", "--no-audit", "--no-fund", "--prefer-offline"], cwd=app, stdout=log, stderr=log).returncode
    return npm if npm and not install(app, node_version(npm), get) else None


def main():
    npm, store, args = sys.argv[1], Path(sys.argv[2]), sys.argv[3:]
    app = Path.cwd().resolve()      # not through the link in the build folder: Vite then takes its own files for someone else's
    # What npm starts looks for node on the search path, and MSYS2 leaves Windows' own folders out of that
    env = {**os.environ, "PATH": str(Path(npm).parent) + os.pathsep + os.environ["PATH"]}
    run = lambda: subprocess.run([npm, *args], cwd=app, env=env).returncode
    if app.name not in OUTPUT or args[0] != "ci" and args != ["run", "build"]:
        return run()
    node = node_version(npm)
    made_of = parts(app.parents[3])
    key = digest(made_of, node)
    kept = store / key[:32] / app.name
    # Making the new pages also checks the types in their tests, which Playwright doesn't. So that check still runs for changed tests
    checked = store / f"{digest(made_of, node, tests=True)[:32]}.checked"
    new = app.name == "web"     # it does that check, for which the old one's packages must be there too
    began = time.time()

    if args[0] == "ci":
        if (kept / "index.html").exists() and checked.exists():
            return 0
        return install(app, node, run)

    out = Path(os.environ[OUTPUT[app.name]])
    if (kept / "index.html").exists():
        if new and not checked.exists():
            if code := subprocess.run([npm, "exec", "--no", "--", "vue-tsc", "--noEmit", "-p", "tsconfig.app.json"], cwd=app, env=env).returncode:
                return code
            checked.touch()
            print(f"{app.name}: only the tests changed; their types are checked", flush=True)
        fill(kept, out)
        os.utime(out / "index.html")        # e2e/serve.mjs refuses a page older than its files
        os.utime(kept.parent)
        print(f"{app.name}: these pages were made before", flush=True)
        return 0
    if code := run():
        return code
    part = store / f"{key[:32]}.{app.name}.part"
    shutil.rmtree(part, ignore_errors=True)
    shutil.copytree(out, part)
    kept.parent.mkdir(parents=True, exist_ok=True)
    part.rename(kept)
    if new:
        checked.touch()
    for old in sorted((d for d in store.iterdir() if d.is_dir()), key=lambda d: d.stat().st_mtime)[:-KEEP]:
        shutil.rmtree(old, ignore_errors=True)
    print(f"{app.name}: pages made in {time.time() - began:.0f} s", flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
