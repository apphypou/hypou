import { beforeEach, describe, expect, it, vi } from "vitest";
import { uploadItemImage } from "@/services/itemService";
const state = vi.hoisted(() => ({
  files: new Map<string, File>(), rows: [] as any[], lookupError: null as Error | null,
  writeError: null as Error | null, readbackError: null as Error | null, removeError: null as Error | null,
  commitBeforeError: false, uploadError: null as Error | null, commitUploadBeforeError: false, writeStatus: 400, deadline: vi.fn(), preview: vi.fn(async (url: string) => url),
}));
vi.mock("@/services/productAnalyticsService", () => ({ trackProductEventSafely: vi.fn() }));
vi.mock("@/lib/mediaDiagnostics", () => ({ describeMediaFile: () => ({}), logMediaDiagnostic: vi.fn(), logMediaError: vi.fn() }));
vi.mock("@/services/itemMediaService", () => ({
  storedItemMediaUrl: (bucket: string, path: string) => `http://127.0.0.1:54321/functions/v1/item-media/${bucket}/${path}`,
  previewItemMedia: state.preview,
}));
vi.mock("@/lib/fileValidation", async original => ({ ...await original<object>(), prepareImageForUpload: async (file: File) => file }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: {
  storage: { from: () => ({
    upload: async (path: string, file: File) => {
      if (!state.uploadError || state.commitUploadBeforeError) state.files.set(path, file);
      return { error: state.uploadError };
    },
    exists: async (path: string) => ({ data: state.files.has(path), error: null }),
    remove: async (paths: string[]) => { if (!state.removeError) paths.forEach(path => state.files.delete(path)); return { error: state.removeError }; },
  }) },
  from: () => ({
    select: () => {
      const filters: Record<string,unknown> = {};
      const query = {
        eq: (key: string, value: unknown) => { filters[key] = value; return query; },
        abortSignal: () => query,
        maybeSingle: async () => ({
          error: "image_url" in filters ? state.readbackError : state.lookupError,
          data: state.rows.find(row => Object.entries(filters).every(([key,value]) => row[key] === value)) ?? null,
        }),
      }; return query;
    },
    insert: (data: object) => {
      const save = async () => {
        if (!state.writeError || state.commitBeforeError) state.rows.push({id:"image",...data});
        return { data: state.writeError ? null : { id: "image", position: 0 }, error: state.writeError, status: state.writeStatus };
      };
      const saveResult = save();
      return { select: () => ({ abortSignal: (signal: AbortSignal) => { state.deadline(signal); return { single: () => saveResult }; } }) };
    },
  }),
} }));
const send = () => uploadItemImage("00000000-0000-4000-8000-000000000001","00000000-0000-4000-8000-000000000002",new File(["png"],"photo.png",{type:"image/png"}),0);
describe("item image upload recovery", () => {
  beforeEach(() => { state.preview.mockReset().mockImplementation(async url => url); state.files.clear(); state.rows=[]; state.lookupError=null; state.writeError=null; state.readbackError=null; state.removeError=null; state.commitBeforeError=false; state.uploadError=null; state.commitUploadBeforeError=false; state.writeStatus=400; state.deadline.mockClear(); });
  it("links the already uploaded photo when the upload receipt is lost", async () => {
    state.uploadError = new Error("Upload receipt lost");
    state.commitUploadBeforeError = true;
    await expect(send()).resolves.toMatchObject({ id: "image" });
    expect(state.files.size).toBe(1);
    expect(state.rows).toHaveLength(1);
  });
  it("keeps the original upload error if no stored photo is found", async () => {
    state.uploadError = new Error("Upload failed");
    await expect(send()).rejects.toBe(state.uploadError);
    expect(state.files.size).toBe(0);
    expect(state.rows).toHaveLength(0);
  });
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
    const receipt = await send(); expect(receipt).toEqual({ id: "image", imageUrl: state.rows[0].image_url, position: 0 });
    expect(state.rows).toHaveLength(1); expect(state.files.size).toBe(1);
  });
  it.each([false,true])("returns the saved image without preview signing (lost response: %s)", async lost => {
    state.preview.mockRejectedValue(new Error("Preview unavailable"));
    if (lost) { state.writeError = new Error("Lost response"); state.commitBeforeError = true; }
    await expect(send()).resolves.toMatchObject({ id: "image", imageUrl: expect.stringContaining("/item-media/item-images/") });
    expect(state.preview).not.toHaveBeenCalled();
    expect(state.rows).toHaveLength(1);
  });
  it("sets a write deadline and preserves bytes when a timed-out insert is not yet visible",async()=>{
    state.writeError=new DOMException("Timeout","TimeoutError"); state.writeStatus=0;
    await expect(send()).rejects.toBe(state.writeError);
    expect(state.deadline).toHaveBeenCalledWith(expect.any(AbortSignal));
    expect(state.rows).toHaveLength(0);
    expect(state.files.size).toBe(1);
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
