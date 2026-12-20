import { supabase } from "@/integrations/supabase/client";

export async function confirmStorageUpload(bucket: string, path: string, uploadError: unknown) {
  const saved = await supabase.storage.from(bucket).exists(path).catch(() => null);
  if (!saved?.data || saved.error) throw uploadError;
}
