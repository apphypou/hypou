import { confirmStorageUpload } from "@/lib/storageUploadReceipt";
import { supabase } from "@/integrations/supabase/client";
import { validateImageFile, prepareImageForUpload } from "@/lib/fileValidation";

interface ProfileUpdate {
  display_name?: string;
  location?: string | null;
  avatar_url?: string;
  onboarding_completed?: boolean;
  product_tour_completed_at?: string | null;
  bio?: string | null;
  latitude?: number | null;
  longitude?: number | null;
  phone?: string | null;
}

export const updateProfile = async (userId: string, data: ProfileUpdate) => {
  if (data.display_name !== undefined && (!data.display_name.trim() || data.display_name.trim().length > 80)) throw new Error("Informe um nome de até 80 caracteres.");
  if ((data.bio?.length ?? 0) > 500) throw new Error("A bio deve ter até 500 caracteres.");
  if (data.display_name !== undefined) data = { ...data, display_name: data.display_name.trim() };
  const profiles = supabase.from("profiles");
  // Partial writes must not trigger INSERT validation for a missing display name.
  const write = data.display_name === undefined
    ? profiles.update(data).eq("user_id", userId)
    : profiles.upsert({ user_id: userId, ...data }, { onConflict: "user_id" });
  const { data: persistedProfile, error, status } = await write
    .select("*")
    .abortSignal(AbortSignal.timeout(8000))
    .single();
  if ((error || !persistedProfile) && (data.avatar_url || status === 0 || status >= 500)) {
    const requested = Object.entries(data).filter(([, value]) => value !== undefined);
    // A lost response does not tell us whether the write committed.
    try {
      const { data: saved, error: readError } = await profiles.select("*")
        .eq("user_id", userId).abortSignal(AbortSignal.timeout(5000)).single();
      if (!readError && saved && requested.length > 0 && requested.every(([field, value]) =>
        saved[field as keyof ProfileUpdate] === value
      )) return saved;
    } catch {
      // Preserve the original write failure when readback is unavailable.
    }
  }
  if (error) throw error;
  if (!persistedProfile) throw new Error("Não foi possível salvar o perfil.");
  return persistedProfile;
};

export const uploadAvatar = async (userId: string, file: File): Promise<string> => {
  const validationError = validateImageFile(file);
  if (validationError) throw new Error(validationError);
  const finalFile = await prepareImageForUpload(file);

  const ext = finalFile.type === "image/jpeg" ? "jpg" : finalFile.type.split("/")[1];
  const path = `${userId}/avatar-${crypto.randomUUID()}.${ext}`;

  const { error } = await supabase.storage
    .from("avatars")
    .upload(path, finalFile, { upsert: false, contentType: finalFile.type });
  if (error) await confirmStorageUpload("avatars", path, error);

  const { data } = supabase.storage.from("avatars").getPublicUrl(path);
  return data.publicUrl;
};

export const getUserCategories = async (userId: string) => {
  const { data, error } = await supabase.from("user_categories")
    .select("category").eq("user_id", userId)
    .abortSignal(AbortSignal.timeout(5000));
  if (error) throw error;
  return (data || []).map((row) => row.category);
};

export const saveUserCategories = async (userId: string, categories: string[]) => {
  const { error, status } = await supabase.rpc("replace_user_categories", {
    p_user_id: userId,
    p_categories: categories,
  }).abortSignal(AbortSignal.timeout(8000));
  if (!error) return;
  if (status === 0 || status >= 500) {
    try {
      const saved = await getUserCategories(userId);
      const requested = new Set(categories);
      if (saved.length === requested.size && saved.every((category) => requested.has(category))) return;
    } catch {
      // Keep the original error if the saved preferences cannot be confirmed.
    }
  }
  throw error;
};

export const getProfile = async (userId: string) => {
  const { data, error } = await supabase
    .from("profiles")
    .select("*")
    .eq("user_id", userId)
    .single();
  if (error) throw error;
  return data;
};

export const getProfileCompletedTrades = async (userId: string) => {
  const { data, error } = await supabase.rpc("get_profile_completed_trades", { p_user_id: userId })
    .abortSignal(AbortSignal.timeout(8000));
  if (error) throw error;
  return data;
};
