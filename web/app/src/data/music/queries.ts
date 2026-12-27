import {
  infiniteQueryOptions,
  queryOptions,
  useInfiniteQuery,
  useMutation,
  useQuery,
  type InfiniteData,
} from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import type { DetectedExtension } from '@bitchord/shared/bridge';
import { extensionQueryKey, useExtension } from '@/extension/useExtension';
import { useYtAuth, ytAuthSnapshot } from '@/extension/useYtAuth';
import { queryClient } from '@/lib/queryClient';
import {
  addToPlaylist,
  createPlaylist,
  deletePlaylist,
  editPlaylist,
  moveItem,
  movePlaylistItem,
  fetchAlbum,
  fetchArtist,
  fetchBrowse,
  fetchCategories,
  fetchExplore,
  fetchHome,
  fetchLibrary,
  fetchLibraryPlaylists,
  fetchLikeStatus,
  fetchTrackAlbum,
  fetchPlaylist,
  fetchPlaylistOptions,
  fetchSearch,
  fetchSuggestions,
  removeFromPlaylist,
  setListSaved,
  setTrackLiked,
  setTrackDisliked,
  removeSongsFromPlaylist,
  removeFromHistory,
  type LikeStatus,
  type Paged,
} from './api';
import { isLibrarySection, LIKED_MUSIC_PLAYLIST, type LibrarySection } from './library';
import type { AlbumPage, BrowseLink, BrowsePage, HeaderInfo, PlaylistPage, PlaylistPrivacy, Shelf, Track } from './types';

// TanStack Query for every browse request (prompt §1: caching, dedupe,
// retries). YouTube requests need the extension, so every query waits for it;
// pages render their install prompt instead when it's missing.

const STALE = 10 * 60_000;

export const albumQuery = (id: string) =>
  queryOptions({ queryKey: ['music', 'album', id], queryFn: () => fetchAlbum(id), staleTime: STALE });
export const artistQuery = (id: string) =>
  queryOptions({ queryKey: ['music', 'artist', id], queryFn: () => fetchArtist(id), staleTime: STALE });
export const exploreQuery = () =>
  queryOptions({ queryKey: ['music', 'explore'], queryFn: fetchExplore, staleTime: STALE });
export const categoriesQuery = () =>
  queryOptions({ queryKey: ['music', 'categories'], queryFn: fetchCategories, staleTime: 60 * 60_000 });
export const searchQuery = (query: string) =>
  queryOptions({ queryKey: ['music', 'search', query], queryFn: () => fetchSearch(query), staleTime: STALE });
export const browseQuery = (link: BrowseLink) =>
  queryOptions({ queryKey: ['music', 'browse', link.browseId, link.params], queryFn: () => fetchBrowse(link), staleTime: STALE });

type HomePageParam = (() => Promise<Paged<Shelf[]>>) | null;
export const homeQuery = () =>
  infiniteQueryOptions({
    queryKey: ['music', 'home'],
    queryFn: ({ pageParam }: { pageParam: HomePageParam }) => (pageParam ? pageParam() : fetchHome()),
    initialPageParam: null as HomePageParam,
    getNextPageParam: (last) => last.next ?? undefined,
    staleTime: STALE,
  });

interface PlaylistChunk {
  header: PlaylistPage | null;
  tracks: Track[];
  next: (() => Promise<Paged<Track[]>>) | null;
}
type PlaylistPageParam = (() => Promise<Paged<Track[]>>) | null;
export const playlistQuery = (id: string) =>
  infiniteQueryOptions({
    queryKey: ['music', 'playlist', id],
    queryFn: async ({ pageParam }: { pageParam: PlaylistPageParam }): Promise<PlaylistChunk> => {
      if (pageParam) {
        const page = await pageParam();
        return { header: null, tracks: page.data, next: page.next };
      }
      const { page, more } = await fetchPlaylist(id);
      return { header: page, tracks: page.tracks, next: more };
    },
    initialPageParam: null as PlaylistPageParam,
    getNextPageParam: (last) => last.next ?? undefined,
    staleTime: STALE,
  });

/** True once the extension has answered; queries wait on it. */
export function useYouTubeReady(): { ready: boolean; missing: boolean } {
  const extension = useExtension();
  return {
    ready: extension.state === 'present' && extension.extension.info.capabilities.includes('yt'),
    missing: extension.state === 'missing',
  };
}

export function useAlbum(id: string) {
  const { ready } = useYouTubeReady();
  return useQuery({ ...albumQuery(id), enabled: ready });
}
export function useArtist(id: string) {
  const { ready } = useYouTubeReady();
  return useQuery({ ...artistQuery(id), enabled: ready });
}
/** An artist page only if it is already cached: never fetches (a picker's avatars). */
export function useCachedArtist(id: string) {
  return useQuery({ ...artistQuery(id), enabled: false });
}
export function useExplore() {
  const { ready } = useYouTubeReady();
  return useQuery({ ...exploreQuery(), enabled: ready });
}
export function useCategories() {
  const { ready } = useYouTubeReady();
  return useQuery({ ...categoriesQuery(), enabled: ready });
}
export function useSearch(query: string) {
  const { ready } = useYouTubeReady();
  return useQuery({ ...searchQuery(query), enabled: ready && query.trim().length > 0 });
}
export function useBrowse(link: BrowseLink) {
  const { ready } = useYouTubeReady();
  return useQuery({ ...browseQuery(link), enabled: ready });
}
export function useHome() {
  const { ready } = useYouTubeReady();
  return useInfiniteQuery({ ...homeQuery(), enabled: ready });
}
export function usePlaylist(id: string) {
  const { ready } = useYouTubeReady();
  return useInfiniteQuery({ ...playlistQuery(id), enabled: ready });
}

export function playlistCachedTracks(id: string): Track[] {
  const data = queryClient.getQueryData<InfiniteData<PlaylistChunk, PlaylistPageParam>>(playlistQuery(id).queryKey);
  return data ? data.pages.flatMap((page) => page.tracks) : [];
}

const playlistDrains = new Map<string, Promise<void>>();
const playlistKeepAlives = new Map<string, Set<() => boolean>>();
const playlistUpdateListeners = new Map<string, Set<(tracks: Track[]) => void>>();

/**
 * Drains remaining continuation pages of playlist [id] into React Query's cache
 * while at least one caller's [shouldContinue] stays true (or unconditionally if omitted).
 * Multiple concurrent callers coalesce onto the same loop and receive updates via [onUpdate].
 */
export async function drainPlaylist(
  id: string,
  { shouldContinue, onUpdate }: { shouldContinue?: () => boolean; onUpdate?: (tracks: Track[]) => void } = {},
): Promise<void> {
  if (!id) return;
  const keep = shouldContinue ?? (() => true);
  let keepers = playlistKeepAlives.get(id);
  if (!keepers) {
    keepers = new Set();
    playlistKeepAlives.set(id, keepers);
  }
  keepers.add(keep);

  let listeners = playlistUpdateListeners.get(id);
  if (!listeners) {
    listeners = new Set();
    playlistUpdateListeners.set(id, listeners);
  }
  if (onUpdate) listeners.add(onUpdate);

  let run = playlistDrains.get(id);
  if (!run) {
    run = (async () => {
      const key = playlistQuery(id).queryKey;
      try {
        while (keepers.size > 0 && [...keepers].some((fn) => fn())) {
          const data = queryClient.getQueryData<InfiniteData<PlaylistChunk, PlaylistPageParam>>(key);
          const last = data?.pages.at(-1);
          if (!last?.next) break;
          const nextPage = await last.next();
          if (![...keepers].some((fn) => fn())) break;
          queryClient.setQueryData<InfiniteData<PlaylistChunk, PlaylistPageParam>>(key, (old) => {
            if (!old) return old;
            if (old.pages.at(-1)?.next !== last.next) return old;
            return {
              pages: [...old.pages, { header: null, tracks: nextPage.data, next: nextPage.next }],
              pageParams: [...old.pageParams, last.next],
            };
          });
          const latest = playlistCachedTracks(id);
          for (const listener of [...(playlistUpdateListeners.get(id) ?? [])]) listener(latest);
        }
      } catch {
        // Ignore transient continuation failures; manual retry or next trigger can resume.
      } finally {
        playlistDrains.delete(id);
      }
    })();
    playlistDrains.set(id, run);
  }

  try {
    await run;
  } finally {
    keepers.delete(keep);
    if (keepers.size === 0) playlistKeepAlives.delete(id);
    if (onUpdate) {
      listeners.delete(onUpdate);
      if (listeners.size === 0) playlistUpdateListeners.delete(id);
    }
  }
}

/** Typeahead: debounced, and anonymous like the app's (Innertube.searchTypeahead). */
export function useSuggestions(input: string) {
  const { ready } = useYouTubeReady();
  const [debounced, setDebounced] = useState(input);
  useEffect(() => {
    const timer = setTimeout(() => setDebounced(input.trim()), 150);
    return () => clearTimeout(timer);
  }, [input]);
  return useQuery({
    queryKey: ['music', 'suggestions', debounced],
    queryFn: () => fetchSuggestions(debounced),
    enabled: ready && debounced.length > 0,
    staleTime: STALE,
    placeholderData: (previous) => previous,
  });
}

/** Warms the first query of a page, for links' hover/focus prefetch (prompt §3). */
export function prefetchPageData(pathname: string): void {
  const detected = queryClient.getQueryData<DetectedExtension | null>(extensionQueryKey);
  if (!detected?.info.capabilities.includes('yt')) return;
  const [, kind, id] = pathname.split('/');
  if (!id) {
    if (kind === 'home') void queryClient.prefetchInfiniteQuery(homeQuery());
    if (kind === 'new') void queryClient.prefetchQuery(exploreQuery());
    return;
  }
  const decoded = decodeURIComponent(id);
  if (kind === 'album') void queryClient.prefetchQuery(albumQuery(decoded));
  else if (kind === 'artist') void queryClient.prefetchQuery(artistQuery(decoded));
  else if (kind === 'playlist') void queryClient.prefetchInfiniteQuery(playlistQuery(decoded));
  else if (kind === 'library' && isLibrarySection(decoded) && ytAuthSnapshot().signedIn) {
    void queryClient.prefetchInfiniteQuery(libraryQuery(decoded));
  }
}

// ---- Signed in (prompt §5.3) ------------------------------------------------------

/** True when YouTube requests are made as the user (the extension reports a chosen channel). */
export function useSignedIn(): boolean {
  const auth = useYtAuth();
  return auth.state === 'ready' && auth.auth.signedIn;
}

type LibraryPageParam = (() => Promise<Paged<BrowsePage>>) | null;
export const libraryQuery = (section: LibrarySection) =>
  infiniteQueryOptions({
    queryKey: ['music', 'library', section],
    queryFn: ({ pageParam }: { pageParam: LibraryPageParam }) => (pageParam ? pageParam() : fetchLibrary(section)),
    initialPageParam: null as LibraryPageParam,
    getNextPageParam: (last) => last.next ?? undefined,
    staleTime: 2 * 60_000,
  });

export function useLibrary(section: LibrarySection) {
  const signedIn = useSignedIn();
  return useInfiniteQuery({ ...libraryQuery(section), enabled: signedIn });
}

/** The sidebar's playlist list. */
export function useLibraryPlaylists() {
  const signedIn = useSignedIn();
  return useQuery({
    queryKey: ['music', 'library', 'sidebar-playlists'],
    queryFn: fetchLibraryPlaylists,
    enabled: signedIn,
    staleTime: 2 * 60_000,
  });
}

const likeKey = (videoId: string) => ['music', 'like', videoId] as const;

/** A song's album, looked up only when [enabled] (an open menu for a song that didn't come with one). */
export function useTrackAlbum(videoId: string, enabled: boolean) {
  return useQuery({
    queryKey: ['music', 'track-album', videoId],
    queryFn: () => fetchTrackAlbum(videoId),
    enabled,
    staleTime: Infinity,
  });
}

export function useLikeStatus(videoId: string | null) {
  const signedIn = useSignedIn();
  return useQuery({
    queryKey: likeKey(videoId ?? ''),
    queryFn: () => fetchLikeStatus(videoId!),
    enabled: signedIn && !!videoId,
    staleTime: 5 * 60_000,
  });
}

type LikeListener = (videoId: string, liked: boolean) => void;
const likeListeners = new Set<LikeListener>();

/** Hears every like or unlike made here (and its rollback), for BitChord Connect to pass on. */
export function onLocalLike(listener: LikeListener): () => void {
  likeListeners.add(listener);
  return () => likeListeners.delete(listener);
}

function announceLike(videoId: string, liked: boolean) {
  for (const listener of likeListeners) listener(videoId, liked);
}

function refreshLikedLists() {
  void queryClient.invalidateQueries({ queryKey: ['music', 'library', 'songs'] });
  void queryClient.invalidateQueries({ queryKey: ['music', 'playlist', LIKED_MUSIC_PLAYLIST] });
  void queryClient.invalidateQueries({ queryKey: ['music', 'playlist', `VL${LIKED_MUSIC_PLAYLIST}`] });
}

/**
 * A like made on another device that already told YouTube: repaint the star
 * and the liked lists here without rating again.
 */
export function applyRemoteLike(videoId: string, liked: boolean) {
  queryClient.setQueryData<LikeStatus>(likeKey(videoId), liked ? 'LIKE' : 'INDIFFERENT');
  refreshLikedLists();
}

/** Like or unlike, shown at once and put back if YouTube refuses. */
export function useSetLiked() {
  return useMutation({
    mutationFn: ({ videoId, liked }: { videoId: string; liked: boolean }) => setTrackLiked(videoId, liked),
    onMutate: ({ videoId, liked }) => {
      const previous = queryClient.getQueryData<LikeStatus>(likeKey(videoId));
      queryClient.setQueryData<LikeStatus>(likeKey(videoId), liked ? 'LIKE' : 'INDIFFERENT');
      announceLike(videoId, liked);
      return { previous };
    },
    onError: (_error, { videoId }, context) => {
      queryClient.setQueryData(likeKey(videoId), context?.previous);
      announceLike(videoId, context?.previous === 'LIKE');
    },
    onSettled: refreshLikedLists,
  });
}

/** Dislike or take it back, shown at once and put back if YouTube refuses. */
export function useSetDisliked() {
  return useMutation({
    mutationFn: ({ videoId, disliked }: { videoId: string; disliked: boolean }) => setTrackDisliked(videoId, disliked),
    onMutate: ({ videoId, disliked }) => {
      const previous = queryClient.getQueryData<LikeStatus>(likeKey(videoId));
      queryClient.setQueryData<LikeStatus>(likeKey(videoId), disliked ? 'DISLIKE' : 'INDIFFERENT');
      return { previous };
    },
    onError: (_error, { videoId }, context) => queryClient.setQueryData(likeKey(videoId), context?.previous),
    onSettled: () => {
      // A disliked song leaves Liked Music if it was there.
      void queryClient.invalidateQueries({ queryKey: ['music', 'library', 'songs'] });
      void queryClient.invalidateQueries({ queryKey: ['music', 'playlist', LIKED_MUSIC_PLAYLIST] });
      void queryClient.invalidateQueries({ queryKey: ['music', 'playlist', `VL${LIKED_MUSIC_PLAYLIST}`] });
    },
  });
}

/** "Remove from this playlist": the playlist's pages are fetched again once YouTube has it. */
export function useRemoveFromPlaylist() {
  return useMutation({
    mutationFn: ({ playlistId, videoId, setVideoId }: { playlistId: string; videoId: string; setVideoId: string }) =>
      removeFromPlaylist(playlistId, videoId, setVideoId),
    onSettled: (_data, _error, { playlistId }) => {
      const bare = playlistId.replace(/^VL/, '');
      void queryClient.invalidateQueries({ queryKey: ['music', 'playlist', bare] });
      void queryClient.invalidateQueries({ queryKey: ['music', 'playlist', `VL${bare}`] });
    },
  });
}

/** "Remove from history": History is fetched again once YouTube has it. */
export function useRemoveFromHistory() {
  return useMutation({
    mutationFn: ({ token }: { token: string }) => removeFromHistory(token),
    onSettled: () => void queryClient.invalidateQueries({ queryKey: ['music', 'library'] }),
  });
}

/** Writes an album's or playlist's "in library" state into whichever cached page shows it. */
function markSaved(playlistId: string, saved: boolean) {
  const apply = <T extends { library: HeaderInfo['library'] }>(page: T | null | undefined): T | null | undefined =>
    page?.library?.playlistId === playlistId ? { ...page, library: { playlistId, saved } } : page;
  queryClient.setQueriesData<AlbumPage>({ queryKey: ['music', 'album'] }, (page) => apply(page) ?? undefined);
  queryClient.setQueriesData<InfiniteData<PlaylistChunk>>({ queryKey: ['music', 'playlist'] }, (data) =>
    data && { ...data, pages: data.pages.map((chunk) => ({ ...chunk, header: apply(chunk.header) ?? null })) },
  );
}

/** "Add to Library" on an album or playlist header. */
export function useSetListSaved() {
  return useMutation({
    mutationFn: ({ playlistId, saved }: { playlistId: string; saved: boolean }) => setListSaved(playlistId, saved),
    onMutate: ({ playlistId, saved }) => markSaved(playlistId, saved),
    onError: (_error, { playlistId, saved }) => markSaved(playlistId, !saved),
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey: ['music', 'library'] });
    },
  });
}

export function usePlaylistOptions(videoId: string, enabled: boolean) {
  const signedIn = useSignedIn();
  return useQuery({
    queryKey: ['music', 'playlist-options', videoId],
    queryFn: () => fetchPlaylistOptions(videoId),
    enabled: signedIn && enabled,
    staleTime: 0,
  });
}

/** A new private playlist holding [videoId]: Add to Playlist's "New Playlist". */
export function useCreatePlaylist() {
  return useMutation({
    mutationFn: ({ title, videoIds }: { title: string; videoIds: string[] }) => createPlaylist(title, videoIds),
    onSettled: (_data, _error, { videoIds: [videoId] }) => {
      refreshLibrary();
      void queryClient.invalidateQueries({ queryKey: ['music', 'playlist-options', videoId] });
    },
  });
}

export function useAddToPlaylist() {
  return useMutation({
    mutationFn: ({ playlistId, videoIds }: { playlistId: string; videoIds: string[] }) => addToPlaylist(playlistId, videoIds),
    onSettled: (_data, _error, { playlistId }) => {
      void queryClient.invalidateQueries({ queryKey: ['music', 'playlist', playlistId] });
      void queryClient.invalidateQueries({ queryKey: ['music', 'playlist', `VL${playlistId.replace(/^VL/, '')}`] });
    },
  });
}

/** Both cache keys a playlist can be under: the page is reached with and without the VL prefix. */
function refreshPlaylist(playlistId: string) {
  const bareId = playlistId.replace(/^VL/, '');
  void queryClient.invalidateQueries({ queryKey: ['music', 'playlist', bareId] });
  void queryClient.invalidateQueries({ queryKey: ['music', 'playlist', `VL${bareId}`] });
}

/**
 * YouTube's library and playlists lag a change by a moment: an answer fetched
 * at once can still be the old one. These ask again once it has caught up.
 */
const CATCH_UP_MS = [2_000, 6_000];

/** The library after a playlist is made, renamed or deleted: now, and again as YouTube catches up. */
export function refreshLibrary() {
  const refresh = () => void queryClient.invalidateQueries({ queryKey: ['music', 'library'] });
  refresh();
  for (const ms of CATCH_UP_MS) setTimeout(refresh, ms);
}

/**
 * A playlist after its songs changed and the change is already on screen:
 * only once YouTube has caught up, so an early, stale answer can't undo it.
 */
function refreshPlaylistSoon(playlistId: string) {
  for (const ms of CATCH_UP_MS) setTimeout(() => refreshPlaylist(playlistId), ms);
}

/** Both cache keys of a playlist, with and without the VL prefix. */
function playlistKeys(playlistId: string) {
  const bareId = playlistId.replace(/^VL/, '');
  return [bareId, `VL${bareId}`].map((key) => ['music', 'playlist', key] as const);
}

/** [chunks] without the first row of [videoId]. */
function withoutTrack(data: InfiniteData<PlaylistChunk>, videoId: string): InfiniteData<PlaylistChunk> {
  let removed = false;
  const pages = data.pages.map((page) => {
    if (removed) return page;
    const at = page.tracks.findIndex((track) => track.videoId === videoId);
    if (at < 0) return page;
    removed = true;
    return { ...page, tracks: page.tracks.filter((_, i) => i !== at) };
  });
  return { ...data, pages };
}

/** Rename, describe or change the privacy of one of the user's playlists. */
export function useEditPlaylist() {
  return useMutation({
    mutationFn: ({ playlistId, ...changes }: { playlistId: string; title?: string; description?: string; privacy?: PlaylistPrivacy }) =>
      editPlaylist(playlistId, changes),
    onSettled: (_data, _error, { playlistId }) => {
      refreshPlaylist(playlistId);
      refreshPlaylistSoon(playlistId);
      // The sidebar and All Playlists show the name.
      refreshLibrary();
    },
  });
}

/** "Remove from Playlist" on a row of one of the user's playlists. */
export function useRemoveSongsFromPlaylist() {
  return useMutation({
    mutationFn: ({ playlistId, videoIds }: { playlistId: string; videoIds: string[] }) => removeSongsFromPlaylist(playlistId, videoIds),
    // Gone from the screen at once; YouTube is asked again once it has caught up.
    onSuccess: (_data, { playlistId, videoIds }) => {
      for (const key of playlistKeys(playlistId)) {
        queryClient.setQueryData<InfiniteData<PlaylistChunk>>(key, (data) => data && videoIds.reduce((rows, id) => withoutTrack(rows, id), data));
      }
      refreshPlaylistSoon(playlistId);
    },
    onError: (_error, { playlistId }) => refreshPlaylist(playlistId),
  });
}

/** [chunks] with their songs reordered, each page keeping its length. */
function reorderChunks(data: InfiniteData<PlaylistChunk>, from: number, to: number): InfiniteData<PlaylistChunk> {
  const all = moveItem(data.pages.flatMap((page) => page.tracks), from, to);
  let start = 0;
  const pages = data.pages.map((page) => {
    const tracks = all.slice(start, start + page.tracks.length);
    start += page.tracks.length;
    return { ...page, tracks };
  });
  return { ...data, pages };
}

/** Drag to reorder one of the user's playlists: moved on screen at once, then on YouTube. */
export function useMovePlaylistItem() {
  return useMutation({
    mutationFn: ({ playlistId, videoId, from, to }: { playlistId: string; videoId: string; from: number; to: number }) =>
      movePlaylistItem(playlistId, videoId, from, to),
    onMutate: ({ playlistId, from, to }) => {
      const bareId = playlistId.replace(/^VL/, '');
      for (const key of [bareId, `VL${bareId}`]) {
        queryClient.setQueryData<InfiniteData<PlaylistChunk>>(['music', 'playlist', key], (data) => data && reorderChunks(data, from, to));
      }
    },
    // A refetch at once could still get the old order and move the song back: wait for YouTube.
    onSuccess: (_data, { playlistId }) => refreshPlaylistSoon(playlistId),
    // Not saved: back to YouTube's order now.
    onError: (_error, { playlistId }) => refreshPlaylist(playlistId),
  });
}

/** Deletes one of the user's playlists. */
export function useDeletePlaylist() {
  return useMutation({
    mutationFn: ({ playlistId }: { playlistId: string }) => deletePlaylist(playlistId),
    onSuccess: (_data, { playlistId }) => {
      const bareId = playlistId.replace(/^VL/, '');
      queryClient.removeQueries({ queryKey: ['music', 'playlist', bareId] });
      queryClient.removeQueries({ queryKey: ['music', 'playlist', `VL${bareId}`] });
      refreshLibrary();
    },
  });
}
