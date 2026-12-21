import React, { useState, useEffect, useMemo } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { ArrowLeft, Calendar, Globe, Film } from 'lucide-react';
import MovieCard from '../components/MovieCard';
import { fetchActorProfileAndMovies } from '../services/api';

const Actor = () => {
  const { actorName } = useParams();
  const decodedName = decodeURIComponent(actorName || '');
  const navigate = useNavigate();

  const [loading, setLoading] = useState(true);
  const [profile, setProfile] = useState({ name: decodedName, image: null, country: '', birthday: '' });
  const [movies, setMovies] = useState([]);
  const [groupBy, setGroupBy] = useState('all'); // 'all' | 'year' | 'type'

  useEffect(() => {
    let active = true;
    const loadActor = async () => {
      try {
        setLoading(true);
        const res = await fetchActorProfileAndMovies(decodedName);
        if (active) {
          setProfile(res.profile || { name: decodedName });
          setMovies(res.movies || []);
        }
      } catch (err) {
        console.error('Error loading actor profile:', err);
        if (active) {
          setProfile({ name: decodedName });
          setMovies([]);
        }
      } finally {
        if (active) setLoading(false);
      }
    };
    if (decodedName) loadActor();
    return () => {
      active = false;
    };
  }, [decodedName]);

  const groupedSections = useMemo(() => {
    if (groupBy === 'all') {
      return [{ label: null, items: movies }];
    }

    const map = new Map();
    if (groupBy === 'year') {
      movies.forEach((m) => {
        const key = m.year ? String(m.year) : 'Khác';
        if (!map.has(key)) map.set(key, []);
        map.get(key).push(m);
      });
      return Array.from(map.entries())
        .sort((a, b) => (Number(b[0]) || 0) - (Number(a[0]) || 0))
        .map(([label, items]) => ({ label: `Năm ${label}`, items }));
    }

    // Group by type (Phim Lẻ / Phim Bộ / Hoạt Hình)
    const getTypeLabel = (m) => {
      const t = (m.type || '').toLowerCase();
      if (t === 'hoathinh') return 'Hoạt Hình / Anime';
      if (t === 'series' || t === 'tvshows') return 'Phim Bộ';
      return 'Phim Lẻ';
    };

    movies.forEach((m) => {
      const key = getTypeLabel(m);
      if (!map.has(key)) map.set(key, []);
      map.get(key).push(m);
    });

    return Array.from(map.entries()).map(([label, items]) => ({ label, items }));
  }, [movies, groupBy]);

  const initials = decodedName
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((w) => w[0]?.toUpperCase())
    .join('');

  return (
    <div className="page-wrapper fade-in">
      <button
        type="button"
        className="actor-back-btn"
        onClick={() => navigate(-1)}
      >
        <ArrowLeft size={15} />
        <span>Quay lại</span>
      </button>

      {/* Editorial Actor Header */}
      <header className="actor-profile-header">
        <div className="actor-avatar-frame">
          {profile.image ? (
            <img
              src={profile.image}
              alt={decodedName}
              className="actor-avatar-img"
              onError={(e) => {
                e.target.style.display = 'none';
              }}
            />
          ) : (
            <span className="actor-avatar-initials">{initials || 'DV'}</span>
          )}
        </div>

        <div className="actor-header-info">
          <span className="page-eyebrow">Hồ sơ diễn viên</span>
          <h1 className="page-title">{profile.name || decodedName}</h1>

          <div className="actor-meta-row">
            {profile.country && (
              <span className="actor-meta-item">
                <Globe size={13} />
                {profile.country}
              </span>
            )}
            {profile.birthday && (
              <span className="actor-meta-item">
                <Calendar size={13} />
                {profile.birthday}
              </span>
            )}
            {!loading && (
              <span className="actor-meta-item highlight">
                <Film size={13} />
                {movies.length} tác phẩm trên LyangMovie
              </span>
            )}
          </div>
        </div>

        {/* Group By Controls */}
        {!loading && movies.length > 0 && (
          <div className="actor-group-controls" role="group" aria-label="Nhóm phim theo">
            <span className="filter-label">NHÓM THEO</span>
            <div className="source-segmented-control">
              <button
                type="button"
                className={`source-seg-btn ${groupBy === 'all' ? 'active' : ''}`}
                onClick={() => setGroupBy('all')}
              >
                Tất cả
              </button>
              <button
                type="button"
                className={`source-seg-btn ${groupBy === 'year' ? 'active' : ''}`}
                onClick={() => setGroupBy('year')}
              >
                Theo năm
              </button>
              <button
                type="button"
                className={`source-seg-btn ${groupBy === 'type' ? 'active' : ''}`}
                onClick={() => setGroupBy('type')}
              >
                Theo loại
              </button>
            </div>
          </div>
        )}
      </header>

      {loading ? (
        <div className="loading-screen" style={{ minHeight: '42vh' }}>
          <div className="spinner" />
          <p>Đang tổng hợp các tác phẩm của {decodedName}...</p>
        </div>
      ) : movies.length === 0 ? (
        <div className="empty-state-editorial">
          <h3>Chưa tìm thấy phim khả dụng</h3>
          <p>
            Kho phim hiện chưa có tác phẩm nào khớp với diễn viên <strong>{decodedName}</strong>. Bạn có thể thử tìm kiếm trực tiếp theo tên phim.
          </p>
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => navigate(`/search?q=${encodeURIComponent(decodedName)}`)}
          >
            Tìm &ldquo;{decodedName}&rdquo; theo tên phim
          </button>
        </div>
      ) : (
        <div className="actor-groups-stack">
          {groupedSections.map((section, idx) => (
            <section key={section.label || idx} className="actor-group-section">
              {section.label && (
                <div className="actor-group-heading">
                  <h2>{section.label}</h2>
                  <span className="episode-count-pill">{section.items.length} phim</span>
                </div>
              )}

              <div className="grid-container">
                {section.items.map((movie) => (
                  <MovieCard
                    key={`${movie.source || 'kkphim'}-${movie.slug}`}
                    movie={movie}
                    onClick={() => navigate(`/movie/kkphim/${movie.slug}`)}
                  />
                ))}
              </div>
            </section>
          ))}
        </div>
      )}
    </div>
  );
};

export default Actor;
