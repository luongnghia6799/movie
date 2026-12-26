import React, { useState } from 'react';
import {
  QrCode,
  Copy,
  Check,
  X,
  Cloud,
  Info,
  User,
  LogOut,
  Key,
  Mail,
  ShieldCheck,
  Link2
} from 'lucide-react';
import {
  isFirebaseValid,
  mergeLocalDataToFirebase,
  loginWithEmail,
  registerWithEmail,
  logout
} from '../services/firebase';

const SyncModal = ({ watchlist = [], watchHistory = [], syncCode, setSyncCode, currentUser, onClose }) => {
  const [copiedLink, setCopiedLink] = useState(false);
  const [copiedCode, setCopiedCode] = useState(false);
  const [pasteData, setPasteData] = useState('');
  const [importStatus, setImportStatus] = useState('');

  // Tabs: 'code' (QR / Sync Code) or 'auth' (Login / Register)
  const [activeTab, setActiveTab] = useState('code');
  const [authMode, setAuthMode] = useState('login'); // 'login' or 'register'
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [authLoading, setAuthLoading] = useState(false);
  const [authError, setAuthError] = useState('');

  const generateSyncLink = () => {
    if (isFirebaseValid && syncCode) {
      return `${window.location.origin}?sync=${syncCode}`;
    }

    try {
      const data = {
        watchlist,
        watchHistory: watchHistory.map((h) => ({
          id: h.id,
          name: h.name,
          slug: h.slug,
          posterUrl: h.posterUrl,
          thumbUrl: h.thumbUrl,
          year: h.year,
          quality: h.quality,
          lang: h.lang,
          source: h.source,
          serverName: h.serverName,
          lastEpisodeName: h.lastEpisodeName,
          lastEpisodeSlug: h.lastEpisodeSlug
        }))
      };

      const jsonStr = JSON.stringify(data);
      const base64 = btoa(
        encodeURIComponent(jsonStr).replace(/%([0-9A-F]{2})/g, function (match, p1) {
          return String.fromCharCode('0x' + p1);
        })
      );

      return `${window.location.origin}?sync=${base64}`;
    } catch (err) {
      console.error(err);
      return '';
    }
  };

  const syncUrl = generateSyncLink();
  const qrCodeApiUrl = `https://api.qrserver.com/v1/create-qr-code/?size=160x160&data=${encodeURIComponent(syncUrl)}&color=171411&bgcolor=ffffff`;

  const handleCopyLink = () => {
    navigator.clipboard.writeText(syncUrl);
    setCopiedLink(true);
    setTimeout(() => setCopiedLink(false), 1800);
  };

  const handleCopyCode = () => {
    if (!syncCode) return;
    navigator.clipboard.writeText(syncCode);
    setCopiedCode(true);
    setTimeout(() => setCopiedCode(false), 1800);
  };

  const handleImport = async (e) => {
    e.preventDefault();
    if (!pasteData.trim()) return;

    const inputData = pasteData.trim();

    if (
      inputData.startsWith('LY-') ||
      inputData.includes('?sync=LY-') ||
      (isFirebaseValid && inputData.length === 28)
    ) {
      let code = inputData;
      if (inputData.includes('?sync=')) {
        code = inputData.split('?sync=')[1];
      }

      if (isFirebaseValid) {
        setImportStatus('loading');
        const cloudData = await mergeLocalDataToFirebase(code, watchlist, watchHistory);
        if (cloudData) {
          localStorage.setItem('syncCode', code);
          localStorage.setItem('watchlist', JSON.stringify(cloudData.watchlist));
          localStorage.setItem('watchHistory', JSON.stringify(cloudData.watchHistory));
          setSyncCode(code);
          setImportStatus('success');
          setTimeout(() => {
            window.location.reload();
          }, 900);
        } else {
          setImportStatus('error');
        }
      } else {
        alert('Không thể đồng bộ qua Cloud do Firebase chưa được cấu hình.');
        setImportStatus('error');
      }
      return;
    }

    try {
      let base64String = inputData;
      if (base64String.includes('?sync=')) {
        base64String = base64String.split('?sync=')[1];
      }

      const decodedStr = decodeURIComponent(
        atob(base64String)
          .split('')
          .map(function (c) {
            return '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2);
          })
          .join('')
      );

      const parsed = JSON.parse(decodedStr);
      if (parsed.watchlist || parsed.watchHistory) {
        if (parsed.watchlist) {
          const currentWatchlist = JSON.parse(localStorage.getItem('watchlist') || '[]');
          const merged = [...parsed.watchlist];
          currentWatchlist.forEach((item) => {
            if (!merged.some((m) => m.slug === item.slug && m.source === item.source)) {
              merged.push(item);
            }
          });
          localStorage.setItem('watchlist', JSON.stringify(merged));
        }

        if (parsed.watchHistory) {
          const currentHistory = JSON.parse(localStorage.getItem('watchHistory') || '[]');
          const merged = [...parsed.watchHistory];
          currentHistory.forEach((item) => {
            if (!merged.some((m) => m.slug === item.slug && m.source === item.source)) {
              merged.push(item);
            }
          });
          localStorage.setItem('watchHistory', JSON.stringify(merged.slice(0, 20)));
        }

        setImportStatus('success');
        setTimeout(() => {
          window.location.reload();
        }, 1500);
      } else {
        setImportStatus('error');
      }
    } catch (err) {
      console.error(err);
      setImportStatus('error');
    }
  };

  const handleAuthSubmit = async (e) => {
    e.preventDefault();
    if (!email.trim() || !password.trim()) return;

    setAuthLoading(true);
    setAuthError('');

    try {
      if (authMode === 'login') {
        await loginWithEmail(email, password);
      } else {
        await registerWithEmail(email, password);
      }
      setEmail('');
      setPassword('');
      setImportStatus('success');
      setTimeout(() => {
        setImportStatus('');
        setActiveTab('code');
      }, 1400);
    } catch (err) {
      console.error(err);
      if (err.code === 'auth/email-already-in-use') {
        setAuthError('Email này đã được sử dụng.');
      } else if (err.code === 'auth/wrong-password' || err.code === 'auth/user-not-found') {
        setAuthError('Email hoặc mật khẩu không chính xác.');
      } else if (err.code === 'auth/weak-password') {
        setAuthError('Mật khẩu quá yếu (tối thiểu 6 ký tự).');
      } else if (err.code === 'auth/invalid-email') {
        setAuthError('Địa chỉ email không đúng định dạng.');
      } else {
        setAuthError('Đã có lỗi xảy ra. Vui lòng thử lại.');
      }
    } finally {
      setAuthLoading(false);
    }
  };

  const handleLogout = async () => {
    if (window.confirm('Bạn có chắc chắn muốn đăng xuất tài khoản?')) {
      try {
        await logout();
        localStorage.removeItem('syncCode');
        window.location.reload();
      } catch (err) {
        console.error('Logout failed:', err);
      }
    }
  };

  const userInitial = currentUser?.email ? currentUser.email.charAt(0).toUpperCase() : 'U';

  return (
    <div className="modal-overlay" onClick={onClose}>
      <div
        className="modal-content sync-modal-luxury"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Compact Header */}
        <div className="sync-luxury-head">
          <div className="sync-luxury-head-left">
            <div className="sync-luxury-icon-badge">
              {isFirebaseValid ? <Cloud size={18} /> : <QrCode size={18} />}
            </div>
            <div>
              <h2 className="sync-luxury-title">Đồng bộ thiết bị</h2>
              <p className="sync-luxury-sub">
                {isFirebaseValid
                  ? 'Đồng bộ thời gian thực tiến trình xem & yêu thích'
                  : 'Chuyển nhanh danh sách xem sang thiết bị khác'}
              </p>
            </div>
          </div>

          <button
            type="button"
            className="sync-luxury-close"
            onClick={onClose}
            aria-label="Đóng"
          >
            <X size={17} />
          </button>
        </div>

        {/* Sleek Segmented Switcher */}
        {isFirebaseValid && (
          <div className="sync-luxury-tabs" role="tablist">
            <button
              type="button"
              role="tab"
              aria-selected={activeTab === 'code'}
              onClick={() => setActiveTab('code')}
              className={`sync-luxury-tab ${activeTab === 'code' ? 'active' : ''}`}
            >
              <QrCode size={14} />
              <span>Mã & QR</span>
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={activeTab === 'auth'}
              onClick={() => setActiveTab('auth')}
              className={`sync-luxury-tab ${activeTab === 'auth' ? 'active' : ''}`}
            >
              <User size={14} />
              <span>{currentUser ? 'Tài khoản' : 'Đăng nhập'}</span>
            </button>
          </div>
        )}

        {/* Tab 1: Compact Bento QR + Code + Link */}
        {activeTab === 'code' ? (
          <div className="sync-luxury-body">
            <div className="sync-bento-grid">
              {/* Left: Framed QR Tile */}
              <div className="sync-qr-tile">
                <div className="sync-qr-frame">
                  <img
                    src={qrCodeApiUrl}
                    alt="Sync QR Code"
                    onError={(e) => {
                      e.target.style.display = 'none';
                    }}
                  />
                </div>
                <span className="sync-qr-caption">Quét bằng điện thoại / iPad</span>
              </div>

              {/* Right: Status + Code + Link */}
              <div className="sync-info-col">
                {isFirebaseValid ? (
                  <div className="sync-code-box">
                    <div className="sync-live-pill">
                      <span className="sync-live-dot" />
                      <span>Cloud Sync {currentUser ? '· Đã liên kết' : '· Hoạt động'}</span>
                    </div>
                    <div className="sync-code-row">
                      <div className="sync-code-meta">
                        <span className="sync-field-label">MÃ ĐỒNG BỘ</span>
                        <span className="sync-code-value">
                          {currentUser ? `${syncCode.substring(0, 10)}···` : syncCode}
                        </span>
                      </div>
                      {!currentUser && (
                        <button
                          type="button"
                          onClick={handleCopyCode}
                          className="sync-icon-copy-btn"
                          title="Sao chép mã"
                        >
                          {copiedCode ? <Check size={14} /> : <Copy size={14} />}
                        </button>
                      )}
                    </div>
                  </div>
                ) : (
                  <div className="sync-offline-note">
                    <Info size={14} />
                    <span>Chế độ Local Sync (ngoại tuyến)</span>
                  </div>
                )}

                <div className="sync-link-box">
                  <span className="sync-field-label">
                    <Link2 size={11} /> LIÊN KẾT NHANH
                  </span>
                  <div className="sync-inline-group">
                    <input
                      type="text"
                      value={syncUrl}
                      readOnly
                      className="sync-luxury-input mono"
                    />
                    <button
                      type="button"
                      onClick={handleCopyLink}
                      className="sync-primary-compact-btn"
                      title="Sao chép liên kết"
                    >
                      {copiedLink ? <Check size={14} /> : <Copy size={14} />}
                    </button>
                  </div>
                </div>
              </div>
            </div>

            {/* Compact 1-Line Import Footer */}
            <form onSubmit={handleImport} className="sync-import-bar">
              <span className="sync-field-label">NHẬP MÃ TỪ THIẾT BỊ KHÁC</span>
              <div className="sync-inline-group">
                <input
                  type="text"
                  placeholder={isFirebaseValid ? 'Dán mã LY-XXXXX hoặc link...' : 'Dán link đồng bộ...'}
                  value={pasteData}
                  onChange={(e) => {
                    setPasteData(e.target.value);
                    setImportStatus('');
                  }}
                  disabled={importStatus === 'loading'}
                  className="sync-luxury-input"
                />
                <button
                  type="submit"
                  className="sync-secondary-compact-btn"
                  disabled={importStatus === 'loading'}
                >
                  {importStatus === 'loading' ? '...' : 'Kết nối'}
                </button>
              </div>
              {importStatus === 'success' && (
                <p className="sync-feedback ok">✓ Đồng bộ thành công! Đang cập nhật...</p>
              )}
              {importStatus === 'error' && (
                <p className="sync-feedback err">✗ Mã hoặc liên kết không hợp lệ.</p>
              )}
            </form>
          </div>
        ) : (
          /* Tab 2: Account Profile / Auth */
          <div className="sync-luxury-body">
            {currentUser ? (
              <div className="sync-account-card">
                <div className="sync-account-top">
                  <div className="sync-avatar-monogram">{userInitial}</div>
                  <div className="sync-account-identity">
                    <span className="sync-field-label">TÀI KHOẢN ĐÃ LIÊN KẾT</span>
                    <div className="sync-account-email">{currentUser.email}</div>
                    <div className="sync-verified-line">
                      <ShieldCheck size={13} />
                      <span>Bảo vệ & đồng bộ tự động trên Cloud</span>
                    </div>
                  </div>
                </div>

                <div className="sync-account-stats">
                  <div className="sync-stat-chip">
                    <strong>{watchHistory.length}</strong>
                    <span>Đang xem</span>
                  </div>
                  <div className="sync-stat-chip">
                    <strong>{watchlist.length}</strong>
                    <span>Yêu thích</span>
                  </div>
                </div>

                <button
                  type="button"
                  onClick={handleLogout}
                  className="sync-logout-btn"
                >
                  <LogOut size={15} />
                  <span>Đăng xuất tài khoản</span>
                </button>
              </div>
            ) : (
              <form onSubmit={handleAuthSubmit} className="sync-auth-form">
                <div className="sync-auth-field">
                  <label className="sync-field-label">EMAIL</label>
                  <div className="sync-input-icon-wrap">
                    <Mail size={15} className="sync-input-icon" />
                    <input
                      type="email"
                      required
                      placeholder="ten_cua_ban@gmail.com"
                      value={email}
                      onChange={(e) => setEmail(e.target.value)}
                      className="sync-luxury-input with-icon"
                    />
                  </div>
                </div>

                <div className="sync-auth-field">
                  <label className="sync-field-label">MẬT KHẨU</label>
                  <div className="sync-input-icon-wrap">
                    <Key size={15} className="sync-input-icon" />
                    <input
                      type="password"
                      required
                      placeholder="••••••••"
                      value={password}
                      onChange={(e) => setPassword(e.target.value)}
                      className="sync-luxury-input with-icon"
                    />
                  </div>
                </div>

                {authError && <p className="sync-feedback err">✗ {authError}</p>}
                {importStatus === 'success' && (
                  <p className="sync-feedback ok">✓ Đăng nhập thành công! Đang đồng bộ...</p>
                )}

                <button
                  type="submit"
                  className="btn btn-primary"
                  disabled={authLoading}
                  style={{ width: '100%' }}
                >
                  {authLoading
                    ? 'Đang xử lý...'
                    : authMode === 'login'
                      ? 'Đăng nhập Cloud Sync'
                      : 'Tạo tài khoản Cloud'}
                </button>

                <button
                  type="button"
                  className="sync-auth-switch"
                  onClick={() => {
                    setAuthMode(authMode === 'login' ? 'register' : 'login');
                    setAuthError('');
                  }}
                >
                  {authMode === 'login'
                    ? 'Chưa có tài khoản? Đăng ký ngay'
                    : 'Đã có tài khoản? Đăng nhập'}
                </button>
              </form>
            )}
          </div>
        )}
      </div>
    </div>
  );
};

export default SyncModal;
