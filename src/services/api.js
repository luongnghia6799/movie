const API_CONFIGS = {
  kkphim: {
    baseUrl: 'https://phimapi.com',
    imageCdn: 'https://phimimg.com',
  },
  vsmov: {
    baseUrl: 'https://vsmov.com',
    imageCdn: 'https://nguon.vsphim.com/storage/images',
  },
  nguonc: {
    baseUrl: 'https://phim.nguonc.com',
    imageCdn: '', // NguonC uses absolute URLs or handles them locally
  },
  phimngan: {
    baseUrl: '/api/phimngan',
    imageCdn: '',
  }
};

// Normalize list structure
export const normalizeMovieList = (items, source) => {
  if (!items) return [];
  return items.map(item => {
    let poster = typeof item.poster_url === 'string' ? item.poster_url : (typeof item.thumb_url === 'string' ? item.thumb_url : '');
    let thumb = typeof item.thumb_url === 'string' ? item.thumb_url : (typeof item.poster_url === 'string' ? item.poster_url : '');

    // Adjust image URLs based on source
    if (source === 'kkphim' || source === 'vsmov') {
      const cdn = API_CONFIGS[source]?.imageCdn;
      if (poster && typeof poster === 'string' && !poster.startsWith('http') && cdn) {
        poster = `${cdn}/${poster}`;
      }
      if (thumb && typeof thumb === 'string' && !thumb.startsWith('http') && cdn) {
        thumb = `${cdn}/${thumb}`;
      }
    }

    return {
      id: item._id || item.id || item.slug,
      name: item.name,
      originName: item.origin_name || item.original_name || '',
      slug: item.slug,
      posterUrl: poster,
      thumbUrl: thumb,
      year: item.year || (item.content_type === 'ai' ? 'AI' : ''),
      quality: item.quality || (item.content_type === 'ai' ? 'AI' : 'FHD'),
      lang:
        item.lang ||
        item.language ||
        (Array.isArray(item.tracks) && item.tracks.length > 0
          ? item.tracks.map((t) => (t === 'vietsub' ? 'Vietsub' : t)).join(' + ')
          : 'Vietsub'),
      episodeCurrent: item.episode_current || item.current_episode || '',
      source: source
    };
  });
};

// Normalize detail structure
export const normalizeMovieDetail = (data, source) => {
  if (!data) return null;

  if (source === 'phimngan') {
    const movie = data?.movie || data || {};
    const rawEps = Array.isArray(movie.episodes) && movie.episodes.length > 0
      ? movie.episodes
      : movie.link_embed
        ? [{ name: 'Full', slug: 'full', audio: 'vietsub', link_embed: movie.link_embed }]
        : [];

    const servers = rawEps.map((ep, idx) => ({
      serverName:
        ep.audio === 'vietsub'
          ? 'Vietsub'
          : ep.audio === 'thuyet-minh'
            ? 'Thuyết Minh'
            : ep.name || `Server ${idx + 1}`,
      episodes: [
        {
          name: 'Full',
          slug: ep.slug || `ep-${idx + 1}`,
          linkEmbed: ep.link_embed || movie.link_embed || '',
          linkM3u8: ep.link_m3u8 || ''
        }
      ]
    }));

    const actors = Array.isArray(movie.credits)
      ? movie.credits.map((c) => (typeof c === 'string' ? c : c.name)).filter(Boolean)
      : [];

    return {
      id: movie.id || movie.slug,
      name: movie.name || '',
      originName: movie.origin_name || (movie.content_type === 'ai' ? 'Phim Ngắn AI' : 'Phim Ngắn'),
      slug: movie.slug || '',
      description: movie.content || movie.short_content || '',
      posterUrl: movie.poster_url || '',
      thumbUrl: movie.poster_url || '',
      year: movie.year || '',
      time: movie.total_source_episodes ? `${movie.total_source_episodes} tập ngắn` : 'Phim ngắn',
      quality: movie.quality || (movie.content_type === 'ai' ? 'AI' : 'FHD'),
      lang:
        Array.isArray(movie.tracks) && movie.tracks.length > 0
          ? movie.tracks.map((t) => (t === 'vietsub' ? 'Vietsub' : t)).join(' + ')
          : 'Vietsub',
      type: 'single',
      category: Array.isArray(movie.genres) ? movie.genres : [],
      country: movie.country ? [movie.country] : [],
      director: [],
      actor: actors,
      servers,
      source: 'phimngan'
    };
  }

  if (source === 'nguonc') {
    const movie = data.movie;
    // Extract categories
    const categories = [];
    const countries = [];
    let year = '';

    if (movie.category) {
      if (movie.category['2'] && movie.category['2'].list) {
        categories.push(...movie.category['2'].list.map(c => c.name));
      }
      if (movie.category['4'] && movie.category['4'].list) {
        countries.push(...movie.category['4'].list.map(c => c.name));
      }
      if (movie.category['3'] && movie.category['3'].list && movie.category['3'].list[0]) {
        year = movie.category['3'].list[0].name;
      }
    }

    // Normalizing episodes
    const servers = (movie.episodes || []).map(srv => ({
      serverName: srv.server_name || 'Vietsub',
      episodes: (srv.items || []).map(ep => ({
        name: ep.name,
        slug: ep.slug,
        linkEmbed: ep.embed || '',
        linkM3u8: ep.m3u8 || '' // NguonC detail might not have m3u8
      }))
    }));

    return {
      id: movie.id || movie.slug,
      name: movie.name,
      originName: movie.original_name || '',
      slug: movie.slug,
      description: movie.description || '',
      posterUrl: movie.poster_url || '',
      thumbUrl: movie.thumb_url || '',
      time: movie.time || '',
      quality: movie.quality || 'HD',
      lang: movie.language || 'Vietsub',
      year: year || movie.year || '',
      actor: movie.casts ? movie.casts.split(',').map(s => s.trim()) : [],
      director: movie.director ? movie.director.split(',').map(s => s.trim()) : [],
      category: categories,
      country: countries,
      servers: servers,
      source: 'nguonc'
    };
  }

  // OPhim, KKPhim, VSMOV
  // In some structures, KKPhim details might wrap inside a 'data' object (like format V1)
  const isV1 = !!data.data;
  const movie = isV1 ? data.data.item : data.movie;
  const rawEpisodes = isV1 ? data.data.item.episodes : (data.episodes || movie?.episodes || []);

  const cdn = API_CONFIGS[source]?.imageCdn;
  let poster = movie?.poster_url || '';
  let thumb = movie?.thumb_url || '';
  if (poster && !poster.startsWith('http') && cdn) poster = `${cdn}/${poster}`;
  if (thumb && !thumb.startsWith('http') && cdn) thumb = `${cdn}/${thumb}`;

  const servers = (rawEpisodes || []).map(srv => ({
    serverName: (srv.server_name || 'Vietsub').replace(/\r?\n|\r/g, ' ').replace(/\s+/g, ' ').trim(),
    episodes: (srv.server_data || []).map(ep => ({
      name: ep.name,
      slug: ep.slug,
      linkEmbed: ep.link_embed || '',
      linkM3u8: ep.link_m3u8 || ''
    }))
  }));

  const categoryList = Array.isArray(movie?.category)
    ? movie.category.map(c => typeof c === 'string' ? c : c.name)
    : [];
  const countryList = Array.isArray(movie?.country)
    ? movie.country.map(c => typeof c === 'string' ? c : c.name)
    : [];

  return {
    id: movie?._id || movie?.slug || movie?.id,
    name: movie?.name || '',
    originName: movie?.origin_name || movie?.original_name || '',
    slug: movie?.slug || '',
    description: movie?.content ? movie.content.replace(/<[^>]*>?/gm, '') : (movie?.description || ''),
    posterUrl: poster,
    thumbUrl: thumb,
    time: movie?.time || '',
    quality: movie?.quality || 'FHD',
    lang: movie?.lang || movie?.language || 'Vietsub',
    year: movie?.year || '',
    actor: Array.isArray(movie?.actor) ? movie.actor : (movie?.actor ? [movie.actor] : []),
    director: Array.isArray(movie?.director) ? movie.director : (movie?.director ? [movie.director] : []),
    category: categoryList,
    country: countryList,
    trailerUrl: movie?.trailer_url || '',
    servers: servers,
    source: source
  };
};

export const extractYouTubeId = (url) => {
  if (!url || typeof url !== 'string') return null;
  const match = url.match(
    /(?:youtube\.com\/(?:watch\?v=|embed\/|shorts\/)|youtu\.be\/)([A-Za-z0-9_-]{11})/
  );
  return match ? match[1] : null;
};

const trailerIdCache = new Map();

export const fetchMovieTrailerId = async (source, slug) => {
  if (!slug || source === 'phimngan') return null;
  const key = `${source || 'kkphim'}:${slug}`;
  if (trailerIdCache.has(key)) return trailerIdCache.get(key);
  try {
    const detail = await fetchMovieDetails(source || 'kkphim', slug);
    const ytId = extractYouTubeId(detail?.trailerUrl);
    trailerIdCache.set(key, ytId);
    return ytId;
  } catch {
    trailerIdCache.set(key, null);
    return null;
  }
};

// Dynamically parse HLS .m3u8 playlist to detect injected mid-roll ad #EXT-X-DISCONTINUITY blocks (ZERO hardcoded timestamps!)
const adRangesCache = new Map();

export const detectHlsAdRanges = async (m3u8Url) => {
  if (!m3u8Url || typeof m3u8Url !== 'string') return [];
  const cacheKey = m3u8Url.split('?')[0];
  if (adRangesCache.has(cacheKey)) return adRangesCache.get(cacheKey);

  try {
    const res1 = await fetch(m3u8Url, { mode: 'cors', credentials: 'omit' });
    if (!res1.ok) return [];
    let text = await res1.text();
    let mediaUrl = m3u8Url;

    // If this is a master playlist, resolve the first variant media playlist
    if (text.includes('#EXT-X-STREAM-INF')) {
      const subLine = text
        .split(/\r?\n/)
        .map((l) => l.trim())
        .find((l) => l && !l.startsWith('#'));
      if (subLine) {
        mediaUrl = new URL(subLine, m3u8Url).href;
        const res2 = await fetch(mediaUrl, { mode: 'cors', credentials: 'omit' });
        if (!res2.ok) return [];
        text = await res2.text();
      }
    }

    const lines = text.split(/\r?\n/);
    const blocks = [];
    let elapsed = 0;
    let blockStart = 0;
    let blockDur = 0;
    let blockUris = [];
    let pendingDur = 0;

    const flushBlock = () => {
      if (blockUris.length > 0 && blockDur > 0) {
        blocks.push({
          start: blockStart,
          end: elapsed,
          dur: blockDur,
          uris: blockUris
        });
      }
      blockStart = elapsed;
      blockDur = 0;
      blockUris = [];
    };

    for (let i = 0; i < lines.length; i++) {
      const line = lines[i].trim();
      if (!line) continue;
      if (line.startsWith('#EXTINF:')) {
        const m = line.match(/^#EXTINF:([0-9.]+)/);
        pendingDur = m ? parseFloat(m[1]) : 0;
      } else if (line === '#EXT-X-DISCONTINUITY') {
        flushBlock();
      } else if (!line.startsWith('#')) {
        elapsed += pendingDur;
        blockDur += pendingDur;
        blockUris.push(line);
        pendingDur = 0;
      }
    }
    flushBlock();

    // Identify injected mid-roll ad blocks dynamically:
    // - Never touch normal relative movie segments or convertv9/ watermarked movie clips
    // - Match discontinuity blocks (8s..120s) whose segments use injected ad paths like /v9/<hash>/segment_0001.ts or /ads/
    const adRanges = [];
    for (const blk of blocks) {
      if (blk.dur < 8 || blk.dur > 120) continue;
      const sample = blk.uris[0] || '';
      if (/^convertv\d+\//i.test(sample)) continue;
      const isInjectedAdPath =
        /^\/v\d+\/[^/]+\/segment_\d+/i.test(sample) ||
        /\/ads?\//i.test(sample) ||
        (/^\//.test(sample) && /segment_\d+\.ts/i.test(sample));
      if (isInjectedAdPath) {
        adRanges.push({ start: blk.start, end: blk.end });
      }
    }

    adRangesCache.set(cacheKey, adRanges);
    return adRanges;
  } catch {
    return [];
  }
};

export const fetchMovies = async (source, page = 1) => {
  const config = API_CONFIGS[source];
  if (!config) throw new Error('Invalid API Source');

  let url = '';
  if (source === 'nguonc') {
    url = `${config.baseUrl}/api/films/phim-moi-cap-nhat?page=${page}&limit=18`;
  } else if (source === 'vsmov') {
    url = `${config.baseUrl}/api/danh-sach/phim-moi-cap-nhat?page=${page}&limit=18`;
  } else {
    url = `${config.baseUrl}/danh-sach/phim-moi-cap-nhat?page=${page}&limit=18`;
  }

  const response = await fetch(url);
  if (!response.ok) throw new Error(`HTTP error! status: ${response.status}`);
  const data = await response.json();
  const rawItems = data.items || (data.data && data.data.items) || [];
  const slicedItems = rawItems.slice(0, 18);
  return {
    items: normalizeMovieList(slicedItems, source),
    pagination: data.pagination || (data.data && data.data.params && data.data.params.pagination) || data.paginate || {
      currentPage: page,
      totalPages: data.total_page || 100
    }
  };
};

export const fetchMovieDetails = async (source, slug) => {
  const config = API_CONFIGS[source];
  if (!config) throw new Error('Invalid API Source');

  let url = '';
  if (source === 'phimngan') {
    url = `${config.baseUrl}/v1/movies/${encodeURIComponent(slug)}`;
  } else if (source === 'nguonc') {
    url = `${config.baseUrl}/api/film/${slug}`;
  } else if (source === 'vsmov') {
    url = `${config.baseUrl}/api/phim/${slug}`;
  } else {
    url = `${config.baseUrl}/phim/${slug}`;
  }

  const response = await fetch(url);
  if (!response.ok) throw new Error(`HTTP error! status: ${response.status}`);
  const data = await response.json();
  return normalizeMovieDetail(data, source);
};

export const searchMovies = async (source, keyword, page = 1) => {
  const config = API_CONFIGS[source];
  if (!config) throw new Error('Invalid API Source');

  let url = '';
  if (source === 'nguonc') {
    url = `${config.baseUrl}/api/films/search?keyword=${encodeURIComponent(keyword)}&page=${page}&limit=18`;
  } else if (source === 'vsmov') {
    url = `${config.baseUrl}/api/tim-kiem?keyword=${encodeURIComponent(keyword)}&page=${page}&limit=18`;
  } else {
    url = `${config.baseUrl}/v1/api/tim-kiem?keyword=${encodeURIComponent(keyword)}&limit=18&page=${page}`;
  }

  const response = await fetch(url);
  if (!response.ok) throw new Error(`HTTP error! status: ${response.status}`);
  const data = await response.json();

  let rawItems = [];
  if (source === 'nguonc' || source === 'vsmov') {
    rawItems = data.items || [];
  } else {
    rawItems = (data.data && data.data.items) || data.items || [];
  }

  const slicedItems = rawItems.slice(0, 18);
  return {
    items: normalizeMovieList(slicedItems, source),
    pagination: data.pagination || (data.data && data.data.params && data.data.params.pagination) || data.paginate || {
      currentPage: page,
      totalPages: data.total_page || 1
    }
  };
};

export const fetchMoviesByCategory = async (source, typeSlug, page = 1, genreSlug = '', year = '') => {
  const config = API_CONFIGS[source];
  if (!config) throw new Error('Invalid API Source');

  let url = '';
  if (source === 'phimngan') {
    const params = new URLSearchParams({ page: String(page), limit: '18' });
    if (typeSlug === 'phim-ai') {
      params.set('genre', 'Phim AI');
    } else if (genreSlug && genreSlug !== 'all') {
      params.set('genre', genreSlug);
    }
    url = `${config.baseUrl}/v1/movies?${params.toString()}`;
  } else if (typeSlug === 'phim-ngan' || typeSlug === 'short-drama') {
    if (source === 'kkphim') {
      url = `${config.baseUrl}/v1/api/the-loai/phim-ngan?page=${page}&limit=18`;
    } else if (source === 'vsmov') {
      url = `${config.baseUrl}/api/the-loai/short-drama?page=${page}&limit=18`;
    } else {
      url = `${config.baseUrl}/api/films/phim-moi-cap-nhat?page=${page}&limit=18`;
    }
  } else if (source === 'vsmov') {
    if (typeSlug === 'hoat-hinh' || typeSlug === 'tv-shows') {
      url = `${config.baseUrl}/api/the-loai/${typeSlug}?page=${page}&limit=18`;
    } else {
      url = `${config.baseUrl}/api/danh-sach/${typeSlug}?page=${page}&limit=18`;
    }
    if (genreSlug && genreSlug !== 'all') {
      url = `${config.baseUrl}/api/the-loai/${genreSlug}?page=${page}&limit=18`;
    }
    if (year && year !== 'Tất cả năm') {
      url = `${config.baseUrl}/api/nam/${year}?page=${page}&limit=18`;
    }
  } else if (source === 'nguonc') {
    url = `${config.baseUrl}/api/films/danh-sach/${typeSlug}?page=${page}&limit=18`;
  } else {
    url = `${config.baseUrl}/v1/api/danh-sach/${typeSlug}?page=${page}&limit=18`;
    if (genreSlug && genreSlug !== 'all') {
      url += `&category=${genreSlug}`;
    }
    if (year && year !== 'Tất cả năm') {
      url += `&year=${year}`;
    }
  }

  const response = await fetch(url);
  if (!response.ok) throw new Error(`HTTP error! status: ${response.status}`);
  let data = await response.json();

  if (source === 'phimngan') {
    const pnItems = data.items || [];
    const total = Number(data.total || pnItems.length);
    const limit = Number(data.limit || 18);
    return {
      items: normalizeMovieList(pnItems, 'phimngan'),
      pagination: {
        currentPage: Number(data.page || page),
        totalPages: Math.max(1, Math.ceil(total / limit))
      }
    };
  }

  let rawItems = [];
  if (source === 'nguonc' || source === 'vsmov') {
    rawItems = data.items || [];
  } else {
    rawItems = (data.data && data.data.items) || data.items || [];
  }

  // Fallback for VSMOV short-drama when VSMOV's short-drama category currently returns 0 items
  if (
    source === 'vsmov' &&
    (typeSlug === 'phim-ngan' || typeSlug === 'short-drama') &&
    rawItems.length === 0
  ) {
    const fallbackRes = await fetch(
      `${config.baseUrl}/api/danh-sach/subteam?page=${page}&limit=18`
    );
    if (fallbackRes.ok) {
      data = await fallbackRes.json();
      rawItems = data.items || [];
    }
  }

  const slicedItems = rawItems.slice(0, 18);
  return {
    items: normalizeMovieList(slicedItems, source),
    pagination: data.pagination || (data.data && data.data.params && data.data.params.pagination) || data.paginate || {
      currentPage: page,
      totalPages: data.total_page || 1
    }
  };
};

export const fetchMoviesByGenre = async (source, genreSlug, page = 1, year = '') => {
  const config = API_CONFIGS[source];
  if (!config) throw new Error('Invalid API Source');

  let url = '';
  if (source === 'nguonc') {
    url = `${config.baseUrl}/api/films/danh-sach/tv-shows?page=${page}&limit=18`;
  } else if (source === 'vsmov') {
    url = `${config.baseUrl}/api/the-loai/${genreSlug}?page=${page}&limit=18`;
  } else {
    url = `${config.baseUrl}/v1/api/the-loai/${genreSlug}?page=${page}&limit=18`;
    if (year && year !== 'Tất cả năm') {
      url += `&year=${year}`;
    }
  }

  const response = await fetch(url);
  if (!response.ok) throw new Error(`HTTP error! status: ${response.status}`);
  const data = await response.json();
  const rawItems = (data.data && data.data.items) || data.items || [];
  const slicedItems = rawItems.slice(0, 18);
  return {
    items: normalizeMovieList(slicedItems, source),
    pagination: (data.data && data.data.params && data.data.params.pagination) || data.pagination || {
      currentPage: page,
      totalPages: data.total_page || 1
    }
  };
};

export const fetchMoviesByYear = async (source, year, page = 1, genreSlug = '') => {
  const config = API_CONFIGS[source];
  if (!config) throw new Error('Invalid API Source');

  let url = '';
  if (source === 'nguonc') {
    url = `${config.baseUrl}/api/films/phim-moi-cap-nhat?page=${page}&limit=18`;
  } else if (source === 'vsmov') {
    url = `${config.baseUrl}/api/nam/${year}?page=${page}&limit=18`;
  } else {
    url = `${config.baseUrl}/v1/api/nam/${year}?page=${page}&limit=18`;
    if (genreSlug && genreSlug !== 'all') {
      url += `&category=${genreSlug}`;
    }
  }

  const response = await fetch(url);
  if (!response.ok) throw new Error(`HTTP error! status: ${response.status}`);
  const data = await response.json();
  const rawItems = (data.data && data.data.items) || data.items || [];
  const slicedItems = rawItems.slice(0, 18);
  return {
    items: normalizeMovieList(slicedItems, source),
    pagination: (data.data && data.data.params && data.data.params.pagination) || data.pagination || {
      currentPage: page,
      totalPages: data.total_page || 1
    }
  };
};

/**
 * Fetch intro & outro skip intervals for anime, tv shows, and movies
 * Uses:
 * 1. AniSkip API + Jikan MAL search for Anime
 * 2. IntroDB API + TMDB API for TV series & movies
 */
const malIdCache = new Map();
const imdbIdCache = new Map();
const tvMazeShowCache = new Map();
const tvMazeEpisodesCache = new Map();
const kitsuAnimeCache = new Map();
const episodePreviewCache = new Map();

const stripHtml = (html = '') =>
  html.replace(/<[^>]*>/g, ' ').replace(/\s+/g, ' ').trim();

const resolveTvMazeShow = async (searchQuery, year = null, isAnime = false) => {
  const cacheKey = `${searchQuery.toLowerCase()}::${year || ''}::${isAnime ? 'a' : 't'}`;
  if (tvMazeShowCache.has(cacheKey)) return tvMazeShowCache.get(cacheKey);

  try {
    const res = await fetch(
      `https://api.tvmaze.com/search/shows?q=${encodeURIComponent(searchQuery)}`
    );
    if (!res.ok) return null;
    const list = await res.json();
    if (!Array.isArray(list) || list.length === 0) {
      tvMazeShowCache.set(cacheKey, null);
      return null;
    }

    const qLower = searchQuery.toLowerCase();
    const scored = list.map(({ show, score: baseScore }) => {
      let s = (baseScore || 0) * 40;
      const nameLower = (show?.name || '').toLowerCase();
      if (nameLower === qLower) s += 80;
      else if (nameLower.startsWith(qLower)) s += 40;

      if (isAnime && show?.type === 'Animation') s += 45;
      if (!isAnime && show?.type === 'Scripted') s += 20;

      if (year && show?.premiered) {
        const showYear = parseInt(show.premiered.slice(0, 4), 10);
        if (showYear === Number(year)) s += 55;
        else if (Math.abs(showYear - Number(year)) <= 1) s += 20;
      }
      return { show, s };
    });

    scored.sort((a, b) => b.s - a.s);
    const best = scored[0]?.show || null;
    tvMazeShowCache.set(cacheKey, best);
    return best;
  } catch {
    return null;
  }
};

const resolveImdbId = async (searchQuery, year = null, isAnime = false) => {
  const cacheKey = `${searchQuery.toLowerCase()}::${year || ''}`;
  if (imdbIdCache.has(cacheKey)) return imdbIdCache.get(cacheKey);

  const show = await resolveTvMazeShow(searchQuery, year, isAnime);
  const imdbId = show?.externals?.imdb || null;
  imdbIdCache.set(cacheKey, imdbId);
  return imdbId;
};

/**
 * Fetch Episode Preview (thumbnail, title, airdate, runtime, synopsis)
 * 1. TVMaze (caches all episodes of a show in 1 request for instant hover!)
 * 2. Kitsu fallback for Anime
 */
export const fetchEpisodePreview = async ({
  title,
  originTitle,
  year,
  isAnime = false,
  episodeName
}) => {
  const epMatch = (episodeName || '').match(/\d+/);
  const epNumber = epMatch ? parseInt(epMatch[0], 10) : 1;
  const cleanTitle = cleanSearchTitle(originTitle || title || '');
  if (!cleanTitle) return null;

  const cacheKey = `${cleanTitle.toLowerCase()}::${year || ''}::ep${epNumber}`;
  if (episodePreviewCache.has(cacheKey)) return episodePreviewCache.get(cacheKey);

  let preview = null;

  // 1. TVMaze (fetch & cache full episode list once per show)
  try {
    const show = await resolveTvMazeShow(cleanTitle, year, isAnime);
    if (show?.id) {
      let eps = tvMazeEpisodesCache.get(show.id);
      if (!eps) {
        const epRes = await fetch(`https://api.tvmaze.com/shows/${show.id}/episodes`);
        if (epRes.ok) {
          eps = await epRes.json();
          tvMazeEpisodesCache.set(show.id, Array.isArray(eps) ? eps : []);
        } else {
          eps = [];
        }
      }

      // Match by absolute index (epNumber - 1) or by episode number in season 1
      const matched =
        eps[epNumber - 1] ||
        eps.find((e) => e.number === epNumber);

      if (matched) {
        preview = {
          title: matched.name || '',
          image: matched.image?.medium || matched.image?.original || null,
          airdate: matched.airdate || '',
          runtime: matched.runtime || null,
          summary: stripHtml(matched.summary || ''),
          source: 'TVMaze'
        };
      }
    }
  } catch (err) {
    console.warn('[TVMaze] Episode preview error:', err);
  }

  // 2. Kitsu fallback for Anime (if missing image or no TVMaze match)
  if (isAnime && (!preview || !preview.image)) {
    try {
      const kKey = cleanTitle.toLowerCase();
      let kitsuId = kitsuAnimeCache.get(kKey);
      if (kitsuId === undefined) {
        const kRes = await fetch(
          `https://kitsu.io/api/edge/anime?filter[text]=${encodeURIComponent(cleanTitle)}&page[limit]=3`
        );
        if (kRes.ok) {
          const kJson = await kRes.json();
          kitsuId = kJson?.data?.[0]?.id || null;
        } else {
          kitsuId = null;
        }
        kitsuAnimeCache.set(kKey, kitsuId);
      }

      if (kitsuId) {
        const epRes = await fetch(
          `https://kitsu.io/api/edge/anime/${kitsuId}/episodes?filter[number]=${epNumber}&page[limit]=1`
        );
        if (epRes.ok) {
          const epJson = await epRes.json();
          const attr = epJson?.data?.[0]?.attributes;
          if (attr) {
            preview = {
              title: preview?.title || attr.canonicalTitle || '',
              image: preview?.image || attr.thumbnail?.original || null,
              airdate: preview?.airdate || attr.airdate || '',
              runtime: preview?.runtime || attr.length || null,
              summary: preview?.summary || stripHtml(attr.synopsis || ''),
              source: preview?.source || 'Kitsu'
            };
          }
        }
      }
    } catch (err) {
      console.warn('[Kitsu] Episode preview error:', err);
    }
  }

  episodePreviewCache.set(cacheKey, preview);
  return preview;
};

const actorProfileCache = new Map();

/**
 * Search actors/people by name (TVMaze People API — fast, free, no key)
 */
export const searchActors = async (query) => {
  const q = (query || '').trim();
  if (q.length < 2) return [];
  try {
    const res = await fetch(`https://api.tvmaze.com/search/people?q=${encodeURIComponent(q)}`);
    if (!res.ok) return [];
    const list = await res.json();
    if (!Array.isArray(list)) return [];
    return list
      .filter((item) => item?.person?.name)
      .slice(0, 4)
      .map(({ person }) => ({
        id: person.id,
        name: person.name,
        image: person.image?.medium || person.image?.original || null,
        country: person.country?.name || '',
        birthday: person.birthday || ''
      }));
  } catch {
    return [];
  }
};

/**
 * Fetch Actor Profile (photo, bio info) + Playable KKPhim Movies starring this actor
 * Pipeline: TVMaze People + Wikidata SPARQL filmography -> matched against KKPhim search
 */
export const fetchActorProfileAndMovies = async (actorName) => {
  const cleanName = (actorName || '').trim();
  if (!cleanName) return { profile: { name: '' }, movies: [] };

  const cacheKey = cleanName.toLowerCase();
  if (actorProfileCache.has(cacheKey)) {
    return actorProfileCache.get(cacheKey);
  }

  const profile = {
    name: cleanName,
    image: null,
    country: '',
    birthday: ''
  };

  const titleCandidates = new Map(); // normalizedTitle -> { query, year }
  const addCandidate = (rawTitle, year = null) => {
    if (!rawTitle || /^Q\d+$/.test(rawTitle)) return;
    const cleaned = rawTitle.replace(/\s*\(\d{4}\)\s*$/, '').trim();
    if (cleaned.length < 2) return;
    const key = cleaned.toLowerCase();
    if (!titleCandidates.has(key)) {
      titleCandidates.set(key, { query: cleaned, year: year ? Number(year) : null });
    }
  };

  // 1. Parallel fetch: TVMaze Person + Cast Credits AND Wikidata SPARQL Filmography
  const escapedName = cleanName.replace(/\\/g, '\\\\').replace(/"/g, '\\"');
  const sparql = `
    SELECT DISTINCT ?filmEn ?filmVi (YEAR(?date) AS ?year) WHERE {
      { ?person rdfs:label "${escapedName}"@en . }
      UNION
      { ?person rdfs:label "${escapedName}"@vi . }
      ?film wdt:P161 ?person .
      OPTIONAL { ?film wdt:P577 ?date . }
      OPTIONAL { ?film rdfs:label ?filmEn . FILTER(LANG(?filmEn) = "en") }
      OPTIONAL { ?film rdfs:label ?filmVi . FILTER(LANG(?filmVi) = "vi") }
    }
    ORDER BY DESC(?year)
    LIMIT 24
  `;

  const [tvMazeRes, wikidataRes] = await Promise.allSettled([
    (async () => {
      const pRes = await fetch(
        `https://api.tvmaze.com/search/people?q=${encodeURIComponent(cleanName)}`
      );
      if (!pRes.ok) return;
      const pList = await pRes.json();
      const matched =
        pList.find((x) => x?.person?.name?.toLowerCase() === cleanName.toLowerCase()) ||
        pList[0];
      if (!matched?.person) return;

      profile.image = matched.person.image?.original || matched.person.image?.medium || null;
      profile.country = matched.person.country?.name || '';
      profile.birthday = matched.person.birthday || '';

      const creditsRes = await fetch(
        `https://api.tvmaze.com/people/${matched.person.id}/castcredits?embed=show`
      );
      if (!creditsRes.ok) return;
      const credits = await creditsRes.json();
      if (Array.isArray(credits)) {
        credits.forEach((c) => {
          const show = c?._embedded?.show;
          if (show?.name) {
            const yr = show.premiered ? parseInt(show.premiered.slice(0, 4), 10) : null;
            addCandidate(show.name, yr);
          }
        });
      }
    })(),
    (async () => {
      const wdRes = await fetch(
        `https://query.wikidata.org/sparql?format=json&query=${encodeURIComponent(sparql)}`,
        { headers: { Accept: 'application/sparql-results+json' } }
      );
      if (!wdRes.ok) return;
      const wdJson = await wdRes.json();
      const bindings = wdJson?.results?.bindings || [];
      bindings.forEach((row) => {
        const yr = row?.year?.value ? parseInt(row.year.value, 10) : null;
        if (row?.filmEn?.value) addCandidate(row.filmEn.value, yr);
        else if (row?.filmVi?.value) addCandidate(row.filmVi.value, yr);
      });
    })()
  ]);

  void tvMazeRes;
  void wikidataRes;

  // 2. Match discovered titles against KKPhim (batched parallel search)
  const candidates = Array.from(titleCandidates.values())
    .sort((a, b) => (b.year || 0) - (a.year || 0))
    .slice(0, 14);

  const matchedMoviesMap = new Map();

  const searchOne = async (cand) => {
    try {
      const res = await searchMovies('kkphim', cand.query, 1);
      const items = res?.items || [];
      if (items.length === 0) return;

      const qLower = cand.query.toLowerCase();
      // Pick the closest title match (preferring matching originName/name + year)
      const best =
        items.find((m) => {
          const orig = (m.originName || '').toLowerCase();
          const name = (m.name || '').toLowerCase();
          const titleOk = orig === qLower || name === qLower || orig.includes(qLower) || qLower.includes(orig);
          const yearOk = !cand.year || !m.year || Math.abs(Number(m.year) - cand.year) <= 1;
          return titleOk && yearOk;
        }) ||
        items.find((m) => {
          const orig = (m.originName || '').toLowerCase();
          const name = (m.name || '').toLowerCase();
          return orig === qLower || name === qLower;
        });

      if (best && !matchedMoviesMap.has(best.slug)) {
        matchedMoviesMap.set(best.slug, best);
      }
    } catch {
      // Ignore individual title search errors
    }
  };

  // Run in 2 polite batches of 7 to avoid rate limits
  for (let i = 0; i < candidates.length; i += 7) {
    await Promise.all(candidates.slice(i, i + 7).map(searchOne));
  }

  const movies = Array.from(matchedMoviesMap.values()).sort(
    (a, b) => (Number(b.year) || 0) - (Number(a.year) || 0)
  );

  const result = { profile, movies };
  actorProfileCache.set(cacheKey, result);
  return result;
};

/**
 * Fetch full episode metadata map for a show (keyed by 1-based episode number)
 * Used for the Episode Cards preview mode (1 request per show, cached in memory)
 */
export const fetchShowEpisodesMap = async ({ title, originTitle, year, isAnime = false }) => {
  const cleanTitle = cleanSearchTitle(originTitle || title || '');
  if (!cleanTitle) return {};

  try {
    const show = await resolveTvMazeShow(cleanTitle, year, isAnime);
    if (!show?.id) return {};

    let eps = tvMazeEpisodesCache.get(show.id);
    if (!eps) {
      const epRes = await fetch(`https://api.tvmaze.com/shows/${show.id}/episodes`);
      if (epRes.ok) {
        eps = await epRes.json();
        tvMazeEpisodesCache.set(show.id, Array.isArray(eps) ? eps : []);
      } else {
        eps = [];
      }
    }

    const map = {};
    eps.forEach((ep, idx) => {
      const item = {
        title: ep.name || '',
        image: ep.image?.medium || ep.image?.original || null,
        airdate: ep.airdate || '',
        runtime: ep.runtime || null,
        summary: stripHtml(ep.summary || ''),
        source: 'TVMaze'
      };
      map[idx + 1] = item;
      if (ep.season === 1 && ep.number && !map[ep.number]) {
        map[ep.number] = item;
      }
    });
    return map;
  } catch (err) {
    console.warn('[TVMaze] Show episodes map error:', err);
    return {};
  }
};

const extractSeasonNumber = (title = '', originTitle = '') => {
  const combined = `${originTitle} ${title}`;
  const match = combined.match(/(?:Season|Phần|SS|Part|S)\s*0*(\d+)/i);
  return match ? parseInt(match[1], 10) : 1;
};

const cleanSearchTitle = (raw = '') =>
  raw
    .replace(/\([^)]*\)/g, ' ')
    .replace(/(Phần|Season|SS|Part|Tập|Tap|Movie|Full|Vietsub|Thuyết Minh|Lồng Tiếng)\s*\d*/gi, ' ')
    .replace(/[:\-–_]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();

const fetchJsonWithTimeout = async (url, options = {}, timeoutMs = 4500) => {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const res = await fetch(url, { ...options, signal: controller.signal });
    if (!res.ok) return null;
    return await res.json();
  } catch {
    return null;
  } finally {
    clearTimeout(timer);
  }
};

const resolveMalId = async (searchQuery, seasonNumber) => {
  const cacheKey = `${searchQuery.toLowerCase()}::s${seasonNumber}`;
  if (malIdCache.has(cacheKey)) return malIdCache.get(cacheKey);

  const queryTerm = seasonNumber > 1 ? `${searchQuery} Season ${seasonNumber}` : searchQuery;

  // Fast primary: AniList GraphQL (returns idMal in ~150ms with high uptime)
  try {
    const gql = `query ($search: String) {
      Page(perPage: 5) {
        media(search: $search, type: ANIME, sort: POPULARITY_DESC) {
          idMal
          format
          title { romaji english }
        }
      }
    }`;
    const aniData = await fetchJsonWithTimeout(
      'https://graphql.anilist.co',
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
        body: JSON.stringify({ query: gql, variables: { search: queryTerm } })
      },
      4000
    );
    const list = aniData?.data?.Page?.media || [];
    const normalizedQuery = searchQuery.toLowerCase();
    const matched =
      list.find((m) => m.idMal && m.format === 'TV' && (
        m.title?.english?.toLowerCase() === normalizedQuery ||
        m.title?.romaji?.toLowerCase() === normalizedQuery
      )) ||
      list.find((m) => m.idMal && m.format === 'TV') ||
      list.find((m) => m.idMal);
    if (matched?.idMal) {
      malIdCache.set(cacheKey, matched.idMal);
      return matched.idMal;
    }
  } catch {
    // fallback to Jikan below
  }

  // Fallback: Jikan with strict 4s timeout (never hangs the pipeline!)
  const fetchCandidates = async (term, onlyTv = true) => {
    const url = `https://api.jikan.moe/v4/anime?q=${encodeURIComponent(term)}&limit=6${onlyTv ? '&type=tv' : ''}`;
    const json = await fetchJsonWithTimeout(url, {}, 4000);
    return Array.isArray(json?.data) ? json.data : [];
  };

  let candidates = await fetchCandidates(queryTerm, true);
  if (candidates.length === 0 && seasonNumber > 1) {
    candidates = await fetchCandidates(searchQuery, true);
  }
  if (candidates.length === 0) {
    candidates = await fetchCandidates(searchQuery, false);
  }

  if (candidates.length === 0) {
    malIdCache.set(cacheKey, null);
    return null;
  }

  const normalizedQuery = searchQuery.toLowerCase();
  const scored = candidates.map((item) => {
    const titles = [item.title, item.title_english, ...(item.title_synonyms || [])]
      .filter(Boolean)
      .map((t) => t.toLowerCase());
    let score = 0;
    if (titles.some((t) => t === normalizedQuery)) score += 100;
    else if (titles.some((t) => t.startsWith(normalizedQuery))) score += 60;
    else if (titles.some((t) => t.includes(normalizedQuery))) score += 30;
    if (item.type === 'TV') score += 25;
    if (seasonNumber > 1 && titles.some((t) => t.includes(`${seasonNumber}`))) score += 20;
    score += Math.min((item.members || 0) / 100000, 15);
    return { malId: item.mal_id, score };
  });

  scored.sort((a, b) => b.score - a.score);
  const bestId = scored[0]?.malId || null;
  malIdCache.set(cacheKey, bestId);
  return bestId;
};

/**
 * Fetch verified Intro / Recap / Outro timestamps IN PARALLEL (fast ~300ms, never blocked by slow APIs):
 * - IntroDB /segments (via TVMaze -> IMDb) for TV series, Dramas & Anime
 * - AniSkip v2 (via AniList/Jikan MAL ID) for Anime
 */
export const fetchSkipTimes = async (title, originTitle, episodeName, durationSec = 0) => {
  const result = { op: null, recap: null, ed: null, source: null };

  if (!episodeName || /^full$/i.test(episodeName.trim())) {
    return result;
  }

  const epMatch = episodeName.match(/\d+/);
  const epNumber = epMatch ? parseInt(epMatch[0], 10) : 1;
  const seasonNumber = extractSeasonNumber(title, originTitle);
  const cleanTitle = cleanSearchTitle(originTitle || title || '');
  if (!cleanTitle) return result;

  const fetchFromIntroDb = async () => {
    const out = { op: null, recap: null, ed: null };
    try {
      const imdbId = await resolveImdbId(cleanTitle);
      if (!imdbId) return out;
      const data = await fetchJsonWithTimeout(
        `https://api.introdb.app/segments?imdb_id=${encodeURIComponent(imdbId)}&season=${seasonNumber}&episode=${epNumber}`,
        {},
        4500
      );
      if (!data) return out;
      if (data?.intro?.start_sec != null && data?.intro?.end_sec != null && data.intro.end_sec > data.intro.start_sec) {
        out.op = { start: data.intro.start_sec, end: data.intro.end_sec };
      }
      if (data?.recap?.start_sec != null && data?.recap?.end_sec != null && data.recap.end_sec > data.recap.start_sec) {
        out.recap = { start: data.recap.start_sec, end: data.recap.end_sec };
      }
      if (data?.outro?.start_sec != null && data?.outro?.end_sec != null && data.outro.end_sec > data.outro.start_sec) {
        out.ed = { start: data.outro.start_sec, end: data.outro.end_sec };
      }
    } catch {
      // ignore
    }
    return out;
  };

  const fetchFromAniSkip = async () => {
    const out = { op: null, recap: null, ed: null };
    try {
      const malId = await resolveMalId(cleanTitle, seasonNumber);
      if (!malId) return out;
      const roundedLen = durationSec > 60 ? Math.round(durationSec) : 0;
      let aniskipData = await fetchJsonWithTimeout(
        `https://api.aniskip.com/v2/skip-times/${malId}/${epNumber}?types=op&types=ed&types=mixed-op&types=mixed-ed&types=recap&episodeLength=${roundedLen}`,
        {},
        4500
      );
      if ((!aniskipData || !aniskipData.found) && roundedLen > 0) {
        aniskipData = await fetchJsonWithTimeout(
          `https://api.aniskip.com/v2/skip-times/${malId}/${epNumber}?types=op&types=ed&types=mixed-op&types=mixed-ed&types=recap&episodeLength=0`,
          {},
          4500
        );
      }
      if (aniskipData?.found && Array.isArray(aniskipData.results)) {
        for (const item of aniskipData.results) {
          const type = item.skipType?.toLowerCase();
          const start = item.interval?.startTime;
          const end = item.interval?.endTime;
          if (start == null || end == null || end <= start) continue;

          if ((type === 'op' || type === 'mixed-op') && !out.op) {
            out.op = { start, end };
          } else if (type === 'recap' && !out.recap) {
            out.recap = { start, end };
          } else if ((type === 'ed' || type === 'mixed-ed') && !out.ed) {
            out.ed = { start, end };
          }
        }
      }
    } catch {
      // ignore
    }
    return out;
  };

  // Run BOTH in parallel with strict 4.5s timeouts and merge best verified segments
  const [introDbRes, aniSkipRes] = await Promise.all([fetchFromIntroDb(), fetchFromAniSkip()]);

  result.op = introDbRes.op || aniSkipRes.op;
  result.recap = introDbRes.recap || aniSkipRes.recap;
  result.ed = introDbRes.ed || aniSkipRes.ed;

  const hasIntroDb = Boolean(introDbRes.op || introDbRes.recap || introDbRes.ed);
  const hasAniSkip = Boolean(aniSkipRes.op || aniSkipRes.recap || aniSkipRes.ed);
  if (hasIntroDb && hasAniSkip) result.source = 'IntroDB + AniSkip';
  else if (hasIntroDb) result.source = 'IntroDB';
  else if (hasAniSkip) result.source = 'AniSkip';

  return result;
};
