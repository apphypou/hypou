import { supabase } from '@/integrations/supabase/client';
import type { ExploreFilters } from '@/lib/exploreFilters';
import { trackProductEventSafely } from '@/services/productAnalyticsService';

export const EXPLORE_PAGE_SIZE = 30;
export async function getAvailableExploreIds(ids: string[], signal: AbortSignal) {
  const { data, error } = await supabase.from('items')
    .select('id, item_images!inner(id)')
    .in('id', ids)
    .eq('status', 'active')
    .gt('available_quantity', 0)
    .abortSignal(signal);
  if (error) throw error;
  return data.map(item => item.id);
}

export async function getAdaptiveExploreItems(userId: string, filters: ExploreFilters, excluded: string[] = [], revisit = false, signal = AbortSignal.timeout(8000)) {
  const { data, error } = await supabase.rpc('adaptive_feed', {
    p_user_id: userId, p_limit: EXPLORE_PAGE_SIZE, p_excluded: excluded,
    p_filters: { categories: filters.categories, min: filters.valueRange[0], max: filters.valueRange[1], revisit },
  }).abortSignal(signal);
  if (error) throw error;
  const page = data as unknown as { items: any[]; expanded: boolean; location_known: boolean; has_more: boolean };
  if (!page || !Array.isArray(page.items)) throw new Error('Não foi possível carregar as recomendações.');
  const ids = page.items.map(item => item.id);
  const owners = [...new Set(page.items.map(item => item.user_id))];
  const [images, videos, profiles] = ids.length ? await Promise.all([
    supabase.from('item_images').select('id,item_id,image_url,position,focal_x,focal_y,focal_scale').in('item_id', ids).order('position').abortSignal(signal),
    supabase.from('item_videos').select('id,item_id,video_url,thumbnail_url').in('item_id', ids).abortSignal(signal),
    supabase.from('public_profiles').select('user_id,display_name,avatar_url,location').in('user_id', owners).abortSignal(signal),
  ]) : [{ data: [], error: null }, { data: [], error: null }, { data: [], error: null }];
  if (images.error || videos.error || profiles.error) throw images.error || videos.error || profiles.error;
  const profileMap = new Map((profiles.data || []).map(p => [p.user_id, p]));
  const items = page.items.map(item => ({ ...item,
    item_images: (images.data || []).filter(image => image.item_id === item.id),
    item_videos: (videos.data || []).filter(video => video.item_id === item.id),
    profiles: profileMap.get(item.user_id) || {},
    matched_own_item: item.matched_item_id ? { id: item.matched_item_id, name: item.matched_item_name, image_url: item.matched_item_image } : null,
  }));
  trackProductEventSafely('feed_loaded', userId, {
    item_count: items.length, owner_count: owners.length, expanded: page.expanded,
    location_known: page.location_known, page_depth: excluded.length,
    nearby_count: items.filter(item => item.distance_km !== null && item.distance_km <= 25).length,
  });
  return { ...page, items };
}
