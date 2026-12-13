import type { RemoteAction, Support } from './types';

interface ActionDef {
  id: string;
  label: string;
  category: RemoteAction['category'];
  icon?: string;
  physical: boolean;
  repeatable: boolean;
  requiresLongPress?: boolean;
}

// `physical` = a real button on most remotes. Non-physical entries (E-Manual,
// History, Smart Hub, Tools, A/B/C/D, Channel List, Guide) are optional
// commands: native on some drivers, mapped elsewhere, unsupported on many.
const DEFS: ActionDef[] = [
  { id: 'power', label: 'Power', category: 'power', physical: true, repeatable: false, requiresLongPress: true },
  { id: 'volume_up', label: 'Volume Up', category: 'volume', physical: true, repeatable: true },
  { id: 'volume_down', label: 'Volume Down', category: 'volume', physical: true, repeatable: true },
  { id: 'mute', label: 'Mute', category: 'volume', physical: true, repeatable: false },
  { id: 'channel_up', label: 'Channel Up', category: 'channels', physical: true, repeatable: true },
  { id: 'channel_down', label: 'Channel Down', category: 'channels', physical: true, repeatable: true },
  { id: 'channel_list', label: 'Channel List', category: 'channels', physical: false, repeatable: false },
  { id: 'guide', label: 'Guide', category: 'channels', physical: false, repeatable: false },
  { id: 'home', label: 'Home', category: 'navigation', physical: true, repeatable: false },
  { id: 'back', label: 'Back', category: 'navigation', physical: true, repeatable: true },
  { id: 'dpad_up', label: 'Up', category: 'navigation', physical: true, repeatable: true },
  { id: 'dpad_down', label: 'Down', category: 'navigation', physical: true, repeatable: true },
  { id: 'dpad_left', label: 'Left', category: 'navigation', physical: true, repeatable: true },
  { id: 'dpad_right', label: 'Right', category: 'navigation', physical: true, repeatable: true },
  { id: 'dpad_center', label: 'Select', category: 'navigation', physical: true, repeatable: false },
  { id: 'menu', label: 'Menu', category: 'system', physical: true, repeatable: false },
  { id: 'smart_hub', label: 'Smart Hub', category: 'system', physical: false, repeatable: false },
  { id: 'tools', label: 'Tools', category: 'system', physical: false, repeatable: false },
  { id: 'e_manual', label: 'E-Manual', category: 'system', physical: false, repeatable: false },
  { id: 'history', label: 'History', category: 'system', physical: false, repeatable: false },
  { id: 'source', label: 'Source', category: 'system', physical: true, repeatable: false },
  { id: 'play_pause', label: 'Play/Pause', category: 'media', physical: true, repeatable: false },
  { id: 'stop', label: 'Stop', category: 'media', physical: true, repeatable: false },
  { id: 'rewind', label: 'Rewind', category: 'media', physical: true, repeatable: false },
  { id: 'forward', label: 'Fast Forward', category: 'media', physical: true, repeatable: false },
  { id: 'red', label: 'A / Red', category: 'colored', physical: false, repeatable: false },
  { id: 'green', label: 'B / Green', category: 'colored', physical: false, repeatable: false },
  { id: 'blue', label: 'C / Blue', category: 'colored', physical: false, repeatable: false },
  { id: 'yellow', label: 'D / Yellow', category: 'colored', physical: false, repeatable: false },
];

export const ACTIONS: RemoteAction[] = DEFS.map((d) => ({
  id: d.id,
  label: d.label,
  category: d.category,
  icon: d.icon,
  support: 'native',
  repeatable: d.repeatable,
  requiresLongPress: d.requiresLongPress,
}));

export const IS_PHYSICAL: Record<string, boolean> = Object.fromEntries(
  DEFS.map((d) => [d.id, d.physical])
);

// Per-driver support matrix. Entries not listed for a driver fall back to
// 'mapped' for optional (non-physical) commands and 'native' for physical ones.
const UNSUPPORTED: Record<string, string[]> = {
  'samsung-tizen': ['e_manual', 'history'],
  'samsung-legacy': ['e_manual', 'history', 'smart_hub', 'tools'],
  androidtv: ['e_manual', 'history', 'channel_list', 'guide', 'tools'],
  'fireos-lan': ['e_manual', 'history', 'channel_list', 'guide', 'tools', 'red', 'green', 'blue', 'yellow'],
  'fireos-adb': ['e_manual', 'history', 'channel_list', 'guide', 'tools'],
  vega: ['e_manual', 'history', 'smart_hub', 'tools', 'channel_list', 'guide', 'red', 'green', 'blue', 'yellow'],
  sony: ['e_manual', 'history', 'smart_hub'],
  lg: ['e_manual', 'history', 'tools', 'red', 'green', 'blue', 'yellow'],
  appletv: ['e_manual', 'history', 'channel_list', 'guide', 'volume_up', 'volume_down', 'mute', 'channel_up', 'channel_down', 'red', 'green', 'blue', 'yellow'],
  roku: ['e_manual', 'history', 'smart_hub', 'tools', 'guide', 'red', 'green', 'blue', 'yellow'],
  vizio: ['e_manual', 'history', 'smart_hub', 'tools'],
};

const MAPPED: Record<string, string[]> = {
  'samsung-tizen': ['smart_hub', 'tools', 'channel_list', 'guide', 'red', 'green', 'blue', 'yellow'],
  'samsung-legacy': ['channel_list', 'guide', 'red', 'green', 'blue', 'yellow'],
  androidtv: ['smart_hub'],
  'fireos-lan': [],
  'fireos-adb': [],
  vega: [],
  sony: ['tools', 'channel_list', 'guide', 'red', 'green', 'blue', 'yellow'],
  lg: ['smart_hub', 'channel_list', 'guide'],
  appletv: [],
  roku: ['channel_list'],
  vizio: ['channel_list', 'guide', 'red', 'green', 'blue', 'yellow'],
};

export function supportFor(driverKey: string, actionId: string): Support {
  const unsupported = UNSUPPORTED[driverKey] ?? [];
  if (unsupported.includes(actionId)) return 'unsupported';
  if (IS_PHYSICAL[actionId]) return 'native';
  const mapped = MAPPED[driverKey] ?? [];
  if (mapped.includes(actionId)) return 'mapped';
  return IS_PHYSICAL[actionId] ? 'native' : 'unsupported';
}

export function actionsFor(driverKey: string, includeUnsupported = false): RemoteAction[] {
  return ACTIONS.map((a) => ({
    ...a,
    support: supportFor(driverKey, a.id),
  })).filter((a) => includeUnsupported || a.support !== 'unsupported');
}
