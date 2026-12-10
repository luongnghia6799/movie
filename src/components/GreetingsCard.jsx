import React from 'react';
import { Play, Heart, Clock, Film, Compass, ChevronRight } from 'lucide-react';
import { useNavigate } from 'react-router-dom';

const SunIcon = () => (
  <span className="greeting-icon-wrapper sun">
    <svg viewBox="0 0 24 24" className="svg-sun" fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round">
      <circle cx="12" cy="12" r="5" className="sun-core" fill="currentColor" />
      <g className="sun-rays">
        <line x1="12" y1="1" x2="12" y2="3" />
        <line x1="12" y1="21" x2="12" y2="23" />
        <line x1="4.22" y1="4.22" x2="5.64" y2="5.64" />
        <line x1="18.36" y1="18.36" x2="19.78" y2="19.78" />
        <line x1="1" y1="12" x2="3" y2="12" />
        <line x1="21" y1="12" x2="23" y2="12" />
        <line x1="4.22" y1="19.78" x2="5.64" y2="18.36" />
        <line x1="18.36" y1="5.64" x2="19.78" y2="4.22" />
      </g>
    </svg>
  </span>
);

const CloudSunIcon = () => (
  <span className="greeting-icon-wrapper cloud-sun">
    <svg viewBox="0 0 24 24" className="svg-cloud-sun" fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round">
      <g className="sun-behind-group">
        <path d="M12 2v2M4.93 4.93l1.41 1.41M20 12h2M19.07 4.93l-1.41 1.41" className="sun-rays-behind" />
        <circle cx="12" cy="12" r="4" className="sun-core-behind" fill="currentColor" />
      </g>
      <path className="cloud-body" d="M20 17.58A5 5 0 0 0 18 8h-1.26A8 8 0 1 0 4 16.25" fill="currentColor" />
    </svg>
  </span>
);

const MoonIcon = () => (
  <span className="greeting-icon-wrapper moon">
    <svg viewBox="0 0 24 24" className="svg-moon" fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round">
      <path className="moon-body" d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z" fill="currentColor" />
      <g className="stars-group">
        <path className="star star-1" d="M19 3v4M17 5h4" />
        <path className="star star-2" d="M7 1v2M6 2h2" />
      </g>
    </svg>
  </span>
);

const GreetingsCard = ({ watchHistory = [], watchlist = [], onResumeLast }) => {
  const navigate = useNavigate();

  // Get current hour to show time-based greeting
  const getGreetingData = () => {
    const hour = new Date().getHours();
    if (hour >= 5 && hour < 12) {
      return { text: 'Chào buổi sáng', icon: <SunIcon /> };
    }
    if (hour >= 12 && hour < 18) {
      return { text: 'Chào buổi chiều', icon: <CloudSunIcon /> };
    }
    return { text: 'Chào buổi tối', icon: <MoonIcon /> };
  };

  const greeting = getGreetingData();
  const lastMovie = watchHistory[0]; // Most recently watched movie

  return (
    <div className="greetings-card fade-in">
      <div className="greetings-left">
        <div className="greetings-header">
          <h1 className="greetings-title">
            <span className="greetings-title-text">{greeting.text}</span>
          </h1>
          <p className="greetings-subtitle">Chào mừng bạn quay trở lại với không gian giải trí của LyangMovie.</p>
        </div>

        <div className="greetings-dashboard">
          <div className="dashboard-item" onClick={() => navigate('/continue-watching')}>
            <div className="dashboard-icon-wrapper">
              <Clock className="dashboard-icon" size={20} />
            </div>
            <div className="dashboard-info">
              <span className="dashboard-value">{watchHistory.length}</span>
              <span className="dashboard-label">Đang xem dở</span>
            </div>
            <ChevronRight className="dashboard-arrow" size={16} />
          </div>

          <div className="dashboard-item" onClick={() => navigate('/watchlist')}>
            <div className="dashboard-icon-wrapper">
              <Heart className="dashboard-icon" size={20} />
            </div>
            <div className="dashboard-info">
              <span className="dashboard-value">{watchlist.length}</span>
              <span className="dashboard-label">Đã yêu thích</span>
            </div>
            <ChevronRight className="dashboard-arrow" size={16} />
          </div>
        </div>
      </div>

      <div className="greetings-right">
        {lastMovie ? (
          <div className="resume-box">
            <div className="resume-poster-wrapper">
              <img 
                src={lastMovie.posterUrl || lastMovie.thumbUrl} 
                alt={lastMovie.name}
                onError={(e) => {
                  e.target.src = 'https://placehold.co/300x450?text=No+Poster';
                }} 
              />
              <div className="resume-poster-overlay">
                <Play size={20} fill="currentColor" />
              </div>
            </div>
            <div className="resume-details">
              <div className="resume-tag">TIẾP TỤC XEM</div>
              <h3 className="resume-title">{lastMovie.name}</h3>
              <p className="resume-ep">Tập gần nhất: <span className="resume-ep-highlight">{lastMovie.lastEpisodeName}</span></p>
              <button className="btn btn-primary resume-play-btn" onClick={() => onResumeLast(lastMovie)}>
                <Play size={14} fill="currentColor" style={{ marginRight: '6px' }} />
                Xem tiếp
              </button>
            </div>
          </div>
        ) : (
          <div className="resume-box empty">
            <div className="empty-icon-wrapper">
              <Film size={28} className="empty-icon" />
            </div>
            <p className="empty-text">
              Bạn chưa xem phim nào gần đây. Hãy chọn một phim bên dưới để bắt đầu giải trí nhé!
            </p>
            <button className="btn btn-primary resume-explore-btn" onClick={() => navigate('/browse')}>
              <Compass size={16} style={{ marginRight: '6px' }} />
              Khám phá ngay
            </button>
          </div>
        )}
      </div>
    </div>
  );
};

export default GreetingsCard;

