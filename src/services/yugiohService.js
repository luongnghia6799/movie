import { fetchMovieDetails } from './api';
import { YUGIOH_SAGAS, YUGIOH_INFO } from '../data/yugiohEpisodes';

let cachedYugiohDetail = null;

/**
 * Lấy chi tiết toàn bộ 224 tập Yu-Gi-Oh! (Lồng tiếng HTV2 & Vietsub)
 * Dùng nguồn KKPhim (phim1280 CDN) có sẵn m3u8 HLS trực tiếp và Embed player siêu ổn định
 */
export async function getYugiohFullDetails() {
  if (cachedYugiohDetail) {
    return cachedYugiohDetail;
  }

  try {
    const rawData = await fetchMovieDetails('kkphim', 'vua-tro-choi-2000');
    if (rawData && rawData.servers && rawData.servers.length > 0) {
      // Ưu tiên server Lồng Tiếng lên đầu (chứa trọn bộ 224 tập HTV2)
      const sortedServers = [...rawData.servers].sort((a, b) => {
        if (a.serverName.toLowerCase().includes('lồng')) return -1;
        if (b.serverName.toLowerCase().includes('lồng')) return 1;
        return 0;
      });

      cachedYugiohDetail = {
        ...rawData,
        name: "Vua Trò Chơi: Yu-Gi-Oh! Duel Monsters",
        originName: "Yu-Gi-Oh! Duel Monsters (HTV2 Lồng Tiếng)",
        sagas: YUGIOH_SAGAS,
        servers: sortedServers,
        totalEpisodes: 224
      };
      return cachedYugiohDetail;
    }
  } catch (err) {
    console.warn("Failed to fetch Yugioh from API, using fallback:", err);
  }

  return {
    ...YUGIOH_INFO,
    sagas: YUGIOH_SAGAS,
    servers: [
      {
        serverName: "Lồng Tiếng (HTV2)",
        episodes: Array.from({ length: 224 }, (_, i) => ({
          name: `Tập ${String(i + 1).padStart(2, '0')}`,
          slug: `tap-${String(i + 1).padStart(2, '0')}`,
          linkM3u8: `https://s5.phim1280.tv/20241123/ep${i+1}/index.m3u8`,
          linkEmbed: `https://player.phimapi.com/player/?url=https://s5.phim1280.tv/20241123/ep${i+1}/index.m3u8`
        }))
      }
    ]
  };
}

/**
 * Lấy saga tương ứng của một tập (1 -> 224)
 * @param {number} epNum 
 */
export function getSagaByEpisode(epNum) {
  const num = parseInt(epNum, 10);
  return YUGIOH_SAGAS.find(s => num >= s.start && num <= s.end) || YUGIOH_SAGAS[0];
}
