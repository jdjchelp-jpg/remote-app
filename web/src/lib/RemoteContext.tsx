import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import type { ReactNode } from 'react';
import type { LogEntry, RemoteProfile } from './types';

interface RemoteCtx {
  profile: RemoteProfile | null;
  connected: boolean;
  vibrate: (pattern?: number | number[]) => void;
  sendKey: (actionId: string, detail?: string) => void;
  setActiveProfile: (p: RemoteProfile | null) => void;
  log: LogEntry[];
  scanPulse: number;
}

const Ctx = createContext<RemoteCtx | null>(null);

export function RemoteProvider({ children }: { children: ReactNode }) {
  const [profile, setProfile] = useState<RemoteProfile | null>(null);
  const [log, setLog] = useState<LogEntry[]>([]);
  const [scanPulse, setScanPulse] = useState(0);
  const logId = useRef(0);
  const scanTimer = useRef<ReturnType<typeof setInterval> | null>(null);

  const vibrate = useCallback((pattern: number | number[] = 10) => {
    if (typeof navigator !== 'undefined' && 'vibrate' in navigator) {
      try {
        navigator.vibrate(pattern);
      } catch {
        // haptics unavailable
      }
    }
  }, []);

  const sendKey = useCallback(
    (actionId: string, detail?: string) => {
      vibrate(8);
      setLog((prev) => {
        const entry: LogEntry = {
          id: ++logId.current,
          action: actionId,
          driver: profile?.driver_key ?? 'none',
          result: profile && profile.connection_state === 'connected' ? 'sent' : 'blocked',
          detail: detail ?? '',
        };
        return [entry, ...prev].slice(0, 60);
      });
    },
    [profile, vibrate]
  );

  // Simulated discovery scan pulse for the "Devices" view radar animation.
  useEffect(() => {
    if (scanTimer.current) return;
    scanTimer.current = setInterval(() => setScanPulse((p) => p + 1), 2400);
    return () => {
      if (scanTimer.current) clearInterval(scanTimer.current);
      scanTimer.current = null;
    };
  }, []);

  const setActiveProfile = useCallback((p: RemoteProfile | null) => {
    setProfile(p);
    vibrate(20);
  }, [vibrate]);

  const value = useMemo(
    () => ({
      profile,
      connected: profile?.connection_state === 'connected',
      vibrate,
      sendKey,
      setActiveProfile,
      log,
      scanPulse,
    }),
    [profile, vibrate, sendKey, setActiveProfile, log, scanPulse]
  );

  return <Ctx.Provider value={value}>{children}</Ctx.Provider>;
}

export function useRemote(): RemoteCtx {
  const ctx = useContext(Ctx);
  if (!ctx) throw new Error('useRemote must be used within RemoteProvider');
  return ctx;
}
