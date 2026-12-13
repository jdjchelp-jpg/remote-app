import { useCallback, useEffect, useRef, useState } from 'react';
import {
  Bluetooth,
  Check,
  ChevronRight,
  CircleSlash,
  Plus,
  RefreshCw,
  ShieldAlert,
  Signal,
  Trash2,
  Wrench,
  Zap,
} from 'lucide-react';
import { DRIVERS, driverByKey } from '@/lib/drivers';
import { supabase } from '@/lib/supabase';
import { useRemote } from '@/lib/RemoteContext';
import type { DiagnosticsStage, RemoteProfile } from '@/lib/types';

const STATUS_STYLE: Record<string, { bg: string; fg: string; label: string }> = {
  supported: { bg: 'var(--m3-success-container)', fg: 'var(--m3-success)', label: 'Supported' },
  experimental: { bg: 'var(--m3-tertiary-container)', fg: 'var(--m3-tertiary)', label: 'Experimental' },
  investigation: { bg: 'var(--m3-error-container)', fg: 'var(--m3-error)', label: 'Investigating' },
  'discovery-only': { bg: 'var(--m3-surface-container-highest)', fg: 'var(--m3-on-surface-variant)', label: 'Discovery only' },
};

interface DiscoveredDevice {
  id: string;
  name: string;
  driverKey: string;
  ip: string;
  osEvidence: string;
}

const SIMULATED: DiscoveredDevice[] = [
  { id: 'd1', name: 'Living Room TV (UN43J5200)', driverKey: 'samsung-legacy', ip: '192.168.1.42', osEvidence: 'Legacy Samsung firmware — TCP :55000 candidate, needs on-device verification' },
  { id: 'd2', name: 'Fire TV Stick', driverKey: 'fireos-lan', ip: '192.168.1.51', osEvidence: 'Fire OS confirmed via LAN Remote protocol signature' },
  { id: 'd3', name: 'Fire TV Stick 4K Select', driverKey: 'vega', ip: '192.168.1.52', osEvidence: 'Vega OS suspected — awaiting verified device information' },
  { id: 'd4', name: 'Roku Streaming Stick', driverKey: 'roku', ip: '192.168.1.60', osEvidence: 'Roku OS confirmed, ECP on :8060' },
];

export default function DevicesView() {
  const { profile, sendKey, vibrate, setActiveProfile } = useRemote();
  const [profiles, setProfiles] = useState<RemoteProfile[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [scanning, setScanning] = useState(false);
  const [discovered, setDiscovered] = useState<DiscoveredDevice[]>([]);
  const [expanded, setExpanded] = useState<string | null>(profile?.id ?? null);
  const [doctorRunning, setDoctorRunning] = useState<string | null>(null);
  const [showForm, setShowForm] = useState(false);
  const [form, setForm] = useState({ name: '', brand: 'samsung-tizen', model: '', ip: '' });
  const scanTimer = useRef<ReturnType<typeof setTimeout> | null>(null);

  const loadProfiles = useCallback(async () => {
    const { data, error: err } = await supabase
      .from('remote_profiles')
      .select('*')
      .order('created_at', { ascending: true });
    if (err) {
      setError('Could not load saved profiles.');
      return;
    }
    setError(null);
    setProfiles(data ?? []);
  }, []);

  useEffect(() => {
    loadProfiles().finally(() => setLoading(false));
  }, [loadProfiles]);

  useEffect(() => () => {
    if (scanTimer.current) clearTimeout(scanTimer.current);
  }, []);

  const scan = () => {
    setScanning(true);
    setDiscovered([]);
    vibrate(15);
    scanTimer.current = setTimeout(() => {
      setDiscovered(SIMULATED);
      setScanning(false);
    }, 1600);
  };

  const addProfile = async () => {
    if (!form.name.trim()) return;
    const driver = driverByKey(form.brand);
    const { data, error: err } = await supabase
      .from('remote_profiles')
      .insert({
        name: form.name.trim(),
        brand: driver.brand,
        driver_key: driver.key,
        model: form.model.trim() || null,
        ip_address: form.ip.trim() || null,
        layout: 'compact',
        connection_state: 'disconnected',
        diagnostics: [],
        paired: false,
        notes: null,
      })
      .select()
      .maybeSingle();
    if (err || !data) {
      setError('Could not save the profile.');
      return;
    }
    setProfiles((p) => [...p, data]);
    setForm({ name: '', brand: 'samsung-tizen', model: '', ip: '' });
    setShowForm(false);
    vibrate(20);
  };

  const deleteProfile = async (id: string) => {
    const { error: err } = await supabase.from('remote_profiles').delete().eq('id', id);
    if (err) {
      setError('Could not delete the profile.');
      return;
    }
    setProfiles((p) => p.filter((x) => x.id !== id));
  };

  const runDoctor = async (p: RemoteProfile) => {
    setDoctorRunning(p.id);
    vibrate([10, 40, 10]);
    const driver = driverByKey(p.driver_key);
    const stages: DiagnosticsStage[] = [];
    for (let i = 0; i < driver.diagnostics.length; i++) {
      const d = driver.diagnostics[i];
      // simulate each stage taking time
      // eslint-disable-next-line no-await-in-loop
      await new Promise((r) => setTimeout(r, 350));
      stages.push({ id: i + 1, label: d.label, result: d.result, detail: d.detail });
      setDoctorRunning(p.id + ':' + i);
    }
    const finalState =
      stages.every((s) => s.result === 'pass')
        ? 'connected'
        : stages.some((s) => s.result === 'pass')
          ? 'error'
          : 'disconnected';
    const paired = stages.some((s) => s.label === 'Authentication successful' && s.result === 'pass');
    const { data, error: err } = await supabase
      .from('remote_profiles')
      .update({ diagnostics: stages, connection_state: finalState, paired })
      .eq('id', p.id)
      .select()
      .maybeSingle();
    setDoctorRunning(null);
    if (err || !data) {
      setError('Could not save diagnostics.');
      return;
    }
    setProfiles((prev) => prev.map((x) => (x.id === p.id ? data : x)));
    setExpanded(data.id);
  };

  const selectProfile = (p: RemoteProfile) => {
    vibrate(10);
    setExpanded(expanded === p.id ? null : p.id);
  };

  return (
    <div className="max-w-md mx-auto px-4 pb-8">
      {/* Driver registry */}
      <h2 className="text-lg font-medium m3-on-surface mb-2 flex items-center gap-2">
        <Wrench className="w-5 h-5 m3-primary-text" /> Protocol drivers
      </h2>
      <div className="flex gap-2 overflow-x-auto pb-3 -mx-4 px-4">
        {DRIVERS.map((d) => {
          const st = STATUS_STYLE[d.status];
          return (
            <div key={d.key} className="min-w-[200px] p-3 m3-shape-lg m3-surface-container m3-elevated">
              <div className="flex items-center justify-between mb-1">
                <span className="text-sm font-medium m3-on-surface">{d.name}</span>
              </div>
              <span
                className="inline-block text-[10px] font-semibold px-2 py-0.5 m3-shape-full"
                style={{ backgroundColor: st.bg, color: st.fg }}
              >
                {st.label}
              </span>
              <p className="text-[11px] m3-on-surface-variant mt-2">{d.ports.join(' · ')}</p>
            </div>
          );
        })}
      </div>

      {/* Discovery */}
      <div className="flex items-center justify-between mt-4 mb-2">
        <h2 className="text-lg font-medium m3-on-surface flex items-center gap-2">
          <Signal className="w-5 h-5 m3-primary-text" /> Discovery
        </h2>
        <button
          onClick={scan}
          className="m3-filled-btn m3-shape-full px-4 h-10 text-sm font-medium flex items-center gap-2 m3-pressable"
        >
          <RefreshCw className={'w-4 h-4' + (scanning ? ' m3-scanning' : '')} />
          {scanning ? 'Scanning…' : 'Scan network'}
        </button>
      </div>

      {scanning && (
        <div className="p-4 m3-shape-lg m3-surface-container text-sm m3-on-surface-variant mb-3">
          Probing mDNS, SSDP and legacy discovery…
        </div>
      )}

      {discovered.map((d) => {
        const driver = driverByKey(d.driverKey);
        const st = STATUS_STYLE[driver.status];
        const alreadySaved = profiles.some((p) => p.name === d.name);
        return (
          <div key={d.id} className="p-4 m3-shape-lg m3-surface-container mb-2">
            <div className="flex items-center justify-between">
              <div>
                <p className="text-sm font-medium m3-on-surface">{d.name}</p>
                <p className="text-xs m3-on-surface-variant">{d.ip} · {driver.name}</p>
              </div>
              <button
                disabled={alreadySaved}
                onClick={() => {
                  setForm({ name: d.name, brand: driver.key, model: '', ip: d.ip });
                  setShowForm(true);
                }}
                className={[
                  'm3-shape-full px-3 h-9 text-xs font-medium flex items-center gap-1 m3-pressable',
                  alreadySaved ? 'opacity-40 m3-surface-high m3-on-surface-variant' : 'm3-tonal-btn',
                ].join(' ')}
              >
                {alreadySaved ? <Check className="w-3.5 h-3.5" /> : <Plus className="w-3.5 h-3.5" />}
                {alreadySaved ? 'Saved' : 'Save'}
              </button>
            </div>
            <div className="flex items-start gap-1.5 mt-2">
              {driver.status === 'discovery-only' ? (
                <ShieldAlert className="w-3.5 h-3.5 mt-0.5" style={{ color: 'var(--m3-error)' }} />
              ) : (
                <CircleSlash className="w-3.5 h-3.5 mt-0.5 m3-on-surface-variant" />
              )}
              <p className="text-[11px] m3-on-surface-variant">{d.osEvidence}</p>
            </div>
            <span className="inline-block mt-1 text-[10px] font-semibold px-2 py-0.5 m3-shape-full" style={{ backgroundColor: st.bg, color: st.fg }}>
              {st.label}
            </span>
          </div>
        );
      })}

      {/* Profiles */}
      <div className="flex items-center justify-between mt-6 mb-2">
        <h2 className="text-lg font-medium m3-on-surface flex items-center gap-2">
          <Bluetooth className="w-5 h-5 m3-primary-text" /> Remote profiles
        </h2>
        <button
          onClick={() => setShowForm(true)}
          className="m3-tonal-btn m3-shape-full px-4 h-10 text-sm font-medium flex items-center gap-1.5 m3-pressable"
        >
          <Plus className="w-4 h-4" /> New
        </button>
      </div>

      {error && (
        <p className="text-sm mb-3 p-3 m3-shape-md" style={{ backgroundColor: 'var(--m3-error-container)', color: 'var(--m3-on-error-container)' }}>
          {error}
        </p>
      )}

      {loading && <p className="text-sm m3-on-surface-variant">Loading profiles…</p>}
      {!loading && profiles.length === 0 && (
        <p className="text-sm m3-on-surface-variant">No profiles yet. Scan the network or add one manually.</p>
      )}

      {profiles.map((p) => {
        const driver = driverByKey(p.driver_key);
        const isOpen = expanded === p.id;
        const isConnected = p.connection_state === 'connected';
        const running = doctorRunning?.startsWith(p.id);
        return (
          <div key={p.id} className="m3-shape-lg m3-surface-container mb-2 overflow-hidden">
            <button onClick={() => selectProfile(p)} className="w-full p-4 flex items-center justify-between text-left">
              <div>
                <p className="text-sm font-medium m3-on-surface flex items-center gap-2">
                  {p.name}
                  {isConnected && <Zap className="w-3.5 h-3.5" style={{ color: 'var(--m3-success)' }} />}
                  {p.id === profile?.id && (
                    <span className="text-[10px] font-semibold px-2 py-0.5 m3-shape-full m3-primary-bg" style={{ color: 'var(--m3-on-primary)' }}>
                      ACTIVE
                    </span>
                  )}
                </p>
                <p className="text-xs m3-on-surface-variant">
                  {driver.name}
                  {p.ip_address ? ` · ${p.ip_address}` : ''}
                  {p.connection_state !== 'disconnected' ? ` · ${p.connection_state}` : ''}
                  {p.paired ? ' · paired' : ''}
                </p>
              </div>
              <ChevronRight className={'w-5 h-5 m3-on-surface-variant transition-transform' + (isOpen ? ' rotate-90' : '')} />
            </button>

            {isOpen && (
              <div className="px-4 pb-4">
                {/* Connection Doctor */}
                <div className="flex gap-2 mb-3">
                  <button
                    onClick={() => runDoctor(p)}
                    disabled={!!doctorRunning}
                    className="flex-1 h-10 m3-shape-full m3-filled-btn text-sm font-medium m3-pressable disabled:opacity-50"
                  >
                    {running ? 'Running…' : 'Run Connection Doctor'}
                  </button>
                  {!isConnected && p.diagnostics.length > 0 && p.diagnostics.some((s) => s.result === 'pass') && (
                    <button
                      onClick={() => runDoctor(p)}
                      className="h-10 px-4 m3-shape-full m3-tonal-btn text-sm font-medium m3-pressable"
                    >
                      Retry
                    </button>
                  )}
                  {p.id !== profile?.id && isConnected && (
                    <button
                      onClick={() => setActiveProfile(p)}
                      className="h-10 px-4 m3-shape-full text-sm font-medium m3-pressable"
                      style={{ backgroundColor: 'var(--m3-success-container)', color: 'var(--m3-success)' }}
                    >
                      Activate
                    </button>
                  )}
                </div>

                {p.diagnostics.length > 0 && (
                  <ol className="mb-3">
                    {p.diagnostics.map((s) => (
                      <li key={s.id} className="flex items-start gap-2 py-1">
                        <span
                          className="mt-1 h-2.5 w-2.5 m3-shape-full shrink-0"
                          style={{
                            backgroundColor:
                              s.result === 'pass'
                                ? 'var(--m3-success)'
                                : s.result === 'warn'
                                  ? '#f9a825'
                                  : s.result === 'fail'
                                    ? 'var(--m3-error)'
                                    : 'var(--m3-outline-variant)',
                          }}
                        />
                        <div>
                          <p className="text-xs font-medium m3-on-surface">{s.label}</p>
                          <p className="text-[11px] m3-on-surface-variant">{s.detail}</p>
                        </div>
                      </li>
                    ))}
                  </ol>
                )}

                <p className="text-[11px] m3-on-surface-variant mb-3">{driver.notes}</p>

                <div className="flex justify-between items-center">
                  <button
                    onClick={() => deleteProfile(p.id)}
                    className="text-xs flex items-center gap-1 m3-on-surface-variant m3-pressable px-3 py-2 m3-shape-full"
                  >
                    <Trash2 className="w-3.5 h-3.5" /> Delete
                  </button>
                </div>
              </div>
            )}
          </div>
        );
      })}

      {/* Add form */}
      {showForm && (
        <div className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-black/40 p-4" onClick={() => setShowForm(false)}>
          <div
            className="w-full max-w-md m3-shape-xl p-5 m3-elevated-lg"
            style={{ backgroundColor: 'var(--m3-surface-container-high)' }}
            onClick={(e) => e.stopPropagation()}
          >
            <h3 className="text-base font-medium m3-on-surface mb-4">New remote profile</h3>
            <label className="block text-xs font-medium m3-on-surface-variant mb-1">Name</label>
            <input
              value={form.name}
              onChange={(e) => setForm({ ...form, name: e.target.value })}
              placeholder="Samsung Living Room TV"
              className="w-full h-12 px-4 m3-shape-md m3-surface-highest m3-on-surface outline-none border m3-outline mb-3"
            />
            <label className="block text-xs font-medium m3-on-surface-variant mb-1">Driver</label>
            <select
              value={form.brand}
              onChange={(e) => setForm({ ...form, brand: e.target.value })}
              className="w-full h-12 px-3 m3-shape-md m3-surface-highest m3-on-surface outline-none border m3-outline mb-3"
            >
              {DRIVERS.map((d) => (
                <option key={d.key} value={d.key}>
                  {d.name}
                </option>
              ))}
            </select>
            <label className="block text-xs font-medium m3-on-surface-variant mb-1">Model (optional)</label>
            <input
              value={form.model}
              onChange={(e) => setForm({ ...form, model: e.target.value })}
              placeholder="UN43J5200AFXZA"
              className="w-full h-12 px-4 m3-shape-md m3-surface-highest m3-on-surface outline-none border m3-outline mb-3"
            />
            <label className="block text-xs font-medium m3-on-surface-variant mb-1">IP address (optional)</label>
            <input
              value={form.ip}
              onChange={(e) => setForm({ ...form, ip: e.target.value })}
              placeholder="192.168.1.42"
              className="w-full h-12 px-4 m3-shape-md m3-surface-highest m3-on-surface outline-none border m3-outline mb-4"
            />
            <div className="flex gap-2 justify-end">
              <button onClick={() => setShowForm(false)} className="h-10 px-4 m3-shape-full m3-surface-highest m3-on-surface text-sm font-medium m3-pressable">
                Cancel
              </button>
              <button onClick={addProfile} className="h-10 px-5 m3-shape-full m3-filled-btn text-sm font-medium m3-pressable">
                Save
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
