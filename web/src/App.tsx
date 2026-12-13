import { useState } from 'react';
import { Gamepad2, TvMinimalPlay, Radio } from 'lucide-react';
import { RemoteProvider, useRemote } from '@/lib/RemoteContext';
import RemoteView from '@/views/RemoteView';
import TrackpadView from '@/views/TrackpadView';
import DevicesView from '@/views/DevicesView';
import type { RemoteProfile } from '@/lib/types';

type Tab = 'remote' | 'trackpad' | 'devices';

const TABS: Array<{ id: Tab; label: string; icon: React.ReactNode }> = [
  { id: 'remote', label: 'Remote', icon: <TvMinimalPlay className="w-5 h-5" /> },
  { id: 'trackpad', label: 'Trackpad', icon: <Gamepad2 className="w-5 h-5" /> },
  { id: 'devices', label: 'Devices', icon: <Radio className="w-5 h-5" /> },
];

function Shell() {
  const [tab, setTab] = useState<Tab>('remote');
  const { profile, connected, log } = useRemote();

  return (
    <div className="min-h-screen m3-surface pb-28">
      {/* Top bar */}
      <header className="sticky top-0 z-40 px-4 pt-4 pb-3 m3-surface" style={{ backgroundColor: 'var(--m3-surface)' }}>
        <div className="max-w-md mx-auto flex items-center justify-between">
          <div>
            <h1 className="text-base font-semibold m3-on-surface leading-tight">Universal Remote</h1>
            <p className="text-xs m3-on-surface-variant">
              {profile
                ? `${profile.name} · ${connected ? 'connected' : profile.connection_state}`
                : 'No device selected'}
            </p>
          </div>
          <span
            className="h-3 w-3 m3-shape-full"
            style={{
              backgroundColor: profile && connected ? 'var(--m3-success)' : 'var(--m3-outline-variant)',
            }}
            aria-label={connected ? 'connected' : 'disconnected'}
          />
        </div>
      </header>

      <main className="pt-2">
        {tab === 'remote' && <RemoteView profile={profile} />}
        {tab === 'trackpad' && <TrackpadView />}
        {tab === 'devices' && <DevicesView />}
      </main>

      {/* Activity log strip */}
      {log.length > 0 && tab !== 'devices' && (
        <div className="max-w-md mx-auto px-4 mt-2">
          <div className="m3-surface-container m3-shape-lg px-3 py-2 flex gap-2 overflow-x-auto">
            {log.slice(0, 6).map((e) => (
              <span
                key={e.id}
                className="text-[11px] whitespace-nowrap px-2 py-1 m3-shape-full"
                style={{
                  backgroundColor: e.result === 'sent' ? 'var(--m3-success-container)' : 'var(--m3-error-container)',
                  color: e.result === 'sent' ? 'var(--m3-success)' : 'var(--m3-error)',
                }}
              >
                {e.action} · {e.result}
              </span>
            ))}
          </div>
        </div>
      )}

      {/* Floating navigation bar */}
      <nav className="fixed bottom-4 left-1/2 -translate-x-1/2 z-50">
        <div className="flex gap-1 p-1.5 m3-shape-full m3-elevated-lg" style={{ backgroundColor: 'var(--m3-surface-container-high)' }}>
          {TABS.map((t) => {
            const active = tab === t.id;
            return (
              <button
                key={t.id}
                onClick={() => setTab(t.id)}
                aria-label={t.label}
                className={[
                  'flex items-center gap-1.5 px-5 h-12 m3-shape-full text-xs font-medium m3-pressable',
                  active ? '' : 'm3-on-surface-variant',
                ].join(' ')}
                style={active ? { backgroundColor: 'var(--m3-secondary-container)', color: 'var(--m3-on-secondary-container)' } : undefined}
              >
                {t.icon}
                <span className={active ? 'inline' : 'hidden sm:inline'}>{t.label}</span>
              </button>
            );
          })}
        </div>
      </nav>
    </div>
  );
}

export default function App() {
  return (
    <RemoteProvider>
      <Shell />
    </RemoteProvider>
  );
}
