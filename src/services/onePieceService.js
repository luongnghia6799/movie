import { fetchMovieDetails } from './api';
import { ONE_PIECE_ARCS } from '../data/onePieceArcs';

export const ONE_PIECE_SOURCE_SLUGS = {
  kkphim: 'dao-hai-tac',
  vsmov: 'dao-hai-tac',
  nguonc: 'one-piece'
};

const cachedOnePieceDetails = {};

export const ONE_PIECE_INFO = {
  id: 'dao-hai-tac',
  name: 'Đảo Hải Tặc: One Piece',
  originName: 'ONE PIECE (ワンピース)',
  bannerImg: '/images/onepiece/luffy_gear5.jpg',
  shipImg: '/images/onepiece/thousand_sunny.jpg',
  author: 'Eiichiro Oda',
  studio: 'Toei Animation',
  releaseYear: '1999 - Nay',
  rating: '9.9 / 10 (Huyền thoại Anime)',
  description: 'Gol D. Roger - Vua Hải Tặc vĩ đại trước lúc bị xử tử đã tiết lộ về kho báu lớn nhất thế giới "One Piece" được giấu ở Đại Hải Trình (Grand Line). Lời trăn trối ấy đã khai mở kỷ nguyên Đại Hải Tặc. Cậu bé Monkey D. Luffy mang ước mơ trở thành Tân Vua Hải Tặc đã giong buồm ra khơi, tập hợp những đồng đội kiệt xuất trên con tàu Thousand Sunny vượt qua muôn vàn phong ba bão táp!'
};

/**
 * Trích xuất số tập từ tên tập hoặc slug
 * @param {string} epName - Ví dụ: "Tập 1089", "1089", "Tập 01", "Full"
 * @returns {number}
 */
export function parseEpisodeNumber(epName) {
  if (!epName) return 1;
  const match = epName.match(/\d+/);
  return match ? parseInt(match[0], 10) : 1;
}

/**
 * Lấy Arc tương ứng của một tập
 * @param {number} epNum 
 */
export function getArcByEpisode(epNum) {
  for (const arc of ONE_PIECE_ARCS) {
    if (arc.id === 'all') continue;
    if (epNum >= arc.range[0] && epNum <= arc.range[1]) {
      return arc;
    }
  }
  return ONE_PIECE_ARCS[1]; // fallback Egghead
}

/**
 * Lấy chi tiết toàn bộ các tập One Piece theo Nguồn API (KKPhim, VSMOV, NguonC)
 * @param {string} source - 'kkphim' | 'vsmov' | 'nguonc'
 */
export async function getOnePieceFullDetails(source = 'kkphim') {
  const currentSource = ONE_PIECE_SOURCE_SLUGS[source] ? source : 'kkphim';
  
  if (cachedOnePieceDetails[currentSource]) {
    return cachedOnePieceDetails[currentSource];
  }

  const slug = ONE_PIECE_SOURCE_SLUGS[currentSource];

  try {
    const rawData = await fetchMovieDetails(currentSource, slug);
    if (rawData && rawData.servers && rawData.servers.length > 0) {
      cachedOnePieceDetails[currentSource] = {
        ...rawData,
        source: currentSource,
        slug: slug,
        name: rawData.name || ONE_PIECE_INFO.name,
        originName: rawData.originName || ONE_PIECE_INFO.originName,
        bannerImg: ONE_PIECE_INFO.bannerImg,
        shipImg: ONE_PIECE_INFO.shipImg,
        arcs: ONE_PIECE_ARCS,
        servers: rawData.servers
      };
      return cachedOnePieceDetails[currentSource];
    }
  } catch (err) {
    console.warn(`Failed to fetch One Piece from ${currentSource}, falling back to basic:`, err);
  }

  // Fallback if network or server error
  return {
    ...ONE_PIECE_INFO,
    source: currentSource,
    slug: slug,
    arcs: ONE_PIECE_ARCS,
    servers: [
      {
        serverName: "Vietsub (Dự phòng)",
        episodes: Array.from({ length: 1120 }, (_, i) => ({
          name: `Tập ${i + 1}`,
          slug: `tap-${i + 1}`,
          linkM3u8: `https://s2.phim1280.tv/20240310/QPdCAUah/index.m3u8`,
          linkEmbed: `https://player.phimapi.com/player/?url=https://s2.phim1280.tv/20240310/QPdCAUah/index.m3u8`
        }))
      }
    ]
  };
}
