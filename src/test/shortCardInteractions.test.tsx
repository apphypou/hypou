import { act, cleanup, fireEvent, render } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import ShortCard from "@/components/ShortCard";
const api = vi.hoisted(() => ({ toggleLike: vi.fn(), incrementView: vi.fn() }));
vi.mock("@/services/videoService", () => api);
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: { id: "viewer" } }) }));
vi.mock("react-router-dom", () => ({ useNavigate: () => vi.fn() }));
const video = { id: "video", item_id: "item", user_id: "owner", video_url: "clip.mp4", thumbnail_url: null, view_count: 0, like_count: 0, created_at: "", item: null, profile: null, liked_by_me: false };
beforeEach(() => {
  vi.useFakeTimers(); api.toggleLike.mockReset(); api.incrementView.mockResolvedValue(undefined);
  vi.spyOn(HTMLMediaElement.prototype, "play").mockResolvedValue(undefined);
  vi.spyOn(HTMLMediaElement.prototype, "pause").mockImplementation(() => {});
  vi.spyOn(HTMLMediaElement.prototype, "paused", "get").mockReturnValue(false);
});
afterEach(() => { cleanup(); vi.useRealTimers(); vi.restoreAllMocks(); });
const doubleTap = async (el: Element) => {
  fireEvent.click(el); fireEvent.click(el);
  await act(async () => { await vi.advanceTimersByTimeAsync(350); });
};
it("toggles both ways with consecutive double taps using the latest state", async () => {
  api.toggleLike.mockResolvedValueOnce(true).mockResolvedValueOnce(false);
  const update = vi.fn(), view = render(<ShortCard video={video} isVisible onLikeUpdate={update} />);
  await doubleTap(view.container.querySelector("video")!);
  expect(update).toHaveBeenLastCalledWith("video", true, 1);
  await doubleTap(view.container.querySelector("video")!);
  expect(update).toHaveBeenLastCalledWith("video", false, 0);
});
it("does not pause playback when the same taps are recognized as a like gesture", async () => {
  api.toggleLike.mockResolvedValue(true);
  const view = render(<ShortCard video={video} isVisible />);
  await doubleTap(view.container.querySelector("video")!);
  expect(HTMLMediaElement.prototype.pause).not.toHaveBeenCalled();
});
it("allows only one like request at a time and honors the server result", async () => {
  let resolve!: (liked: boolean) => void;
  api.toggleLike.mockReturnValue(new Promise<boolean>(r => { resolve = r; }));
  const update = vi.fn(), view = render(<ShortCard video={video} isVisible onLikeUpdate={update} />);
  const button = [...view.container.querySelectorAll("button")].find(x => x.textContent === "0")!;
  fireEvent.click(button); fireEvent.click(button);
  expect(api.toggleLike).toHaveBeenCalledTimes(1);
  await act(async () => resolve(false));
  expect(update).toHaveBeenLastCalledWith("video", false, 0);
  expect(button).not.toBeDisabled();
});
it("recovers from a failed request without leaving the like locked", async () => {
  api.toggleLike.mockRejectedValueOnce(new Error("timeout")).mockResolvedValueOnce(true);
  const update = vi.fn(), view = render(<ShortCard video={video} isVisible onLikeUpdate={update} />);
  const button = [...view.container.querySelectorAll("button")].find(x => x.textContent === "0")!;
  await act(async () => fireEvent.click(button));
  expect(button).not.toBeDisabled();
  await act(async () => fireEvent.click(button));
  expect(update).toHaveBeenLastCalledWith("video", true, 1);
});

it("keeps a single tap as playback control and cancels a pending tap on exit", async () => {
  const view = render(<ShortCard video={video} isVisible />);
  fireEvent.click(view.container.querySelector("video")!);
  await act(async () => { await vi.advanceTimersByTimeAsync(350); });
  expect(HTMLMediaElement.prototype.pause).toHaveBeenCalledTimes(1);
  expect(api.toggleLike).not.toHaveBeenCalled();
  vi.mocked(HTMLMediaElement.prototype.pause).mockClear();
  fireEvent.click(view.container.querySelector("video")!);
  view.unmount();
  await vi.advanceTimersByTimeAsync(350);
  expect(HTMLMediaElement.prototype.pause).not.toHaveBeenCalled();
});
