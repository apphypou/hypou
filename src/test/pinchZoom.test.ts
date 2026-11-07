import { describe, expect, it } from "vitest";
import { startPinch, zoomAtPinch } from "@/lib/pinchZoom";

const point = (clientX: number, clientY: number) => ({ clientX, clientY });
const bounds = { left: 16, top: 80, width: 360, height: 500 };

describe("pinch zoom geometry", () => {
  it.each([[100, 200], [270, 200], [100, 430], [270, 430]])("preserves the touched image point at %s,%s across repeated pinches", (x, y) => {
    const original = { scale: 1, x: 0, y: 0 };
    const start = startPinch(point(x - 20, y), point(x + 20, y), original, bounds);
    const zoom = zoomAtPinch(start, point(x - 30, y + 10), point(x + 50, y + 10), 4);
    const localX = x - (bounds.left + bounds.width / 2);
    const localY = y - (bounds.top + bounds.height / 2);
    expect(bounds.left + bounds.width / 2 + zoom.x + localX * zoom.scale).toBeCloseTo(x + 10);
    expect(bounds.top + bounds.height / 2 + zoom.y + localY * zoom.scale).toBeCloseTo(y + 10);
    const next = startPinch(point(x - 30, y + 10), point(x + 50, y + 10), zoom, bounds);
    const again = zoomAtPinch(next, point(x - 50, y + 10), point(x + 70, y + 10), 4);
    expect(bounds.left + bounds.width / 2 + again.x + localX * again.scale).toBeCloseTo(x + 10);
    expect(bounds.top + bounds.height / 2 + again.y + localY * again.scale).toBeCloseTo(y + 10);
  });

  it("clamps zoom and pan at the image edges and recenters at 1x", () => {
    const start = startPinch(point(170, 330), point(210, 330), { scale: 1, x: 0, y: 0 }, bounds);
    const zoom = zoomAtPinch(start, point(-1000, 3000), point(-500, 3000), 4);
    expect(zoom.scale).toBe(4);
    expect(Math.abs(zoom.x)).toBeLessThanOrEqual(bounds.width * 1.5);
    expect(Math.abs(zoom.y)).toBeLessThanOrEqual(bounds.height * 1.5);
    expect(zoomAtPinch(start, point(190, 330), point(190, 330), 4)).toEqual({ scale: 1, x: 0, y: 0 });
  });

  it("handles coincident starting fingers without invalid transforms", () => {
    const start = startPinch(point(190, 330), point(190, 330), { scale: 1, x: 0, y: 0 }, bounds);
    const zoom = zoomAtPinch(start, point(180, 330), point(200, 330), 4);
    expect(Object.values(zoom).every(Number.isFinite)).toBe(true);
  });

  it("preserves a corner pinch when a saved crop has an off-center transform origin", () => {
    const start = startPinch(point(320, 130), point(360, 130), { scale: 1, x: 0, y: 0 }, bounds, { x: 0.2, y: 0.8 });
    const zoom = zoomAtPinch(start, point(300, 130), point(380, 130), 4);
    expect(start.origin.x + zoom.x + (340 - start.origin.x) * zoom.scale).toBeCloseTo(340);
    expect(start.origin.y + zoom.y + (130 - start.origin.y) * zoom.scale).toBeCloseTo(130);
  });
});
