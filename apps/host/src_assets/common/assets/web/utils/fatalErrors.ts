/** The errors the PC program could not get past, from the text of its log. */
export function fatalErrors(log: string): string[] {
  return log
    .split(/(?=\[\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3}\]:\s)/)
    .map((entry) => /^\[[^\]]+\]:\s+Fatal:\s*([\s\S]*)$/.exec(entry)?.[1]?.trim() ?? '')
    .filter(Boolean);
}
