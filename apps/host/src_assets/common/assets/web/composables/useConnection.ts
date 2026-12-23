import { ref } from 'vue';

const CHECK_MS = 15_000;
const RETRY_MS = 1_000;

/** Whether the PC program doesn't answer. App.vue then covers the page with OfflineScreen.vue. */
export const offline = ref(false);

let failures = 0;
let checking = false;
let timer: number | undefined;

/** Any answer will do, even an error: then the program is running. */
async function check(): Promise<void> {
  if (checking) return;
  checking = true;
  window.clearTimeout(timer);
  try {
    await fetch('/api/configLocale', { cache: 'no-store', signal: AbortSignal.timeout(2500) });
    failures = 0;
    // The program may have been updated meanwhile, so the page itself is loaded again too.
    if (offline.value) window.location.reload();
  } catch {
    // One miss can be a hiccup. Two in a row are not.
    failures += 1;
    if (failures > 1) offline.value = true;
  } finally {
    checking = false;
    timer = window.setTimeout(checkWhenVisible, failures ? RETRY_MS : CHECK_MS);
  }
}

function checkWhenVisible(): void {
  if (document.visibilityState === 'visible') void check();
}

/** Looks every 15 seconds whether the PC program still answers, and every second after it did not. */
export function watchConnection(): void {
  document.addEventListener('visibilitychange', checkWhenVisible);
  window.addEventListener('online', checkWhenVisible);
  timer = window.setTimeout(checkWhenVisible, CHECK_MS);
}

/** Something else noticed that the program doesn't answer. */
export function connectionFailed(): void {
  failures = Math.max(failures, 1);
  void check();
}
