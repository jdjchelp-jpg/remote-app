import { createClient } from '@supabase/supabase-js';

const url = import.meta.env.VITE_SUPABASE_URL as string | undefined;
const anonKey = import.meta.env.VITE_SUPABASE_ANON_KEY as string | undefined;

// The web remote should still render when it is run locally without Supabase.
// Configure VITE_SUPABASE_URL and VITE_SUPABASE_ANON_KEY to enable cloud profiles.
let supabase: any;

if (url && anonKey) {
  supabase = createClient(url, anonKey);
} else {
  const offlineQuery = {
    select: () => offlineQuery,
    order: async () => ({ data: [], error: null }),
    insert: () => offlineQuery,
    update: () => offlineQuery,
    delete: () => offlineQuery,
    eq: () => offlineQuery,
    maybeSingle: async () => ({ data: null, error: new Error('Cloud profiles are disabled in offline mode') }),
  };

  supabase = {
    from: () => offlineQuery,
  };
}

export { supabase };
