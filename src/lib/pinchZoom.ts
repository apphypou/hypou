type TouchPoint = { clientX: number; clientY: number };
export type ImageZoom = { scale: number; x: number; y: number };
type Bounds = { left: number; top: number; width: number; height: number };

const midpoint = (a: TouchPoint, b: TouchPoint) => ({
  x: (a.clientX + b.clientX) / 2,
  y: (a.clientY + b.clientY) / 2,
});
const distance = (a: TouchPoint, b: TouchPoint) => Math.hypot(b.clientX - a.clientX, b.clientY - a.clientY);

export const clampZoomPan = (value: number, size: number, scale: number, origin = 0.5) => {
  const extra = size * (scale - 1);
  return Math.min(extra * origin, Math.max(-extra * (1 - origin), value));
};

export function startPinch(
  first: TouchPoint, second: TouchPoint, zoom: ImageZoom, bounds: Bounds,
  origin = { x: 0.5, y: 0.5 },
) {
  return {
    distance: Math.max(1, distance(first, second)),
    zoom: { ...zoom },
    midpoint: midpoint(first, second),
    origin: { x: bounds.left + bounds.width * origin.x, y: bounds.top + bounds.height * origin.y },
    originFraction: origin,
    bounds,
  };
}

export type PinchGesture = ReturnType<typeof startPinch>;

export function zoomAtPinch(start: PinchGesture, first: TouchPoint, second: TouchPoint, maxScale: number): ImageZoom {
  const scale = Math.min(maxScale, Math.max(1, start.zoom.scale * distance(first, second) / start.distance));
  const ratio = scale / start.zoom.scale;
  const center = midpoint(first, second);
  // Keep the same image point under the fingers as both distance and midpoint move.
  const x = center.x - start.origin.x - (start.midpoint.x - start.origin.x - start.zoom.x) * ratio;
  const y = center.y - start.origin.y - (start.midpoint.y - start.origin.y - start.zoom.y) * ratio;
  return {
    scale,
    x: clampZoomPan(x, start.bounds.width, scale, start.originFraction.x),
    y: clampZoomPan(y, start.bounds.height, scale, start.originFraction.y),
  };
}
