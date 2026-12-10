import React, { useState } from 'react';
import { QrCode, Copy, Check, X, Cloud, Info, User, LogOut, Key, Mail } from 'lucide-react';
import { 
  isFirebaseValid, 
  mergeLocalDataToFirebase,
  loginWithEmail,
  registerWithEmail,
  logout
} from '../services/firebase';

const SyncModal = ({ watchlist, watchHistory, syncCode, setSyncCode, currentUser, onClose }) => {
  const [copied, setCopied] = useState(false);
  const [pasteData, setPasteData] = useState('');
  const [importStatus, setImportStatus] = useState('');

  // Tabs: 'code' (QR / Sync Code) or 'auth' (Login / Register)
  const [activeTab, setActiveTab] = useState('code');
  const [authMode, setAuthMode] = useState('login'); // 'login' or 'register'
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [authLoading, setAuthLoading] = useState(false);
  const [authError, setAuthError] = useState('');

  // Encode watchlist and watch history to Base64 (legacy fallback) or return Sync Code link
  const generateSyncLink = () => {
    if (isFirebaseValid && syncCode) {
      return `${window.location.origin}?sync=${syncCode}`;
    }

    try {
      const data = {
        watchlist,
        watchHistory: watchHistory.map(h => ({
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
      const base64 = btoa(encodeURIComponent(jsonStr).replace(/%([0-9A-F]{2})/g, function(match, p1) {
        return String.fromCharCode('0x' + p1);
      }));
      
      return `${window.location.origin}?sync=${base64}`;
    } catch (err) {
      console.error(err);
      return '';
    }
  };

  const syncUrl = generateSyncLink();
  const qrCodeApiUrl = `https://api.qrserver.com/v1/create-qr-code/?size=180x180&data=${encodeURIComponent(syncUrl)}&color=050b08&bgcolor=ffffff`;

  const handleCopy = () => {
    navigator.clipboard.writeText(syncUrl);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  };

  const handleImport = async (e) => {
    e.preventDefault();
    if (!pasteData.trim()) return;

    const inputData = pasteData.trim();

    // Support Firebase Sync Code input
    if (inputData.startsWith('LY-') || inputData.includes('?sync=LY-') || (isFirebaseValid && inputData.length === 28)) {
      let code = inputData;
      if (inputData.includes('?sync=')) {
        code = inputData.split('?sync=')[1];
      }

      if (isFirebaseValid) {
        setImportStatus('loading');
        const merged = await mergeLocalDataToFirebase(code, watchlist, watchHistory);
        if (merged) {
          localStorage.setItem('syncCode', code);
          setSyncCode(code);
          setImportStatus('success');
          setTimeout(() => {
            window.location.reload();
          }, 1500);
        } else {
          setImportStatus('error');
        }
      } else {
        alert("Không thể đồng bộ qua Cloud do Firebase chưa được cấu hình.");
        setImportStatus('error');
      }
      return;
    }

    // Legacy Base64 manual import
    try {
      let base64String = inputData;
      if (base64String.includes('?sync=')) {
        base64String = base64String.split('?sync=')[1];
      }

      const decodedStr = decodeURIComponent(atob(base64String).split('').map(function(c) {
        return '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2);
      }).join(''));

      const parsed = JSON.parse(decodedStr);
      if (parsed.watchlist || parsed.watchHistory) {
        if (parsed.watchlist) {
          const currentWatchlist = JSON.parse(localStorage.getItem('watchlist') || '[]');
          const merged = [...parsed.watchlist];
          currentWatchlist.forEach(item => {
            if (!merged.some(m => m.slug === item.slug && m.source === item.source)) {
              merged.push(item);
            }
          });
          localStorage.setItem('watchlist', JSON.stringify(merged));
        }

        if (parsed.watchHistory) {
          const currentHistory = JSON.parse(localStorage.getItem('watchHistory') || '[]');
          const merged = [...parsed.watchHistory];
          currentHistory.forEach(item => {
            if (!merged.some(m => m.slug === item.slug && m.source === item.source)) {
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
      }, 1500);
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
    if (window.confirm("Bạn có chắc chắn muốn đăng xuất tài khoản?")) {
      try {
        await logout();
        localStorage.removeItem('syncCode');
        window.location.reload();
      } catch (err) {
        console.error("Logout failed:", err);
      }
    }
  };

  return (
    <div className="modal-overlay" style={{ alignItems: 'center' }}>
      <div className="modal-content" style={{ maxWidth: '500px', padding: '2rem' }}>
        <button className="modal-close" onClick={onClose}>
          <X size={20} />
        </button>

        <div style={{ textAlign: 'center', marginBottom: '1.2rem' }}>
          <h2 style={{ fontSize: '1.6rem', fontWeight: '800', background: 'var(--brand-gradient)', WebkitBackgroundClip: 'text', WebkitTextFillColor: 'transparent', display: 'inline-flex', alignItems: 'center', gap: '0.6rem', justifyContent: 'center' }}>
            {isFirebaseValid ? <Cloud size={24} style={{ color: 'var(--brand-green)' }} /> : <QrCode size={24} style={{ color: 'var(--brand-green)' }} />}
            ĐỒNG BỘ THIẾT BỊ
          </h2>
          <p style={{ color: 'var(--text-muted)', fontSize: '0.9rem', marginTop: '0.4rem' }}>
            {isFirebaseValid 
              ? 'Tự động đồng bộ thời gian thực tiến trình xem và yêu thích qua Cloud.'
              : 'Đồng bộ hóa danh sách yêu thích và tiến trình xem tiếp sang thiết bị khác của bạn.'}
          </p>
        </div>

        {/* Tab Selection */}
        {isFirebaseValid && (
          <div style={{ display: 'flex', background: 'rgba(255,255,255,0.03)', border: '1px solid var(--glass-border)', borderRadius: '8px', padding: '4px', marginBottom: '1.2rem' }}>
            <button 
              onClick={() => setActiveTab('code')}
              style={{ flex: 1, padding: '0.6rem', borderRadius: '6px', background: activeTab === 'code' ? 'var(--brand-green)' : 'transparent', color: activeTab === 'code' ? '#000' : 'var(--text-muted)', border: 'none', fontSize: '0.85rem', fontWeight: 'bold', cursor: 'pointer', display: 'flex', alignItems: 'center', justifyContent: 'center', gap: '6px', transition: 'all 0.2s' }}
            >
              <QrCode size={16} /> Mã đồng bộ & QR
            </button>
            <button 
              onClick={() => setActiveTab('auth')}
              style={{ flex: 1, padding: '0.6rem', borderRadius: '6px', background: activeTab === 'auth' ? 'var(--brand-green)' : 'transparent', color: activeTab === 'auth' ? '#000' : 'var(--text-muted)', border: 'none', fontSize: '0.85rem', fontWeight: 'bold', cursor: 'pointer', display: 'flex', alignItems: 'center', justifyContent: 'center', gap: '6px', transition: 'all 0.2s' }}
            >
              <User size={16} /> {currentUser ? 'Tài khoản' : 'Đăng nhập / Đăng ký'}
            </button>
          </div>
        )}

        <div style={{ display: 'flex', flexDirection: 'column', gap: '1.2rem' }}>
          
          {activeTab === 'code' ? (
            <>
              {/* Firebase Active Mode Status */}
              {isFirebaseValid ? (
                <div style={{ background: 'rgba(0, 240, 118, 0.05)', border: '1px solid rgba(0, 240, 118, 0.15)', borderRadius: '12px', padding: '1rem', display: 'flex', flexDirection: 'column', gap: '0.5rem' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <span style={{ fontSize: '0.78rem', fontWeight: 'bold', color: 'var(--brand-green)', display: 'flex', alignItems: 'center', gap: '4px' }}>
                      ● Cloud Sync Đang Hoạt Động {currentUser && '(Đã liên kết account)'}
                    </span>
                  </div>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginTop: '4px' }}>
                    <div>
                      <span style={{ fontSize: '0.7rem', color: 'var(--text-muted)', display: 'block' }}>MÃ ĐỒNG BỘ CỦA BẠN</span>
                      <span style={{ fontSize: '1.15rem', fontWeight: '800', letterSpacing: '1px', color: 'var(--text-main)' }}>
                        {currentUser ? `${syncCode.substring(0, 10)}... (Đã khoá)` : syncCode}
                      </span>
                    </div>
                    {!currentUser && (
                      <button 
                        onClick={() => {
                          navigator.clipboard.writeText(syncCode);
                          alert('Đã sao chép mã đồng bộ!');
                        }}
                        className="btn btn-secondary" 
                        style={{ padding: '0.4rem 0.8rem', fontSize: '0.75rem', borderRadius: '6px' }}
                      >
                        Sao chép mã
                      </button>
                    )}
                  </div>
                </div>
              ) : (
                <div style={{ background: 'rgba(255,165,0,0.05)', border: '1px solid rgba(255,165,0,0.15)', borderRadius: '12px', padding: '0.8rem 1rem', display: 'flex', gap: '0.5rem', alignItems: 'flex-start' }}>
                  <Info size={16} style={{ color: 'orange', flexShrink: 0, marginTop: '2px' }} />
                  <p style={{ fontSize: '0.75rem', color: 'var(--text-muted)', margin: 0 }}>
                    Bạn đang chạy chế độ <strong>Local Sync (Ngoại tuyến)</strong>. Để đồng bộ tự động, vui lòng thêm config Firebase vào file <code>.env</code>.
                  </p>
                </div>
              )}

              {/* QR Code Section */}
              <div style={{ background: 'var(--bg-card)', border: '1px solid var(--border-color)', borderRadius: '12px', padding: '1rem', display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '0.8rem' }}>
                <span style={{ fontSize: '0.78rem', fontWeight: '700', color: 'var(--brand-green)', textTransform: 'uppercase', letterSpacing: '0.5px' }}>
                  Quét mã QR từ điện thoại
                </span>
                <div style={{ background: '#ffffff', padding: '10px', borderRadius: '8px', border: '1px solid rgba(0, 240, 118, 0.25)', display: 'flex', alignItems: 'center', justifyContent: 'center', width: '160px', height: '160px', boxShadow: '0 4px 15px rgba(0, 240, 118, 0.15)' }}>
                  <img 
                    src={qrCodeApiUrl} 
                    alt="Sync QR Code" 
                    style={{ width: '140px', height: '140px', borderRadius: '4px' }}
                    onError={(e) => {
                      e.target.style.display = 'none';
                    }}
                  />
                </div>
                <p style={{ fontSize: '0.73rem', color: 'var(--text-muted)', textAlign: 'center', margin: 0 }}>
                  Quét mã này để tự động mở website trên thiết bị khác và đồng bộ liên kết ngay lập tức.
                </p>
              </div>

              {/* Copy Link Section */}
              <div style={{ display: 'flex', flexDirection: 'column', gap: '0.4rem' }}>
                <span style={{ fontSize: '0.78rem', fontWeight: '700', color: 'var(--text-muted)', textTransform: 'uppercase' }}>
                  Hoặc gửi liên kết đồng bộ
                </span>
                <div style={{ display: 'flex', gap: '0.5rem' }}>
                  <input 
                    type="text" 
                    value={syncUrl} 
                    readOnly 
                    style={{ flexGrow: '1', background: 'rgba(255, 255, 255, 0.03)', border: '1px solid var(--glass-border)', color: 'var(--text-muted)', padding: '0.6rem 1rem', borderRadius: '6px', fontSize: '0.8rem', outline: 'none' }}
                  />
                  <button 
                    onClick={handleCopy} 
                    className="btn btn-primary" 
                    style={{ padding: '0.6rem 1.2rem', borderRadius: '6px', flexShrink: '0' }}
                  >
                    {copied ? <Check size={16} /> : <Copy size={16} />}
                  </button>
                </div>
              </div>

              {/* Import Code Section */}
              <form onSubmit={handleImport} style={{ display: 'flex', flexDirection: 'column', gap: '0.4rem', borderTop: '1px solid var(--border-color)', paddingTop: '1rem' }}>
                <span style={{ fontSize: '0.78rem', fontWeight: '700', color: 'var(--text-muted)', textTransform: 'uppercase' }}>
                  Nhập mã đồng bộ từ thiết bị khác
                </span>
                <div style={{ display: 'flex', gap: '0.5rem' }}>
                  <input 
                    type="text" 
                    placeholder={isFirebaseValid ? "Dán mã đồng bộ (LY-XXXXX) hoặc link..." : "Dán link đồng bộ Base64 vào đây..."} 
                    value={pasteData}
                    onChange={(e) => {
                      setPasteData(e.target.value);
                      setImportStatus('');
                    }}
                    disabled={importStatus === 'loading'}
                    style={{ flexGrow: '1', background: 'rgba(255, 255, 255, 0.03)', border: '1px solid var(--glass-border)', color: 'var(--text-main)', padding: '0.6rem 1rem', borderRadius: '6px', fontSize: '0.8rem', outline: 'none' }}
                  />
                  <button 
                    type="submit" 
                    className="btn btn-secondary" 
                    disabled={importStatus === 'loading'}
                    style={{ padding: '0.6rem 1.2rem', borderRadius: '6px', flexShrink: '0', minWidth: '85px' }}
                  >
                    {importStatus === 'loading' ? 'Đang xử lý...' : 'Đồng bộ'}
                  </button>
                </div>
                {importStatus === 'success' && (
                  <p style={{ color: 'var(--brand-green)', fontSize: '0.8rem', fontWeight: '700', textAlign: 'center', marginTop: '0.4rem' }}>
                    ✓ Đồng bộ thành công! Đang tải lại trang...
                  </p>
                )}
                {importStatus === 'error' && (
                  <p style={{ color: '#ef4444', fontSize: '0.8rem', fontWeight: '700', textAlign: 'center', marginTop: '0.4rem' }}>
                    ✗ Mã đồng bộ hoặc liên kết không hợp lệ. Vui lòng thử lại.
                  </p>
                )}
              </form>
            </>
          ) : (
            /* Auth Tab Panel */
            <div style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
              {currentUser ? (
                <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '1.2rem', padding: '1.5rem', background: 'rgba(255,255,255,0.02)', border: '1px solid var(--glass-border)', borderRadius: '12px' }}>
                  <div style={{ width: '50px', height: '50px', borderRadius: '50%', background: 'rgba(0, 240, 118, 0.1)', display: 'flex', alignItems: 'center', justifyContent: 'center', color: 'var(--brand-green)' }}>
                    <User size={24} />
                  </div>
                  <div style={{ textAlign: 'center' }}>
                    <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>ĐANG ĐĂNG NHẬP VỚI</div>
                    <div style={{ fontSize: '1.05rem', fontWeight: 'bold', color: 'var(--text-main)', marginTop: '0.2rem' }}>{currentUser.email}</div>
                  </div>
                  <p style={{ fontSize: '0.78rem', color: 'var(--brand-green)', textAlign: 'center', margin: 0 }}>
                    ✓ Dữ liệu tiến trình của bạn đã được liên kết và bảo vệ an toàn trên Cloud.
                  </p>
                  <button 
                    onClick={handleLogout}
                    className="btn btn-secondary" 
                    style={{ padding: '0.6rem 1.5rem', borderRadius: '6px', display: 'flex', alignItems: 'center', gap: '8px', background: 'rgba(239, 68, 68, 0.1)', color: '#ef4444', border: '1px solid rgba(239, 68, 68, 0.2)', width: '100%', justifyContent: 'center', fontWeight: 'bold' }}
                  >
                    <LogOut size={16} /> Đăng xuất tài khoản
                  </button>
                </div>
              ) : (
                <form onSubmit={handleAuthSubmit} style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
                  <h3 style={{ fontSize: '1rem', fontWeight: 'bold', color: 'var(--text-main)', margin: 0, textAlign: 'center' }}>
                    {authMode === 'login' ? 'ĐĂNG NHẬP CLOUD SYNC' : 'ĐĂNG KÝ TÀI KHOẢN CLOUD'}
                  </h3>

                  <div style={{ display: 'flex', flexDirection: 'column', gap: '0.3rem' }}>
                    <span style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>Email</span>
                    <div style={{ position: 'relative' }}>
                      <Mail size={16} style={{ position: 'absolute', left: '12px', top: '50%', transform: 'translateY(-50%)', color: 'var(--text-dark)' }} />
                      <input 
                        type="email" 
                        required
                        placeholder="ten_cua_ban@example.com" 
                        value={email}
                        onChange={(e) => setEmail(e.target.value)}
                        style={{ width: '100%', background: 'rgba(255,255,255,0.03)', border: '1px solid var(--glass-border)', borderRadius: '6px', padding: '0.6rem 1rem 0.6rem 2.2rem', color: 'var(--text-main)', fontSize: '0.82rem', outline: 'none' }}
                      />
                    </div>
                  </div>

                  <div style={{ display: 'flex', flexDirection: 'column', gap: '0.3rem' }}>
                    <span style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>Mật khẩu</span>
                    <div style={{ position: 'relative' }}>
                      <Key size={16} style={{ position: 'absolute', left: '12px', top: '50%', transform: 'translateY(-50%)', color: 'var(--text-dark)' }} />
                      <input 
                        type="password" 
                        required
                        placeholder="••••••••" 
                        value={password}
                        onChange={(e) => setPassword(e.target.value)}
                        style={{ width: '100%', background: 'rgba(255,255,255,0.03)', border: '1px solid var(--glass-border)', borderRadius: '6px', padding: '0.6rem 1rem 0.6rem 2.2rem', color: 'var(--text-main)', fontSize: '0.82rem', outline: 'none' }}
                      />
                    </div>
                  </div>

                  {authError && (
                    <p style={{ color: '#ef4444', fontSize: '0.78rem', fontWeight: 'bold', margin: 0 }}>
                      ✗ {authError}
                    </p>
                  )}

                  {importStatus === 'success' && (
                    <p style={{ color: 'var(--brand-green)', fontSize: '0.78rem', fontWeight: 'bold', margin: 0, textAlign: 'center' }}>
                      ✓ Đăng nhập thành công! Đang tải dữ liệu Cloud...
                    </p>
                  )}

                  <button 
                    type="submit" 
                    className="btn btn-primary" 
                    disabled={authLoading}
                    style={{ padding: '0.7rem', borderRadius: '6px', fontWeight: 'bold', cursor: 'pointer', width: '100%' }}
                  >
                    {authLoading ? 'Vui lòng chờ...' : (authMode === 'login' ? 'Đăng nhập' : 'Đăng ký tài khoản')}
                  </button>

                  <div style={{ textAlign: 'center', marginTop: '0.4rem' }}>
                    <button 
                      type="button"
                      onClick={() => {
                        setAuthMode(authMode === 'login' ? 'register' : 'login');
                        setAuthError('');
                      }}
                      style={{ background: 'transparent', border: 'none', color: 'var(--brand-green)', fontSize: '0.78rem', fontWeight: 'bold', cursor: 'pointer', outline: 'none' }}
                    >
                      {authMode === 'login' ? 'Chưa có tài khoản? Đăng ký ngay' : 'Đã có tài khoản? Đăng nhập'}
                    </button>
                  </div>
                </form>
              )}
            </div>
          )}

        </div>
      </div>
    </div>
  );
};

export default SyncModal;
