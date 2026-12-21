import React, { useState, useEffect, useRef } from 'react';
import { ArrowUp } from 'lucide-react';

const RADIUS = 20;
const CIRCUMFERENCE = 2 * Math.PI * RADIUS;

const ScrollToTopProgress = () => {
  const [visible, setVisible] = useState(false);
  const progressCircleRef = useRef(null);
  const rafRef = useRef(null);

  useEffect(() => {
    const updateProgress = () => {
      rafRef.current = null;
      const scrollTop = window.scrollY || document.documentElement.scrollTop;
      const docHeight =
        document.documentElement.scrollHeight - document.documentElement.clientHeight;
      const ratio = docHeight > 0 ? Math.min(1, Math.max(0, scrollTop / docHeight)) : 0;

      if (progressCircleRef.current) {
        progressCircleRef.current.style.strokeDashoffset = String(
          CIRCUMFERENCE * (1 - ratio)
        );
      }

      const shouldShow = scrollTop > 120;
      setVisible((prev) => (prev !== shouldShow ? shouldShow : prev));
    };

    const onScroll = () => {
      if (rafRef.current === null) {
        rafRef.current = window.requestAnimationFrame(updateProgress);
      }
    };

    updateProgress();
    window.addEventListener('scroll', onScroll, { passive: true });
    window.addEventListener('resize', onScroll, { passive: true });

    return () => {
      window.removeEventListener('scroll', onScroll);
      window.removeEventListener('resize', onScroll);
      if (rafRef.current !== null) {
        window.cancelAnimationFrame(rafRef.current);
      }
    };
  }, []);

  const handleScrollTop = () => {
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  return (
    <button
      type="button"
      onClick={handleScrollTop}
      className={`scroll-progress-btn ${visible ? 'visible' : ''}`}
      aria-label="Cuộn lên đầu trang"
      title="Lên đầu trang"
    >
      <svg className="scroll-progress-svg" viewBox="0 0 46 46" aria-hidden="true">
        <circle
          className="scroll-progress-track"
          cx="23"
          cy="23"
          r={RADIUS}
          fill="none"
          strokeWidth="2"
        />
        <circle
          ref={progressCircleRef}
          className="scroll-progress-ring"
          cx="23"
          cy="23"
          r={RADIUS}
          fill="none"
          strokeWidth="2"
          strokeLinecap="round"
          strokeDasharray={CIRCUMFERENCE}
          strokeDashoffset={CIRCUMFERENCE}
        />
      </svg>
      <ArrowUp size={17} className="scroll-progress-icon" />
    </button>
  );
};

export default ScrollToTopProgress;
