// @vitest-environment happy-dom
import { afterEach, describe, expect, it, vi } from 'vitest';
import { create } from 'zustand';

const pings: string[] = [];
const ended = new Set<() => void>();
const audio: { currentTime: number; ended?: boolean } = { currentTime: 0, ended: false };
let restoredPlayback = false;
const player = create<{ nowPlaying: { videoId: string } | null; status: string; queue: unknown[]; index: number }>()(() => ({
  nowPlaying: null,
  status: 'idle',
  queue: [],
  index: -1,
}));
const playerBodies: Record<string, unknown>[] = [];

vi.mock('@/state/player', () => ({
  usePlayer: player,
  getAudio: () => audio,
  isRestoredPlayback: () => restoredPlayback,
  onTrackEnded: (listener: () => void) => {
    ended.add(listener);
    return () => ended.delete(listener);
  },
}));
vi.mock('@/extension/bridge', () => ({
  getBridge: () => ({
    call: async (_: string, { url }: { url: string }) => {
      pings.push(url);
      return { status: 204 };
    },
  }),
}));
vi.mock('@/extension/useExtension', () => ({ extensionQueryKey: ['extension'] }));
vi.mock('@/extension/useYtAuth', () => ({ ensureYtAuth: async () => ({ signedIn: true }) }));
vi.mock('@/lib/queryClient', () => ({
  queryClient: { getQueryData: () => ({ info: { capabilities: ['yt.stats'] } }), invalidateQueries: async () => {} },
}));
vi.mock('@/state/playedLists', () => ({
  playedListRegistered: () => {},
  youtubeCopyOf: (title: string) => (title === 'Copied' ? { id: 'VLPLcopy' } : null),
}));
vi.mock('youtubei.js/web', () => ({ Constants: { CLIENTS: { YTMUSIC: { VERSION: '1.0' } } } }));
vi.mock('./youtube/innertube', () => ({
  getSignedInnertube: async () => ({
    session: { player: { signature_timestamp: 1 }, context: { client: { hl: 'en', gl: 'US', visitorData: 'v' } } },
    actions: {
      execute: async (_: string, body: Record<string, unknown>) => (playerBodies.push(body), {
        data: {
          playbackTracking: {
            videostatsPlaybackUrl: { baseUrl: 'https://s.youtube.com/api/stats/playback' },
            videostatsWatchtimeUrl: { baseUrl: 'https://s.youtube.com/api/stats/watchtime' },
          },
        },
      }),
    },
  }),
}));

const { startHistoryReporting, historyListId } = await import('./historyReporting');
const playbacks = () => pings.filter((u) => u.includes('/playback')).length;

describe('history reporting', () => {
  let stop: (() => void) | null = null;
  afterEach(() => {
    stop?.();
    stop = null;
    pings.length = 0;
    audio.currentTime = 0;
    audio.ended = false;
    restoredPlayback = false;
    player.setState({ nowPlaying: null, status: 'idle' });
  });

  it('closes a play that ran to its end, so a repeat-one loop is a new play', async () => {
    stop = startHistoryReporting();
    player.setState({ nowPlaying: { videoId: 'abcdefghijk' }, status: 'playing' });
    await vi.waitFor(() => expect(playbacks()).toBe(1));

    audio.currentTime = 212;
    ended.forEach((listener) => listener());
    await vi.waitFor(() => expect(pings.some((u) => u.includes('/watchtime') && u.includes('final=1') && u.includes('et=212'))).toBe(true));

    // Repeat one: the same video starts over.
    audio.currentTime = 0;
    player.setState({ status: 'buffering' });
    player.setState({ status: 'playing' });
    await vi.waitFor(() => expect(playbacks()).toBe(2));
  });

  it('names the YouTube list a play comes from', async () => {
    stop = startHistoryReporting();
    player.setState({
      queue: [{ source: { title: 'SED LOKI', type: 'playlist', id: 'VLPLW-s3dqd4tck' } }],
      index: 0,
      nowPlaying: { videoId: 'lmnopqrstuv' },
      status: 'playing',
    });
    await vi.waitFor(() => expect(playerBodies.some((b) => b.videoId === 'lmnopqrstuv')).toBe(true));
    expect(playerBodies.find((b) => b.videoId === 'lmnopqrstuv')?.playlistId).toBe('PLW-s3dqd4tck');
  });

  it('does not register a duplicate play when the audio element already ended while advancing', async () => {
    vi.useFakeTimers();
    try {
      stop = startHistoryReporting();
      player.setState({ nowPlaying: { videoId: 'abcdefghijk' }, status: 'playing' });
      await vi.advanceTimersByTimeAsync(100);
      expect(playbacks()).toBe(1);

      audio.currentTime = 212;
      audio.ended = true;
      ended.forEach((listener) => listener());
      await vi.advanceTimersByTimeAsync(11_000);

      expect(playbacks()).toBe(1);
    } finally {
      vi.useRealTimers();
    }
  });

  it('does not re-register a restored track when resumed from saved playback or sync', async () => {
    restoredPlayback = true;
    stop = startHistoryReporting();
    player.setState({ nowPlaying: { videoId: 'abcdefghijk' }, status: 'playing' });
    await Promise.resolve();
    await Promise.resolve();
    expect(playbacks()).toBe(0);
  });
});

describe('historyListId', () => {
  it('maps queue sources to YouTube lists', () => {
    expect(historyListId({ title: '', type: 'playlist', id: 'PLabc' })).toBe('PLabc');
    expect(historyListId({ title: '', type: 'playlist', id: 'VLLM' })).toBe('LM');
    expect(historyListId({ title: '', type: 'album', id: 'MPREb_x', playlistId: 'OLAK5uy_abc' })).toBe('OLAK5uy_abc');
    expect(historyListId({ title: '', type: 'album', id: 'MPREb_x' })).toBeNull();
    expect(historyListId({ title: '', type: 'radio', id: 'RDAMVMabcdefghijk' })).toBe('RDAMVMabcdefghijk');
    expect(historyListId({ title: '', type: 'playlist', id: 'spotify:37i9dQ' })).toBeNull();
    expect(historyListId({ title: 'Copied', type: 'playlist', id: 'spotify:37i9dQ' })).toBe('PLcopy');
    expect(historyListId({ title: '', type: 'search', id: 'PLabc' })).toBeNull();
    expect(historyListId(null)).toBeNull();
  });
});
