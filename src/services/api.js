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
      year: item.year || '',
      quality: item.quality || 'FHD',
      lang: item.lang || item.language || 'Vietsub',
      episodeCurrent: item.episode_current || item.current_episode || '',
      source: source
    };
  });
};

// Normalize detail structure
export const normalizeMovieDetail = (data, source) => {
  if (!data) return null;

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
    servers: servers,
    source: source
  };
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
  if (source === 'nguonc') {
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
  if (typeSlug === 'phim-ngan' || typeSlug === 'short-drama') {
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
export const fetchSkipTimes = async (title, originTitle, episodeName, durationSec = 1440) => {
  let opStart = null;
  let opEnd = null;
  let edStart = null;
  let edEnd = null;

  // Extract episode number
  let epNumber = 1;
  const match = (episodeName || '').match(/\d+/);
  if (match) {
    epNumber = parseInt(match[0], 10);
  }

  // Clean title for search
  const cleanTitle = (originTitle || title || '')
    .replace(/(Phần|Season|SS|Tập|Tap|Movie|Full)\s*\d*/gi, '')
    .replace(/[:\-–]/g, ' ')
    .trim();

  // 1. Try AniSkip + Jikan for Anime
  try {
    const jikanRes = await fetch(`https://api.jikan.moe/v4/anime?q=${encodeURIComponent(cleanTitle)}&limit=1`);
    if (jikanRes.ok) {
      const jikanData = await jikanRes.json();
      const malId = jikanData?.data?.[0]?.mal_id;
      if (malId) {
        const lengthParam = durationSec > 0 ? durationSec : 1440;
        const aniskipRes = await fetch(
          `https://api.aniskip.com/v2/skip-times/${malId}/${epNumber}?types=op&types=ed&types=mixed-op&types=mixed-ed&types=recap&episodeLength=${lengthParam}`
        );
        if (aniskipRes.ok) {
          const aniskipData = await aniskipRes.json();
          if (aniskipData?.found && Array.isArray(aniskipData.results)) {
            for (const item of aniskipData.results) {
              const type = item.skipType?.toLowerCase();
              const start = item.interval?.startTime;
              const end = item.interval?.endTime;
              if (start != null && end != null) {
                if (type === 'op' || type === 'mixed-op' || type === 'recap') {
                  opStart = start;
                  opEnd = end;
                } else if (type === 'ed' || type === 'mixed-ed') {
                  edStart = start;
                  edEnd = end;
                }
              }
            }
          }
        }
      }
    }
  } catch (err) {
    console.warn('[AniSkip] Skip times search error:', err);
  }

  // 2. If no anime OP found, try TMDB -> IMDb -> IntroDB for TV Shows / Movies
  if (opStart == null) {
    try {
      const tmdbRes = await fetch(
        `https://api.themoviedb.org/3/search/tv?api_key=e69622d0fb7be43d9fb5a287c80521ca&query=${encodeURIComponent(cleanTitle)}`
      );
      if (tmdbRes.ok) {
        const tmdbData = await tmdbRes.json();
        const tvId = tmdbData?.results?.[0]?.id;
        if (tvId) {
          const extRes = await fetch(
            `https://api.themoviedb.org/3/tv/${tvId}/external_ids?api_key=e69622d0fb7be43d9fb5a287c80521ca`
          );
          if (extRes.ok) {
            const extData = await extRes.json();
            const imdbId = extData?.imdb_id;
            if (imdbId) {
              const introRes = await fetch(`https://api.introdb.app/intro?imdb=${imdbId}`);
              if (introRes.ok) {
                const introData = await introRes.json();
                if (introData?.start != null && introData?.end != null) {
                  opStart = introData.start;
                  opEnd = introData.end;
                }
              }
            }
          }
        }
      }
    } catch (err) {
      console.warn('[IntroDB] Skip times search error:', err);
    }
  }

  return {
    op: opStart != null && opEnd != null ? { start: opStart, end: opEnd } : null,
    ed: edStart != null && edEnd != null ? { start: edStart, end: edEnd } : null,
  };
};
