import { toast as show, type Toast } from './toasts';

/**
 * Upstream's toast call, drawn by this fork's one toast (toasts.ts, ToastHost):
 * upstream's code keeps calling it as it is, and only one toast ever shows.
 */
export function toast(message: string, action?: { label: string; run: () => void }, ms?: number): void {
  const options: Omit<Toast, 'id' | 'message'> = {};
  if (action) options.action = action;
  if (ms !== undefined) options.ms = ms;
  show(message, options);
}

/** Copies [text] and says so; the failure is said too (a clipboard the page may not use). */
export async function copyText(text: string, done: string): Promise<boolean> {
  try {
    await navigator.clipboard.writeText(text);
    show(done);
    return true;
  } catch {
    show('Couldn’t copy to the clipboard', { error: true });
    return false;
  }
}
