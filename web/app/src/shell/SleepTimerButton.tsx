import { Moon } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { Menu, MenuHeader, MenuItem, MenuSeparator } from '@/components/Menu';
import {
  cancelSleepTimer,
  formatCountdown,
  setSleepFadeOut,
  sleepAfterThisSong,
  SLEEP_PRESETS,
  startSleepTimer,
  useSleepTimer,
} from '@/playback/sleepTimer';
import { toast } from '@/state/toasts';

/** The time left while a timer runs, ticking each second. */
function useTimeLeft(): string | null {
  const endsAt = useSleepTimer((s) => s.endsAt);
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    if (endsAt === null) return;
    setNow(Date.now());
    const id = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(id);
  }, [endsAt]);
  return endsAt === null ? null : formatCountdown(endsAt - now);
}

/**
 * The player bar's sleep timer: a moon, in the key colour while it runs. The
 * time left is in its tooltip and atop its menu, not in the bar, which has no
 * room to spare. The song menu's Sleep timer drives the same timer, and has a
 * custom length too.
 */
export function SleepTimerButton({ className }: { className: string }) {
  const afterTrack = useSleepTimer((s) => s.afterTrack);
  const fadeOut = useSleepTimer((s) => s.fadeOut);
  const countdown = useTimeLeft();
  const [anchor, setAnchor] = useState<HTMLElement | null>(null);
  const close = useCallback(() => setAnchor(null), []);
  const on = countdown !== null || afterTrack;
  const left = countdown ?? (afterTrack ? 'End of song' : null);
  return (
    <>
      <button
        className={className}
        aria-label={countdown ? `Sleep timer, ${countdown} left` : afterTrack ? 'Sleep timer, stops at the end of this song' : 'Sleep timer'}
        title={left ? `Sleep timer: ${left}` : 'Sleep timer'}
        aria-pressed={on}
        aria-haspopup="menu"
        aria-expanded={anchor !== null}
        onClick={(e) => setAnchor(anchor ? null : e.currentTarget)}
      >
        <Moon size={16} strokeWidth={2} />
      </button>
      {anchor && (
        <Menu anchor={anchor} placement="above-end" onClose={close} label="Sleep timer">
          <MenuHeader>{countdown ? `Stops in ${countdown}` : afterTrack ? 'Stops at the end of this song' : 'Stop playing in'}</MenuHeader>
          {SLEEP_PRESETS.map((minutes) => (
            <MenuItem key={minutes} checked={false} onSelect={() => (close(), startSleepTimer(minutes), toast(`Sleep timer set for ${minutes} minutes`))}>
              {minutes} minutes
            </MenuItem>
          ))}
          <MenuItem checked={afterTrack} onSelect={() => (close(), sleepAfterThisSong())}>
            End of song
          </MenuItem>
          <MenuSeparator />
          <MenuItem checked={fadeOut} onSelect={() => setSleepFadeOut(!fadeOut)}>
            Fade out
          </MenuItem>
          {on && (
            <MenuItem destructive onSelect={() => (close(), cancelSleepTimer())}>
              Turn Off Timer
            </MenuItem>
          )}
        </Menu>
      )}
    </>
  );
}
