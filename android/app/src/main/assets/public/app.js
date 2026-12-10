// App State
const state = {
  currentView: 'home',
  currentPage: 1,
  currentSearchPage: 1,
  searchQuery: '',
  selectedAnimeSlug: null,
  selectedAnimeDetail: null,
  activeEpisodeSlug: null,
  activeEpisodeIndex: 0,
  activeServerIndex: 0,
  capturedM3u8Url: null,
  featuredAnime: [],
  activeFeaturedIndex: 0,
  watchlist: JSON.parse(localStorage.getItem('watchlist') || '[]'),
  history: JSON.parse(localStorage.getItem('history') || '[]')
};

// API Endpoints
const API_BASE = 'https://phimapi.com';
const IMAGE_CDN = 'https://phimimg.com';

const ENDPOINTS = {
  animeList: (page) => `${API_BASE}/v1/api/danh-sach/hoat-hinh?page=${page}&limit=12`,
  newMovies: (page) => `${API_BASE}/danh-sach/phim-moi-cap-nhat?page=${page}`,
  search: (keyword, page) => `${API_BASE}/v1/api/tim-kiem?keyword=${encodeURIComponent(keyword)}&page=${page}&limit=12`,
  detail: (slug) => `${API_BASE}/phim/${slug}`
};

// Helper to format image URLs
function getFullImageUrl(url) {
  if (!url) return 'https://placehold.co/300x450/121120/8b5cf6?text=AnimeNeko';
  if (url.startsWith('http')) return url;
  return `${IMAGE_CDN}/${url}`;
}

// Fetch helper with timeout (direct fetch, bypassing slow CORS proxies)
async function fetchWithTimeout(url, timeout = 8000) {
  const controller = new AbortController();
  const id = setTimeout(() => controller.abort(), timeout);
  try {
    const res = await fetch(url, { signal: controller.signal });
    clearTimeout(id);
    return res;
  } catch (err) {
    clearTimeout(id);
    throw err;
  }
}

async function fetchApi(url) {
  try {
    const res = await fetchWithTimeout(url, 8000);
    if (!res.ok) throw new Error('Yêu cầu dữ liệu thất bại');
    return await res.json();
  } catch (err) {
    console.error('API Fetch error:', err);
    throw new Error('Lỗi kết nối. Vui lòng kiểm tra mạng hoặc thử lại sau.');
  }
}

// Spatial Navigation for D-pad / TV remote control
const SpatialNav = {
  currentFocused: null,

  init() {
    document.addEventListener('keydown', (e) => this.handleKey(e));
    
    // Add tabIndex helper to static nav links
    document.querySelectorAll('.nav-link-item, #theme-toggle-btn, #search-input').forEach(el => {
      if (!el.hasAttribute('tabindex')) {
        el.setAttribute('tabindex', '0');
      }
    });

    // Auto-focus default on load
    setTimeout(() => this.focusDefault(), 500);
  },

  getFocusableElements() {
    const selectors = [
      '.nav-link-item',
      '#search-input',
      '#theme-toggle-btn',
      '.btn-cta-watch',
      '.btn-cta-fav',
      '.hero-slider-card',
      '.anime-card',
      '.page-btn',
      '.btn-primary',
      '.btn-secondary',
      '.server-tab',
      '.episode-btn',
      '.player-wrapper'
    ];
    const all = Array.from(document.querySelectorAll(selectors.join(', ')));
    return all.filter(el => {
      const rect = el.getBoundingClientRect();
      const style = window.getComputedStyle(el);
      return rect.width > 0 && rect.height > 0 && 
             style.display !== 'none' && 
             style.visibility !== 'hidden' && 
             style.opacity !== '0' &&
             !el.disabled;
    });
  },

  focus(el) {
    if (this.currentFocused) {
      this.currentFocused.classList.remove('dpad-focused');
      this.currentFocused.blur();
    }
    this.currentFocused = el;
    if (el) {
      el.classList.add('dpad-focused');
      el.focus();
      el.scrollIntoView({ behavior: 'smooth', block: 'center', inline: 'nearest' });
      
      if (el.classList.contains('player-wrapper')) {
        document.body.classList.add('player-focused');
      } else {
        document.body.classList.remove('player-focused');
      }
    } else {
      document.body.classList.remove('player-focused');
    }
  },

  focusDefault() {
    const elements = this.getFocusableElements();
    if (elements.length > 0) {
      const contentEl = elements.find(el => 
        el.classList.contains('anime-card') || 
        el.classList.contains('btn-primary') ||
        el.classList.contains('btn-cta-watch') ||
        el.classList.contains('episode-btn')
      );
      this.focus(contentEl || elements[0]);
    }
  },

  move(direction) {
    const elements = this.getFocusableElements();
    if (elements.length === 0) return;

    if (!this.currentFocused || !elements.includes(this.currentFocused)) {
      this.focusDefault();
      return;
    }

    const currentRect = this.currentFocused.getBoundingClientRect();
    const curX = currentRect.left + currentRect.width / 2;
    const curY = currentRect.top + currentRect.height / 2;

    let bestCandidate = null;
    let minScore = Infinity;

    elements.forEach(el => {
      if (el === this.currentFocused) return;

      const rect = el.getBoundingClientRect();
      const elX = rect.left + rect.width / 2;
      const elY = rect.top + rect.height / 2;

      const dx = elX - curX;
      const dy = elY - curY;

      let isValid = false;
      let score = Infinity;

      if (direction === 'left' && dx < -1) {
        isValid = Math.abs(dy) <= Math.abs(dx) * 1.5;
        score = -dx + 2.5 * Math.abs(dy);
      } else if (direction === 'right' && dx > 1) {
        isValid = Math.abs(dy) <= Math.abs(dx) * 1.5;
        score = dx + 2.5 * Math.abs(dy);
      } else if (direction === 'up' && dy < -1) {
        isValid = Math.abs(dx) <= Math.abs(dy) * 1.5;
        score = -dy + 2.5 * Math.abs(dx);
      } else if (direction === 'down' && dy > 1) {
        isValid = Math.abs(dx) <= Math.abs(dy) * 1.5;
        score = dy + 2.5 * Math.abs(dx);
      }

      if (isValid && score < minScore) {
        minScore = score;
        bestCandidate = el;
      }
    });

    if (bestCandidate) {
      this.focus(bestCandidate);
    }
  },

  handleKey(e) {
    const isTyping = document.activeElement === document.getElementById('search-input');
    
    if (isTyping && ['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown'].includes(e.key)) {
      if (e.key === 'ArrowDown') {
        document.getElementById('search-input').blur();
        this.move('down');
        e.preventDefault();
      }
      return;
    }

    if (this.currentFocused && this.currentFocused.classList.contains('player-wrapper')) {
      const video = document.getElementById('native-video-player');
      if (video && video.style.display !== 'none') {
        if (e.key === 'ArrowLeft') {
          e.preventDefault();
          video.currentTime = Math.max(0, video.currentTime - 10);
          return;
        } else if (e.key === 'ArrowRight') {
          e.preventDefault();
          video.currentTime = Math.min(video.duration || 0, video.currentTime + 10);
          return;
        }
      }
    }

    switch (e.key) {
      case 'ArrowUp':
        e.preventDefault();
        this.move('up');
        break;
      case 'ArrowDown':
        e.preventDefault();
        this.move('down');
        break;
      case 'ArrowLeft':
        e.preventDefault();
        this.move('left');
        break;
      case 'ArrowRight':
        e.preventDefault();
        this.move('right');
        break;
      case 'Enter':
        if (this.currentFocused) {
          e.preventDefault();
          if (this.currentFocused.classList.contains('player-wrapper')) {
            const video = document.getElementById('native-video-player');
            if (video && video.style.display !== 'none') {
              if (video.paused) {
                video.play().catch(err => console.log(err));
              } else {
                video.pause();
              }
            }
          } else {
            this.currentFocused.click();
          }
        }
        break;
      case 'Escape':
      case 'Backspace':
        if (isTyping) {
          document.getElementById('search-input').blur();
          this.focus(document.getElementById('nav-home'));
          e.preventDefault();
          break;
        }
        
        if (state.currentView === 'watch') {
          e.preventDefault();
          backToDetail();
        } else if (state.currentView === 'detail') {
          e.preventDefault();
          switchView('home');
        } else if (state.currentView === 'search') {
          e.preventDefault();
          switchView('home');
        } else if (state.currentView === 'watchlist' || state.currentView === 'history') {
          e.preventDefault();
          switchView('home');
        }
        break;
    }
  }
};

// Theme Management
function initTheme() {
  const savedTheme = localStorage.getItem('theme') || 'dark';
  const body = document.body;
  const themeBtn = document.getElementById('theme-toggle-btn');
  
  if (savedTheme === 'light') {
    body.classList.add('light-mode');
    if (themeBtn) themeBtn.innerHTML = '<i class="fa-solid fa-sun"></i>';
  } else {
    body.classList.remove('light-mode');
    if (themeBtn) themeBtn.innerHTML = '<i class="fa-solid fa-moon"></i>';
  }
}

// Switch toggle theme
function toggleTheme() {
  const body = document.body;
  const themeBtn = document.getElementById('theme-toggle-btn');
  
  if (body.classList.contains('light-mode')) {
    body.classList.remove('light-mode');
    localStorage.setItem('theme', 'dark');
    if (themeBtn) themeBtn.innerHTML = '<i class="fa-solid fa-moon"></i>';
  } else {
    body.classList.add('light-mode');
    localStorage.setItem('theme', 'light');
    if (themeBtn) themeBtn.innerHTML = '<i class="fa-solid fa-sun"></i>';
  }
}

// Initial Launch
document.addEventListener('DOMContentLoaded', () => {
  initTheme();
  switchView('home');
  setupSearchInput();
  SpatialNav.init();
});

// View Routing
function switchView(viewName) {
  state.currentView = viewName;
  
  document.querySelectorAll('.nav-link-item').forEach(item => item.classList.remove('active'));
  const activeNav = document.getElementById(`nav-${viewName}`);
  if (activeNav) activeNav.classList.add('active');

  document.querySelectorAll('.app-view').forEach(view => view.style.display = 'none');

  if (viewName === 'home') {
    document.getElementById('view-home').style.display = 'block';
    loadAnimeList(state.currentPage);
  } else if (viewName === 'watchlist') {
    document.getElementById('view-watchlist').style.display = 'block';
    renderWatchlist();
  } else if (viewName === 'history') {
    document.getElementById('view-history').style.display = 'block';
    renderHistory();
  } else if (viewName === 'search') {
    document.getElementById('view-search').style.display = 'block';
  } else if (viewName === 'detail') {
    document.getElementById('view-detail').style.display = 'block';
  } else if (viewName === 'watch') {
    document.getElementById('view-watch').style.display = 'block';
  }
  
  window.scrollTo({ top: 0, behavior: 'smooth' });
  setTimeout(() => SpatialNav.focusDefault(), 200);
}

// Render Continue Watching section from History
function renderContinueWatching() {
  const section = document.getElementById('continue-watching-section');
  const container = document.getElementById('continue-watching-container');
  if (!section || !container) return;

  if (state.history.length === 0) {
    section.style.display = 'none';
    return;
  }

  section.style.display = 'block';
  container.innerHTML = '';
  state.history.slice(0, 6).forEach(anime => {
    const card = document.createElement('div');
    card.className = 'anime-card';
    card.setAttribute('tabindex', '0');
    card.onclick = () => showDetail(anime.slug);

    card.innerHTML = `
      <div class="card-img-container">
        <img src="${anime.thumb_url}" alt="${anime.name}" onerror="this.src='https://placehold.co/300x450/121120/8b5cf6?text=AnimeNeko'">
        <div class="card-badge" style="color: var(--accent-pink); border-color: rgba(236,72,153,0.3)">Xem tiếp</div>
        <div class="card-episode-badge" style="background: var(--accent-pink); box-shadow: var(--glow-pink);">Tập ${anime.watchedEpisode.name}</div>
      </div>
      <div class="card-info">
        <h4 class="card-title">${anime.name}</h4>
        <div class="card-original-title">${anime.original_name || ''}</div>
      </div>
    `;
    container.appendChild(card);
  });
}

// Load Home Anime List (Newly Updated Movies & Continue Watching)
async function loadAnimeList(page) {
  state.currentPage = page;
  
  // Render Continue Watching list
  renderContinueWatching();

  const container = document.getElementById('new-movies-container');
  const paginationContainer = document.getElementById('pagination-container');
  if (!container || !paginationContainer) return;

  renderSkeletons(container, 12);
  paginationContainer.innerHTML = '';

  try {
    const response = await fetchApi(ENDPOINTS.newMovies(page));
    if (response && response.items) {
      const items = response.items;
      renderAnimeGrid(container, items);
      
      const pagination = response.pagination;
      const paginateObj = {
        current_page: pagination.currentPage,
        total_page: pagination.totalPages
      };
      renderPagination(paginationContainer, paginateObj, loadAnimeList);
    } else {
      container.innerHTML = '<div class="no-data">Không tải được danh sách Anime mới cập nhật.</div>';
    }
  } catch (err) {
    container.innerHTML = `<div class="no-data">Lỗi: ${err.message}. Vui lòng thử lại.</div>`;
  }
}

// Setup Search
function setupSearchInput() {
  const input = document.getElementById('search-input');
  input.value = '';
}

function handleSearchKeyPress(event) {
  if (event.key === 'Enter') {
    const keyword = event.target.value.trim();
    if (keyword) {
      performSearch(keyword, 1);
    }
  }
}

async function performSearch(keyword, page) {
  state.searchQuery = keyword;
  state.currentSearchPage = page;
  switchView('search');

  document.getElementById('search-query-title').innerText = `"${keyword}"`;
  const container = document.getElementById('search-list-container');
  const paginationContainer = document.getElementById('search-pagination-container');
  
  renderSkeletons(container, 12);
  paginationContainer.innerHTML = '';

  try {
    const response = await fetchApi(ENDPOINTS.search(keyword, page));
    if (response && response.data && response.data.items && response.data.items.length > 0) {
      renderAnimeGrid(container, response.data.items);
      
      const pagination = response.data.params.pagination;
      const paginateObj = {
        current_page: pagination.currentPage,
        total_page: pagination.totalPages
      };
      renderPagination(paginationContainer, paginateObj, (p) => performSearch(keyword, p));
    } else {
      container.innerHTML = '<div class="no-data" style="grid-column: 1/-1; text-align: center; padding: 3rem; color: var(--text-secondary);">Không tìm thấy Anime nào phù hợp.</div>';
    }
  } catch (err) {
    container.innerHTML = `<div class="no-data">Lỗi: ${err.message}. Vui lòng thử lại.</div>`;
  }
}

// Render Anime Cards
function renderAnimeGrid(container, items) {
  container.innerHTML = '';
  items.forEach(anime => {
    const card = document.createElement('div');
    card.className = 'anime-card';
    card.setAttribute('tabindex', '0');
    card.onclick = () => showDetail(anime.slug);

    const thumbUrl = getFullImageUrl(anime.thumb_url);
    const epBadge = anime.episode_current ? `<div class="card-episode-badge">${anime.episode_current}</div>` : '';
    const qualityBadge = anime.quality ? `<div class="card-badge">${anime.quality}</div>` : '';

    card.innerHTML = `
      <div class="card-img-container">
        <img src="${thumbUrl}" alt="${anime.name}" onerror="this.src='https://placehold.co/300x450/121120/8b5cf6?text=AnimeNeko'">
        ${qualityBadge}
        ${epBadge}
      </div>
      <div class="card-info">
        <h4 class="card-title">${anime.name}</h4>
        <div class="card-original-title">${anime.origin_name || ''}</div>
      </div>
    `;
    container.appendChild(card);
  });
}

// Slider logic removed as homepage slider is replaced by lists

// Render Skeletons
function renderSkeletons(container, count) {
  container.innerHTML = '';
  for (let i = 0; i < count; i++) {
    const skeleton = document.createElement('div');
    skeleton.className = 'skeleton-card';
    skeleton.innerHTML = `
      <div class="skeleton skeleton-img"></div>
      <div class="skeleton-text">
        <div class="skeleton skeleton-line"></div>
        <div class="skeleton skeleton-line short"></div>
      </div>
    `;
    container.appendChild(skeleton);
  }
}

// Render Pagination
function renderPagination(container, paginate, callback) {
  if (!paginate || paginate.total_page <= 1) return;

  const current = paginate.current_page;
  const total = paginate.total_page;

  const prevBtn = document.createElement('button');
  prevBtn.className = 'page-btn';
  prevBtn.innerHTML = '<i class="fa-solid fa-chevron-left"></i>';
  prevBtn.disabled = current === 1;
  prevBtn.onclick = () => callback(current - 1);
  container.appendChild(prevBtn);

  let start = Math.max(1, current - 2);
  let end = Math.min(total, current + 2);

  if (start > 1) {
    const pageOne = document.createElement('button');
    pageOne.className = 'page-btn';
    pageOne.innerText = '1';
    pageOne.onclick = () => callback(1);
    container.appendChild(pageOne);

    if (start > 2) {
      const dots = document.createElement('span');
      dots.innerText = '...';
      dots.style.color = 'var(--text-secondary)';
      dots.style.padding = '0 0.5rem';
      container.appendChild(dots);
    }
  }

  for (let i = start; i <= end; i++) {
    const btn = document.createElement('button');
    btn.className = `page-btn ${i === current ? 'active' : ''}`;
    btn.innerText = i;
    btn.onclick = () => callback(i);
    container.appendChild(btn);
  }

  if (end < total) {
    if (end < total - 1) {
      const dots = document.createElement('span');
      dots.innerText = '...';
      dots.style.color = 'var(--text-secondary)';
      dots.style.padding = '0 0.5rem';
      container.appendChild(dots);
    }

    const lastPage = document.createElement('button');
    lastPage.className = 'page-btn';
    lastPage.innerText = total;
    lastPage.onclick = () => callback(total);
    container.appendChild(lastPage);
  }

  const nextBtn = document.createElement('button');
  nextBtn.className = 'page-btn';
  nextBtn.innerHTML = '<i class="fa-solid fa-chevron-right"></i>';
  nextBtn.disabled = current === total;
  nextBtn.onclick = () => callback(current + 1);
  container.appendChild(nextBtn);
}

// Show Anime Details
async function showDetail(slug) {
  state.selectedAnimeSlug = slug;
  switchView('detail');
  
  const container = document.getElementById('detail-container');
  container.innerHTML = `
    <div style="grid-column: 1/-1; text-align: center; padding: 4rem;">
      <i class="fa-solid fa-circle-notch fa-spin" style="font-size: 3rem; color: var(--accent-purple);"></i>
      <p style="margin-top: 1rem; color: var(--text-secondary);">Đang tải thông tin chi tiết...</p>
    </div>
  `;

  try {
    const response = await fetchApi(ENDPOINTS.detail(slug));
    if (response && response.movie) {
      state.selectedAnimeDetail = response;
      renderDetail(response.movie, response.episodes);
    } else {
      container.innerHTML = '<div class="no-data">Không thể tải thông tin chi tiết anime này.</div>';
    }
  } catch (err) {
    container.innerHTML = `<div class="no-data">Lỗi: ${err.message}.</div>`;
  }
}

function renderDetail(movie, episodes) {
  const container = document.getElementById('detail-container');
  const isFav = state.watchlist.some(item => item.slug === movie.slug);
  const posterUrl = getFullImageUrl(movie.poster_url || movie.thumb_url);

  const categoriesText = (movie.category || []).map(c => c.name).join(', ') || 'N/A';
  const countryText = (movie.country || []).map(c => c.name).join(', ') || 'N/A';

  const favBtnHtml = isFav 
    ? `<button class="btn-secondary" onclick="toggleWatchlist('${movie.slug}')" style="color: var(--accent-pink); border-color: var(--accent-pink);"><i class="fa-solid fa-heart"></i> Đã thích</button>`
    : `<button class="btn-secondary" onclick="toggleWatchlist('${movie.slug}')"><i class="fa-regular fa-heart"></i> Thích Anime</button>`;

  const hasEpisodes = episodes && episodes.length > 0 && episodes[0].server_data && episodes[0].server_data.length > 0;
  const playBtnHtml = hasEpisodes 
    ? `<button class="btn-primary" onclick="watchEpisode(0, 0)"><i class="fa-solid fa-play"></i> Xem Ngay</button>`
    : `<button class="btn-primary" disabled style="opacity: 0.5; cursor: not-allowed;"><i class="fa-solid fa-ban"></i> Sắp ra mắt</button>`;

  container.innerHTML = `
    <div class="detail-sidebar">
      <div class="detail-poster">
        <img src="${posterUrl}" alt="${movie.name}" onerror="this.src='https://placehold.co/300x450/121120/8b5cf6?text=AnimeNeko'">
      </div>
      <div class="detail-actions">
        ${playBtnHtml}
        ${favBtnHtml}
      </div>
    </div>
    <div class="detail-main">
      <h1 class="detail-title">${movie.name}</h1>
      <h2 class="detail-original-title">${movie.origin_name || ''}</h2>
      
      <div class="meta-tags">
        ${movie.year ? `<span class="meta-tag"><i class="fa-regular fa-calendar"></i> ${movie.year}</span>` : ''}
        ${movie.quality ? `<span class="meta-tag accent"><i class="fa-solid fa-film"></i> ${movie.quality}</span>` : ''}
        ${countryText ? `<span class="meta-tag"><i class="fa-solid fa-earth-asia"></i> ${countryText}</span>` : ''}
        ${movie.episode_current ? `<span class="meta-tag" style="color: var(--accent-green); border-color: rgba(16, 185, 129, 0.3);"><i class="fa-solid fa-circle-check"></i> ${movie.episode_current}</span>` : ''}
      </div>

      <div class="detail-section">
        <div class="detail-section-title">Thể loại</div>
        <div class="detail-desc">${categoriesText}</div>
      </div>

      <div class="detail-section">
        <div class="detail-section-title">Nội dung tóm tắt</div>
        <div class="detail-desc">${movie.content || 'Không có mô tả nội dung.'}</div>
      </div>

      <div class="detail-section" style="display: grid; grid-template-columns: 1fr 1fr; gap: 1rem;">
        <div>
          <div class="detail-section-title" style="font-size: 0.95rem; margin-bottom: 0.25rem;">Thời lượng</div>
          <div class="detail-desc" style="font-size: 0.9rem;">${movie.time || 'N/A'}</div>
        </div>
        <div>
          <div class="detail-section-title" style="font-size: 0.95rem; margin-bottom: 0.25rem;">Ngôn ngữ</div>
          <div class="detail-desc" style="font-size: 0.9rem;">${movie.lang || 'N/A'}</div>
        </div>
      </div>
    </div>
  `;
}

// Watch Anime / Episode Management
let hlsInstance = null;

function watchEpisode(serverIndex, epIndex) {
  const detail = state.selectedAnimeDetail;
  if (!detail || !detail.episodes || detail.episodes.length === 0) return;

  state.activeServerIndex = serverIndex;
  state.activeEpisodeIndex = epIndex;
  
  const server = detail.episodes[serverIndex];
  const episode = server.server_data[epIndex];
  state.activeEpisodeSlug = episode.slug;

  switchView('watch');

  const title = `${detail.movie.name} - Tập ${episode.name}`;
  document.getElementById('watch-anime-title').innerText = title;
  
  const extBtn = document.getElementById('open-external-btn');
  const intBtn = document.getElementById('open-internal-btn');
  if (window.AndroidBridge && episode.link_m3u8) {
    if (extBtn) extBtn.style.display = 'inline-block';
    if (intBtn) intBtn.style.display = 'inline-block';
    window.AndroidBridge.playInternal(episode.link_m3u8, title);
  } else {
    if (extBtn) extBtn.style.display = 'none';
    if (intBtn) intBtn.style.display = 'none';
  }

  if (episode.link_m3u8) {
    playM3u8Stream(episode.link_m3u8, episode.link_embed);
  } else {
    fallbackToIframe(episode.link_embed);
  }

  const serverContainer = document.getElementById('server-tabs-container');
  serverContainer.innerHTML = '';
  detail.episodes.forEach((srv, idx) => {
    const tab = document.createElement('div');
    tab.className = `server-tab ${idx === serverIndex ? 'active' : ''}`;
    tab.setAttribute('tabindex', '0');
    tab.innerText = srv.server_name;
    tab.onclick = () => {
      const matchIndex = srv.server_data.findIndex(item => item.slug === episode.slug);
      watchEpisode(idx, matchIndex !== -1 ? matchIndex : 0);
    };
    serverContainer.appendChild(tab);
  });

  const epContainer = document.getElementById('episodes-container');
  epContainer.innerHTML = '';
  server.server_data.forEach((item, idx) => {
    const btn = document.createElement('button');
    const isWatched = isEpisodeWatched(detail.movie.slug, item.slug);
    
    btn.className = `episode-btn ${item.slug === episode.slug ? 'active' : ''} ${isWatched ? 'watched' : ''}`;
    btn.innerText = item.name;
    btn.onclick = () => watchEpisode(serverIndex, idx);
    epContainer.appendChild(btn);
  });

  addToHistory(detail.movie, episode);
}

function playM3u8Stream(url, fallbackEmbedUrl) {
  const video = document.getElementById('native-video-player');
  const iframe = document.getElementById('video-player-iframe');
  
  if (!video) return;

  if (hlsInstance) {
    hlsInstance.destroy();
    hlsInstance = null;
  }

  if (iframe) {
    iframe.style.display = 'none';
    iframe.src = '';
  }

  video.style.display = 'block';

  if (Hls.isSupported()) {
    hlsInstance = new Hls({
      maxBufferLength: 60,
      maxMaxBufferLength: 120,
      maxBufferSize: 60 * 1000 * 1000,
      fragLoadingMaxRetry: 6,
      manifestLoadingMaxRetry: 6,
      fragLoadingRetryDelay: 1000,
      enableWorker: true
    });
    hlsInstance.loadSource(url);
    hlsInstance.attachMedia(video);
    
    hlsInstance.on(Hls.Events.MANIFEST_PARSED, () => {
      video.play().catch(err => console.log('Playback blocked:', err));
    });

    hlsInstance.on(Hls.Events.ERROR, (event, data) => {
      if (data.fatal) {
        switch (data.type) {
          case Hls.ErrorTypes.NETWORK_ERROR:
            hlsInstance.startLoad();
            break;
          case Hls.ErrorTypes.MEDIA_ERROR:
            hlsInstance.recoverMediaError();
            break;
          default:
            console.error('Fatal HLS error, fallback to embed iframe:', data);
            fallbackToIframe(fallbackEmbedUrl || url);
            break;
        }
      }
    });

    video.onended = () => {
      playNextEpisode();
    };

  } else if (video.canPlayType('application/vnd.apple.mpegurl')) {
    video.src = url;
    video.play().catch(e => console.log(e));
    video.onended = () => {
      playNextEpisode();
    };
  } else {
    fallbackToIframe(fallbackEmbedUrl || url);
  }
}

function fallbackToIframe(embedUrl) {
  if (hlsInstance) {
    hlsInstance.destroy();
    hlsInstance = null;
  }
  const video = document.getElementById('native-video-player');
  const iframe = document.getElementById('video-player-iframe');
  if (video) {
    video.pause();
    video.style.display = 'none';
    video.src = '';
  }
  if (iframe) {
    iframe.style.display = 'block';
    iframe.src = embedUrl;
  }
}

function playNextEpisode() {
  const detail = state.selectedAnimeDetail;
  if (!detail || !detail.episodes || detail.episodes.length === 0) return;
  
  const server = detail.episodes[state.activeServerIndex];
  const nextEpIndex = state.activeEpisodeIndex + 1;
  if (nextEpIndex < server.server_data.length) {
    watchEpisode(state.activeServerIndex, nextEpIndex);
  } else {
    alert("Bạn đã xem hết tập phim cuối cùng!");
  }
}

function playInExternalPlayer() {
  const detail = state.selectedAnimeDetail;
  if (window.AndroidBridge && detail) {
    const server = detail.episodes[state.activeServerIndex];
    const episode = server.server_data[state.activeEpisodeIndex];
    const title = `${detail.movie.name} - Tập ${episode.name}`;
    if (episode.link_m3u8) {
      const video = document.getElementById('native-video-player');
      if (video) video.pause();
      window.AndroidBridge.playExternal(episode.link_m3u8, title);
    }
  }
}

function playInInternalPlayer() {
  const detail = state.selectedAnimeDetail;
  if (window.AndroidBridge && detail) {
    const server = detail.episodes[state.activeServerIndex];
    const episode = server.server_data[state.activeEpisodeIndex];
    const title = `${detail.movie.name} - Tập ${episode.name}`;
    if (episode.link_m3u8) {
      const video = document.getElementById('native-video-player');
      if (video) video.pause();
      window.AndroidBridge.playInternal(episode.link_m3u8, title);
    }
  }
}

function backToDetail() {
  if (hlsInstance) {
    hlsInstance.destroy();
    hlsInstance = null;
  }
  const iframe = document.getElementById('video-player-iframe');
  if (iframe) iframe.src = '';
  
  const video = document.getElementById('native-video-player');
  if (video) {
    video.pause();
    video.src = '';
  }
  
  switchView('detail');
}

// LocalStorage Watchlist
function toggleWatchlist(slug) {
  const detail = state.selectedAnimeDetail;
  if (!detail || !detail.movie) return;

  const movie = detail.movie;
  const idx = state.watchlist.findIndex(item => item.slug === slug);
  if (idx !== -1) {
    state.watchlist.splice(idx, 1);
  } else {
    state.watchlist.push({
      slug: movie.slug,
      name: movie.name,
      original_name: movie.origin_name || '',
      thumb_url: getFullImageUrl(movie.thumb_url),
      current_episode: movie.episode_current,
      quality: movie.quality
    });
  }

  localStorage.setItem('watchlist', JSON.stringify(state.watchlist));
  renderDetail(movie, detail.episodes);
  syncToFirestore();
}

function renderWatchlist() {
  const container = document.getElementById('watchlist-list-container');
  if (state.watchlist.length === 0) {
    container.innerHTML = `
      <div style="grid-column: 1/-1; text-align: center; padding: 4rem; color: var(--text-secondary);">
        <i class="fa-regular fa-bookmark" style="font-size: 3rem; margin-bottom: 1rem; opacity: 0.5;"></i>
        <p>Chưa có phim nào trong danh sách yêu thích của bạn.</p>
      </div>
    `;
    return;
  }
  renderAnimeGrid(container, state.watchlist);
}

// LocalStorage History
function addToHistory(movie, episode) {
  state.history = state.history.filter(item => item.slug !== movie.slug);

  state.history.unshift({
    slug: movie.slug,
    name: movie.name,
    original_name: movie.origin_name || '',
    thumb_url: getFullImageUrl(movie.thumb_url),
    current_episode: movie.episode_current,
    quality: movie.quality,
    watchedEpisode: {
      name: episode.name,
      slug: episode.slug
    },
    watchedAt: Date.now()
  });

  if (state.history.length > 20) {
    state.history.pop();
  }

  localStorage.setItem('history', JSON.stringify(state.history));
  syncToFirestore();
}

function isEpisodeWatched(animeSlug, episodeSlug) {
  const key = `watched_episodes_${animeSlug}`;
  const watchedList = JSON.parse(localStorage.getItem(key) || '[]');
  
  if (state.activeEpisodeSlug === episodeSlug && state.selectedAnimeDetail?.movie?.slug === animeSlug) {
    if (!watchedList.includes(episodeSlug)) {
      watchedList.push(episodeSlug);
      localStorage.setItem(key, JSON.stringify(watchedList));
    }
    return true;
  }
  
  return watchedList.includes(episodeSlug);
}

function renderHistory() {
  const container = document.getElementById('history-list-container');
  if (state.history.length === 0) {
    container.innerHTML = `
      <div style="grid-column: 1/-1; text-align: center; padding: 4rem; color: var(--text-secondary);">
        <i class="fa-regular fa-clock" style="font-size: 3rem; margin-bottom: 1rem; opacity: 0.5;"></i>
        <p>Bạn chưa xem bộ anime nào.</p>
      </div>
    `;
    return;
  }
  
  container.innerHTML = '';
  state.history.forEach(anime => {
    const card = document.createElement('div');
    card.className = 'anime-card';
    card.onclick = () => showDetail(anime.slug);

    card.innerHTML = `
      <div class="card-img-container">
        <img src="${anime.thumb_url}" alt="${anime.name}" onerror="this.src='https://placehold.co/300x450/121120/8b5cf6?text=AnimeNeko'">
        <div class="card-badge" style="color: var(--accent-pink); border-color: rgba(236,72,153,0.3)">Lịch sử</div>
        <div class="card-episode-badge" style="background: var(--accent-pink); box-shadow: var(--glow-pink);">Đã xem tập ${anime.watchedEpisode.name}</div>
      </div>
      <div class="card-info">
        <h4 class="card-title">${anime.name}</h4>
        <div class="card-original-title">${anime.original_name || ''}</div>
      </div>
    `;
    container.appendChild(card);
  });
}

function clearAllHistory() {
  if (confirm('Bạn có chắc chắn muốn xóa toàn bộ lịch sử xem không?')) {
    state.history = [];
    localStorage.setItem('history', JSON.stringify([]));
    renderHistory();
    syncToFirestore();
  }
}

// === Firebase Cloud Synchronization ===
let currentUser = null;

function initFirebaseSync() {
  if (window.auth) {
    window.auth.onAuthStateChanged(async (user) => {
      if (user) {
        currentUser = user;
        console.log("Đã đăng nhập Firebase với UID:", user.uid);
        await loadDataFromFirestore(user.uid);
      } else {
        currentUser = null;
        console.log("Chưa đăng nhập Firebase");
      }
    });
  } else {
    // Đợi script module của Firebase khởi tạo hoàn tất
    setTimeout(initFirebaseSync, 1000);
  }
}

async function loadDataFromFirestore(userId) {
  if (!window.db || !window.fbDoc || !window.fbGetDoc) return;
  try {
    const userDocRef = window.fbDoc(window.db, "users", userId);
    const docSnap = await window.fbGetDoc(userDocRef);
    if (docSnap.exists()) {
      const userData = docSnap.data();
      if (userData.watchlist) {
        state.watchlist = userData.watchlist;
        localStorage.setItem('watchlist', JSON.stringify(state.watchlist));
      }
      if (userData.history) {
        state.history = userData.history;
        localStorage.setItem('history', JSON.stringify(state.history));
      }
      renderWatchlist();
      renderHistory();
      console.log("Đã khôi phục dữ liệu từ Cloud Firestore.");
    }
  } catch (error) {
    console.error("Lỗi khi tải dữ liệu từ Firestore:", error);
  }
}

async function syncToFirestore() {
  if (!currentUser || !window.db || !window.fbDoc || !window.fbSetDoc) return;
  try {
    const userDocRef = window.fbDoc(window.db, "users", currentUser.uid);
    await window.fbSetDoc(userDocRef, {
      watchlist: state.watchlist,
      history: state.history,
      lastSync: Date.now()
    }, { merge: true });
    console.log("Đã đồng bộ dữ liệu thành công lên Firestore!");
  } catch (error) {
    console.error("Lỗi đồng bộ Firestore:", error);
  }
}

// Khởi chạy lắng nghe Firebase
initFirebaseSync();
