import { beforeEach, describe, expect, it, vi } from "vitest";
import { uploadItemImage } from "@/services/itemService";
const state = vi.hoisted(() => ({
  files: new Map<string, File>(), rows: [] as any[], lookupError: null as Error | null,
  writeError: null as Error | null, readbackError: null as Error | null, removeError: null as Error | null,
  commitBeforeError: false,
}));
vi.mock("@/services/productAnalyticsService", () => ({ trackProductEventSafely: vi.fn() }));
vi.mock("@/lib/mediaDiagnostics", () => ({ describeMediaFile: () => ({}), logMediaDiagnostic: vi.fn(), logMediaError: vi.fn() }));
vi.mock("@/services/itemMediaService", () => ({
  storedItemMediaUrl: (bucket: string, path: string) => `http://127.0.0.1:54321/functions/v1/item-media/${bucket}/${path}`,
  previewItemMedia: async (url: string) => url,
}));
vi.mock("@/lib/fileValidation", async original => ({ ...await original<object>(), prepareImageForUpload: async (file: File) => file }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: {
  storage: { from: () => ({
    upload: async (path: string, file: File) => { state.files.set(path,file); return { error: null }; },
    remove: async (paths: string[]) => { if (!state.removeError) paths.forEach(path => state.files.delete(path)); return { error: state.removeError }; },
  }) },
  from: () => ({
    select: () => {
      const filters: Record<string,unknown> = {};
      const query = {
        eq: (key: string, value: unknown) => { filters[key] = value; return query; },
        maybeSingle: async () => ({
          error: "image_url" in filters ? state.readbackError : state.lookupError,
          data: state.rows.find(row => Object.entries(filters).every(([key,value]) => row[key] === value)) ?? null,
        }),
      }; return query;
    },
    insert: async (data: object) => {
      if (!state.writeError || state.commitBeforeError) state.rows.push({id:"image",...data});
      return { error: state.writeError };
    },
  }),
} }));
const send = () => uploadItemImage("00000000-0000-4000-8000-000000000001","00000000-0000-4000-8000-000000000002",new File(["png"],"photo.png",{type:"image/png"}),0);
describe("item image upload recovery", () => {
  beforeEach(() => { state.files.clear(); state.rows=[]; state.lookupError=null; state.writeError=null; state.readbackError=null; state.removeError=null; state.commitBeforeError=false; });
  it("removes a fresh upload when the lookup fails before any database write",async()=>{
    state.lookupError=new Error("Lookup unavailable"); await expect(send()).rejects.toBe(state.lookupError);
    expect(state.files.size).toBe(0); expect(state.rows).toHaveLength(0);
  });
  it("removes an unreferenced upload after a rejected database write",async()=>{
    state.writeError=new Error("Database rejected image"); await expect(send()).rejects.toBe(state.writeError);
    expect(state.files.size).toBe(0); expect(state.rows).toHaveLength(0);
  });
  it("recovers a committed write with a lost response without deleting the saved photo",async()=>{
    state.writeError=new Error("Lost response"); state.commitBeforeError=true;
    const url = await send(); expect(url).toBe(state.rows[0].image_url);
    expect(state.rows).toHaveLength(1); expect(state.files.size).toBe(1);
  });
  it("retains bytes when readback cannot determine whether the write committed",async()=>{
    state.writeError=new Error("Lost response"); state.readbackError=new Error("Readback unavailable"); state.commitBeforeError=true;
    await expect(send()).rejects.toBe(state.writeError); expect(state.files.size).toBe(1); expect(state.rows).toHaveLength(1);
  });
  it("does not hide the original failure when storage cleanup fails",async()=>{
    state.lookupError=new Error("Lookup unavailable"); state.removeError=new Error("Storage unavailable");
    await expect(send()).rejects.toBe(state.lookupError); expect(state.files.size).toBe(1);
  });
});
