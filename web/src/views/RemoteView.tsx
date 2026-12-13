import { useRef, useState } from 'react';
import type { ReactNode } from 'react';
import {
  Power,
  ChevronUp,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  Volume2,
  Volume1,
  VolumeX,
  ArrowUp,
  ArrowDown,
  SkipForward,
  SkipBack,
  Play,
  Square,
  Home,
  ArrowLeft,
  ListOrdered,
  Menu,
  Monitor,
  Radio,
  Circle,
  CircleDot,
} from 'lucide-react';
import { actionsFor } from '@/lib/actions';
import { useRemote } from '@/lib/RemoteContext';
import type { RemoteAction, RemoteProfile } from '@/lib/types';

const ICONS: Record<string, ReactNode> = {
  power: <Power className="w-6 h-6" />,
  volume_up: <Volume2 className="w-5 h-5" />,
  volume_down: <Volume1 className="w-5 h-5" />,
  mute: <VolumeX className="w-5 h-5" />,
  channel_up: <ArrowUp className="w-5 h-5" />,
  channel_down: <ArrowDown className="w-5 h-5" />,
  channel_list: <ListOrdered className="w-5 h-5" />,
  guide: <Radio className="w-5 h-5" />,
  home: <Home className="w-5 h-5" />,
  back: <ArrowLeft className="w-5 h-5" />,
  dpad_up: <ChevronUp className="w-8 h-8" />,
  dpad_down: <ChevronDown className="w-8 h-8" />,
  dpad_left: <ChevronLeft className="w-8 h-8" />,
  dpad_right: <ChevronRight className="w-8 h-8" />,
  dpad_center: <CircleDot className="w-6 h-6" />,
  menu: <Menu className="w-5 h-5" />,
  source: <Monitor className="w-5 h-5" />,
  play_pause: <Play className="w-5 h-5" />,
  stop: <Square className="w-5 h-5" />,
  rewind: <SkipBack className="w-5 h-5" />,
  forward: <SkipForward className="w-5 h-5" />,
};

function iconFor(action: RemoteAction): ReactNode {
  if (ICONS[action.id]) return ICONS[action.id];
  return <Circle className="w-5 h-5" />;
}

function ActionButton({
  action,
  onLongPress,
  children,
  className = '',
  label = true,
}: {
  action: RemoteAction;
  onLongPress: (a: RemoteAction) => void;
  children: ReactNode;
  className?: string;
  label?: boolean;
}) {
  const { sendKey } = useRemote();
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);

  const start = () => {
    if (action.requiresLongPress) {
      timer.current = setTimeout(() => onLongPress(action), 550);
    }
  };
  const end = () => {
    if (timer.current) clearTimeout(timer.current);
    timer.current = null;
  };

  const disabled = action.support === 'unsupported';

  return (
    <button
      type="button"
      aria-label={action.label}
      disabled={disabled}
      onPointerDown={start}
      onPointerUp={end}
      onPointerLeave={end}
      onClick={() => sendKey(action.id)}
      className={[
        'm3-pressable relative flex flex-col items-center justify-center gap-1 select-none',
        disabled ? 'opacity-40 cursor-not-allowed' : '',
        action.support === 'mapped' ? 'm3-tonal-btn' : '',
        className,
      ].join(' ')}
    >
      {children}
      {label && <span className="text-[11px] leading-none opacity-80">{action.label}</span>}
    </button>
  );
}

function Dpad({ onLongPress }: { onLongPress: (a: RemoteAction) => void }) {
  const actions = actionsFor('any', true);
  const get = (id: string) => actions.find((a) => a.id === id)!;
  const cell = 'h-16 w-16 m3-shape-md flex items-center justify-center m3-surface-high m3-on-surface m3-touch-target';

  return (
    <div className="grid grid-cols-3 grid-rows-3 gap-1.5 place-items-center">
      <div />
      <ActionButton action={get('dpad_up')} onLongPress={onLongPress} className={cell} label={false}>
        {iconFor(get('dpad_up'))}
      </ActionButton>
      <div />
      <ActionButton action={get('dpad_left')} onLongPress={onLongPress} className={cell} label={false}>
        {iconFor(get('dpad_left'))}
      </ActionButton>
      <ActionButton action={get('dpad_center')} onLongPress={onLongPress} className="h-16 w-16 m3-shape-full m3-primary-bg flex items-center justify-center" label={false}>
        {iconFor(get('dpad_center'))}
      </ActionButton>
      <ActionButton action={get('dpad_right')} onLongPress={onLongPress} className={cell} label={false}>
        {iconFor(get('dpad_right'))}
      </ActionButton>
      <div />
      <ActionButton action={get('dpad_down')} onLongPress={onLongPress} className={cell} label={false}>
        {iconFor(get('dpad_down'))}
      </ActionButton>
      <div />
    </div>
  );
}

function PowerButton({ onLongPress }: { onLongPress: (a: RemoteAction) => void }) {
  const actions = actionsFor('any', true);
  const power = actions.find((a) => a.id === 'power')!;
  return (
    <ActionButton
      action={power}
      onLongPress={onLongPress}
      className="h-14 w-14 m3-shape-full flex items-center justify-center"
      label={false}
    >
      <span className="flex items-center justify-center h-14 w-14 m3-shape-full" style={{ backgroundColor: 'var(--m3-error-container)', color: 'var(--m3-on-error-container)' }}>
        {iconFor(power)}
      </span>
    </ActionButton>
  );
}

export default function RemoteView({ profile }: { profile: RemoteProfile | null }) {
  const { connected, sendKey } = useRemote();
  const [layout, setLayout] = useState<'compact' | 'classic'>(profile?.layout ?? 'compact');
  const [showUnsupported, setShowUnsupported] = useState(false);

  const driverKey = profile?.driver_key ?? 'androidtv';
  const actions = actionsFor(driverKey, showUnsupported);
  const get = (id: string) => actions.find((a) => a.id === id);

  const handleLongPress = (a: RemoteAction) => {
    if (a.id === 'power') sendKey(a.id, 'long-press: power menu');
  };

  const byCat = (cat: string) => actions.filter((a) => a.category === cat);
  const volume = byCat('volume').filter((a) => get(a.id));
  const channels = byCat('channels').filter((a) => get(a.id));
  const media = byCat('media').filter((a) => get(a.id));
  const system = byCat('system').filter((a) => get(a.id));
  const colored = byCat('colored').filter((a) => get(a.id));

  const rowBtn = 'h-14 w-14 m3-shape-md m3-surface-high m3-on-surface m3-touch-target';
  const classicRow = 'flex gap-2.5 justify-center flex-wrap';

  return (
    <div className="max-w-md mx-auto px-4 pb-8">
      {/* layout switch */}
      <div className="flex items-center justify-between mb-4">
        <div className="flex m3-shape-full m3-surface-container p-1 gap-1">
          {(['compact', 'classic'] as const).map((l) => (
            <button
              key={l}
              onClick={() => setLayout(l)}
              className={[
                'px-4 py-1.5 m3-shape-full text-sm font-medium transition-colors',
                layout === l ? 'm3-primary-bg' : 'm3-on-surface-variant hover:opacity-80',
              ].join(' ')}
            >
              {l === 'compact' ? 'Compact' : 'Classic'}
            </button>
          ))}
        </div>
        <button
          onClick={() => setShowUnsupported((v) => !v)}
          className="text-xs px-3 py-2 m3-shape-full m3-surface-container m3-on-surface-variant"
        >
          {showUnsupported ? 'Hide unavailable' : 'Show unavailable'}
        </button>
      </div>

      {!profile && (
        <div className="mb-4 p-4 m3-shape-lg m3-surface-container text-sm m3-on-surface-variant">
          No device selected. Pick a device in <strong>Devices</strong> to send real commands — buttons still show their support level here.
        </div>
      )}
      {profile && !connected && (
        <div className="mb-4 p-4 m3-shape-lg text-sm" style={{ backgroundColor: 'var(--m3-error-container)', color: 'var(--m3-on-error-container)' }}>
          Not connected to <strong>{profile.name}</strong> — presses are logged but blocked.
        </div>
      )}

      {/* Power row */}
      <div className="flex justify-center mb-5">
        <PowerButton onLongPress={handleLongPress} />
      </div>

      {/* D-pad */}
      <div className="flex justify-center mb-6">
        <Dpad onLongPress={handleLongPress} />
      </div>

      {/* Compact layout: volume, channels, essential media */}
      {layout === 'compact' && (
        <>
          <div className="flex gap-3 justify-center mb-4">
            {volume.map((a) => (
              <ActionButton key={a.id} action={a} onLongPress={handleLongPress} className={rowBtn}>
                {iconFor(a)}
              </ActionButton>
            ))}
          </div>
          <div className="flex gap-3 justify-center mb-4">
            {channels.filter((a) => a.id !== 'channel_list' && a.id !== 'guide').map((a) => (
              <ActionButton key={a.id} action={a} onLongPress={handleLongPress} className={rowBtn}>
                {iconFor(a)}
              </ActionButton>
            ))}
            {get('mute') && (
              <ActionButton action={get('mute')!} onLongPress={handleLongPress} className={rowBtn}>
                {iconFor(get('mute')!)}
              </ActionButton>
            )}
          </div>
          <div className="flex gap-3 justify-center mb-4">
            {['rewind', 'play_pause', 'forward'].map((id) => {
              const a = get(id);
              return a ? (
                <ActionButton key={id} action={a} onLongPress={handleLongPress} className={rowBtn}>
                  {iconFor(a)}
                </ActionButton>
              ) : null;
            })}
          </div>
          <div className="flex gap-3 justify-center">
            {get('home') && (
              <ActionButton action={get('home')!} onLongPress={handleLongPress} className={rowBtn}>
                {iconFor(get('home')!)}
              </ActionButton>
            )}
            {get('back') && (
              <ActionButton action={get('back')!} onLongPress={handleLongPress} className={rowBtn}>
                {iconFor(get('back')!)}
              </ActionButton>
            )}
            {get('menu') && (
              <ActionButton action={get('menu')!} onLongPress={handleLongPress} className={rowBtn}>
                {iconFor(get('menu')!)}
              </ActionButton>
            )}
          </div>
        </>
      )}

      {/* Classic layout: number pad, full channel block, source, menu, colored buttons */}
      {layout === 'classic' && (
        <>
          {/* number pad */}
          <div className="grid grid-cols-3 gap-2 max-w-[240px] mx-auto mb-5">
            {Array.from({ length: 9 }, (_, i) => i + 1).map((n) => (
              <button
                key={n}
                onClick={() => sendKey(`digit_${n}`)}
                className="h-14 m3-shape-md m3-surface-high m3-on-surface text-lg font-medium m3-pressable m3-touch-target"
              >
                {n}
              </button>
            ))}
            <button
              onClick={() => sendKey('digit_0')}
              className="col-span-3 h-14 m3-shape-md m3-surface-high m3-on-surface text-lg font-medium m3-pressable m3-touch-target"
            >
              0
            </button>
          </div>

          <div className="flex gap-2.5 justify-center mb-4">
            {volume.map((a) => (
              <ActionButton key={a.id} action={a} onLongPress={handleLongPress} className={rowBtn}>
                {iconFor(a)}
              </ActionButton>
            ))}
          </div>

          <div className={classicRow + ' mb-4'}>
            {channels.map((a) => (
              <ActionButton key={a.id} action={a} onLongPress={handleLongPress} className={rowBtn}>
                {iconFor(a)}
              </ActionButton>
            ))}
          </div>

          <div className={classicRow + ' mb-4'}>
            {['rewind', 'play_pause', 'stop', 'forward'].map((id) => {
              const a = get(id);
              return a ? (
                <ActionButton key={id} action={a} onLongPress={handleLongPress} className={rowBtn}>
                  {iconFor(a)}
                </ActionButton>
              ) : null;
            })}
          </div>

          <div className={classicRow + ' mb-4'}>
            {['home', 'back', 'menu', 'source'].map((id) => {
              const a = get(id);
              return a ? (
                <ActionButton key={id} action={a} onLongPress={handleLongPress} className={rowBtn}>
                  {iconFor(a)}
                </ActionButton>
              ) : null;
            })}
          </div>

          {colored.length > 0 && (
            <div className="flex gap-3 justify-center">
              {colored.map((a) => {
                const colorMap: Record<string, string> = {
                  red: '#e53935',
                  green: '#43a047',
                  yellow: '#fdd835',
                  blue: '#1e88e5',
                };
                const colorKey = a.id.replace(/^(red|green|blue|yellow)$/, '$1');
                return (
                  <ActionButton
                    key={a.id}
                    action={a}
                    onLongPress={handleLongPress}
                    className="h-12 w-12 m3-shape-full flex items-center justify-center"
                    label={false}
                  >
                    <span
                      className="flex items-center justify-center h-12 w-12 m3-shape-full text-white text-xs font-semibold"
                      style={{ backgroundColor: colorMap[colorKey] ?? '#888' }}
                    >
                      {a.label.charAt(0)}
                    </span>
                  </ActionButton>
                );
              })}
            </div>
          )}

          {/* Optional system commands (E-Manual, History, Smart Hub, Tools) */}
          {system.filter((a) => !['home', 'back', 'menu', 'source'].includes(a.id)).length > 0 && (
            <div className="mt-6">
              <p className="text-xs font-medium m3-on-surface-variant mb-2">Optional commands</p>
              <div className="flex gap-2 flex-wrap justify-center">
                {system
                  .filter((a) => !['home', 'back', 'menu', 'source'].includes(a.id))
                  .map((a) => (
                    <ActionButton
                      key={a.id}
                      action={a}
                      onLongPress={handleLongPress}
                      className="px-4 h-10 m3-shape-full m3-surface-high m3-on-surface text-sm"
                      label={false}
                    >
                      <span className="flex items-center gap-1.5 text-sm">
                        {iconFor(a)}
                        <span className="opacity-70">{a.label}</span>
                      </span>
                    </ActionButton>
                  ))}
              </div>
            </div>
          )}
        </>
      )}

      {/* Mapped / unsupported legend */}
      <div className="mt-6 flex gap-4 justify-center text-[11px] m3-on-surface-variant">
        <span className="flex items-center gap-1">
          <span className="inline-block h-3 w-3 m3-shape-xs m3-surface-high" /> native
        </span>
        <span className="flex items-center gap-1">
          <span className="inline-block h-3 w-3 m3-shape-xs m3-tonal-btn" /> mapped
        </span>
        <span className="flex items-center gap-1">
          <span className="inline-block h-3 w-3 m3-shape-xs" style={{ backgroundColor: 'var(--m3-outline-variant)' }} /> unsupported
        </span>
      </div>
    </div>
  );
}
