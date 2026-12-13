export type Support = 'native' | 'mapped' | 'unsupported';

export interface RemoteAction {
  id: string;
  label: string;
  category:
    | 'navigation'
    | 'power'
    | 'volume'
    | 'channels'
    | 'media'
    | 'system'
    | 'numeric'
    | 'colored';
  icon?: string;
  support: Support;
  repeatable: boolean;
  requiresLongPress?: boolean;
}

export type DriverStatus = 'supported' | 'experimental' | 'investigation' | 'discovery-only';

export type StageResult = 'pass' | 'warn' | 'fail' | 'skip';

export interface DiagnosticsStage {
  id: number;
  label: string;
  result: StageResult;
  detail: string;
}

export interface DriverSpec {
  key: string;
  name: string;
  brand: string;
  os: string;
  status: DriverStatus;
  transport: string[];
  ports: string[];
  pairing: string;
  notes: string;
  optionalFallback?: string;
  diagnostics: Array<{ label: string; result: StageResult; detail: string }>;
}

export interface RemoteProfile {
  id: string;
  name: string;
  brand: string;
  driver_key: string;
  model: string | null;
  ip_address: string | null;
  layout: 'compact' | 'classic';
  connection_state: 'disconnected' | 'connecting' | 'connected' | 'error';
  diagnostics: DiagnosticsStage[];
  paired: boolean;
  notes: string | null;
  created_at: string;
}

export type ProfileInput = Omit<RemoteProfile, 'id' | 'created_at'>;

export interface LogEntry {
  id: number;
  action: string;
  driver: string;
  result: 'sent' | 'mapped' | 'blocked';
  detail: string;
}
