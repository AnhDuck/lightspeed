"""Test the settings pages in a real browser, both the new and the old one. 4.5 minutes on a laptop from 2017 (n = 1).

  python tools/build.py host web_ui      # first, after changing a page
  python tools/test_pages.py             # everything
  python tools/test_pages.py ui.spec -g "traps focus"      # or some, in Playwright's own words
"""
import os
import re
import subprocess
import sys
import urllib.request
import zipfile
from concurrent import futures
from pathlib import Path

import web_pages

try:
    import spent        # our own time budget; the public copy doesn't have it
except ImportError:
    spent = None

WEB = Path(__file__).parents[1] / "apps/host/src_assets/common/assets/web"
BROWSERS = Path(os.environ["LOCALAPPDATA"]) / "ms-playwright"
SOURCE = "https://cdn.playwright.dev/dbazure/download/playwright/builds/"


def browser():
    """Playwright's own installer gets stuck unpacking with this Node (26, 2026-12-22), so this does it."""
    listed = (WEB / "node_modules/playwright-core/browsers.json").read_text()
    for name, folder, file in (("chromium-headless-shell", "chromium_headless_shell", "chromium/{}/chromium-headless-shell-win64.zip"),
                               ("winldd", "winldd", "winldd/{}/winldd-win64.zip")):
        version = re.search(rf'"name": "{name}",\s*"revision": "(\d+)"', listed)[1]
        there = BROWSERS / f"{folder}-{version}"
        if (there / "INSTALLATION_COMPLETE").exists():
            continue
        print(f"Getting {name} {version} from Playwright...", flush=True)
        archive, _ = urllib.request.urlretrieve(SOURCE + file.format(version))
        with zipfile.ZipFile(archive) as z:
            z.extractall(there)
        os.remove(archive)
        (there / "INSTALLATION_COMPLETE").touch()


def main():
    some = sys.argv[1:]
    # The type check below reads the old interface's files too, and those need their own packages
    with futures.ThreadPoolExecutor() as both:
        npm, *others = both.map(web_pages.packages, [WEB] if some else [WEB, WEB.with_name("web-legacy")])
    if not npm or not all(others):
        sys.exit("The page tests need Node.js with npm, and the packages it installs")
    browser()
    if spent:
        spent.start("page tests")
    npx = "npx.cmd" if os.name == "nt" else "npx"
    # Beside each other. The second checks the types in the tests themselves, which Playwright doesn't
    checks = [] if some else [subprocess.Popen([npm, *what], cwd=WEB) for what in
                              (["run", "--silent", "test:unit"], ["exec", "--no", "--", "vue-tsc", "--noEmit", "-p", "tsconfig.app.json"])]
    failed = max([check.wait() for check in checks], default=0)
    return subprocess.run([npx, "--no-install", "playwright", "test", "--reporter=line", *some], cwd=WEB).returncode or failed


sys.exit(main())
