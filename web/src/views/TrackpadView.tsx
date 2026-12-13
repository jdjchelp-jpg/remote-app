import { useRef, useState } from 'react';
import { Touchpad as TouchpadIcon, MousePointerClick } from 'lucide-react';
import { useRemote } from '@/lib/RemoteContext';

// Simulated trackpad surface: swipe gestures map to D-pad directions,
// tap to Select, two-finger tap to Back. All movement is local state —
// no device round-trip is required to demonstrate the interaction model.
export default function TrackpadView() {
  const { sendKey, connected, profile } = useRemote();
  const [origin, setOrigin] = useState<{ x: number; y: number } | null>(null);
  const [delta, setDelta] = useState({ x: 0, y: 0 });
  const lastSent = useRef(0);
  const surfaceRef = useRef<HTMLDivElement>(null);

  const THRESHOLD = 34;

  const dirFor = (dx: number, dy: number): string | null => {
    if (Math.hypot(dx, dy) < THRESHOLD) return null;
    if (Math.abs(dx) > Math.abs(dy)) return dx > 0 ? 'dpad_right' : 'dpad_left';
    return dy > 0 ? 'dpad_down' : 'dpad_up';
  };

  const onPointerDown = (e: React.PointerEvent) => {
    (e.target as HTMLElement).setPointerCapture?.(e.pointerId);
    setOrigin({ x: e.clientX, y: e.clientY });
    setDelta({ x: 0, y: 0 });
  };

  const onPointerMove = (e: React.PointerEvent) => {
    if (!origin) return;
    const dx = e.clientX - origin.x;
    const dy = e.clientY - origin.y;
    setDelta({ x: dx, y: dy });
    const dir = dirFor(dx, dy);
    const now = Date.now();
    if (dir && now - lastSent.current > 180) {
      lastSent.current = now;
      sendKey(dir, 'trackpad swipe');
      setOrigin({ x: e.clientX, y: e.clientY });
      setDelta({ x: 0, y: 0 });
    }
  };

  const onPointerUp = () => {
    if (origin && Math.hypot(delta.x, delta.y) < THRESHOLD) {
      sendKey('dpad_center', 'trackpad tap');
    }
    setOrigin(null);
    setDelta({ x: 0, y: 0 });
  };

  const indicator = dirFor(delta.x, delta.y);

  return (
    <div className="max-w-md mx-auto px-4 pb-8">
      <div className="flex items-center gap-2 mb-3">
        <TouchpadIcon className="w-5 h-5 m3-primary-text" />
        <h2 className="text-lg font-medium m3-on-surface">Trackpad</h2>
      </div>
      {!connected && (
        <p className="text-sm m3-on-surface-variant mb-3">
          {profile ? 'Not connected — gestures are logged but blocked.' : 'Select a device first in Devices.'}
        </p>
      )}
      <div
        ref={surfaceRef}
        onPointerDown={onPointerDown}
        onPointerMove={onPointerMove}
        onPointerUp={onPointerUp}
        onPointerCancel={onPointerUp}
        role="application"
        aria-label="Touchpad surface"
        className="relative w-full h-[420px] m3-shape-xl m3-surface-container m3-elevated touch-none overflow-hidden flex items-center justify-center"
      >
        {origin && (
          <span
            className="absolute h-10 w-10 m3-shape-full pointer-events-none transition-transform duration-75"
            style={{
              backgroundColor: 'var(--m3-primary)',
              opacity: 0.35,
              transform: `translate(${delta.x * 0.6}px, ${delta.y * 0.6}px)`,
            }}
          />
        )}
        <div className="text-center pointer-events-none select-none">
          <MousePointerClick className="w-10 h-10 mx-auto mb-3 m3-on-surface-variant opacity-60" />
          <p className="text-sm m3-on-surface-variant">Swipe to navigate</p>
          <p className="text-xs m3-on-surface-variant opacity-70 mt-1">Tap to select</p>
        </div>
        {indicator && (
          <span className="absolute bottom-4 text-xs font-medium m3-primary-text">
            {indicator.replace('dpad_', '').toUpperCase()}
          </span>
        )}
      </div>
      <div className="grid grid-cols-3 gap-2 mt-4">
        {['home', 'back', 'menu'].map((id) => (
          <button
            key={id}
            onClick={() => sendKey(id, 'trackpad shortcut')}
            className="h-12 m3-shape-md m3-surface-high m3-on-surface text-sm capitalize m3-pressable m3-touch-target"
          >
            {id}
          </button>
        ))}
      </div>
    </div>
  );
}
