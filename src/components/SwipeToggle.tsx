import { useRef, useCallback, useEffect, useState } from "react";
import { type MotionValue, useMotionValueEvent } from "framer-motion";
import { ArrowsClockwise as Repeat, Handshake } from "@phosphor-icons/react";

interface SwipeToggleProps {
  onSwipe: (direction: "like" | "dislike") => void;
  disabled?: boolean;
  dragProgress?: MotionValue<number>;
}

const MAX_DRAG = 80;
const CENTER = MAX_DRAG / 2;
const SNAP_THRESHOLD = 20;

const SwipeToggle = ({ onSwipe, disabled, dragProgress }: SwipeToggleProps) => {
  const isDragging = useRef(false);
  const startX = useRef(0);
  const basePos = useRef(CENTER);
  const [position, setPosition] = useState(CENTER);
  const [animating, setAnimating] = useState(false);
  const [snapping, setSnapping] = useState(false);
  const externalDriving = useRef(false);

  const rightProgress = Math.max(0, (position - CENTER) / (MAX_DRAG - CENTER));
  const leftProgress = Math.max(0, (CENTER - position) / CENTER);
  const neutralOpacity = Math.max(0, 1 - (leftProgress + rightProgress) * 8);

  const knobCx = 50 + position;
  const radialCxPercent = ((knobCx - 10) / 160) * 100;

  useMotionValueEvent(dragProgress ?? null as any, "change", (v: number) => {
    if (!dragProgress) return;
    if (isDragging.current) return;
    const mapped = CENTER + (v / 150) * CENTER;
    const clamped = Math.max(0, Math.min(MAX_DRAG, mapped));
    externalDriving.current = true;
    setAnimating(false);
    setPosition(clamped);
  });

  useEffect(() => {
    if (!dragProgress) return;
    const unsub = dragProgress.on("change", (v: number) => {
      if (externalDriving.current && Math.abs(v) < 1 && !isDragging.current) {
        externalDriving.current = false;
        setAnimating(true);
        setPosition(CENTER);
      }
    });
    return unsub;
  }, [dragProgress]);

  const handlePointerDown = useCallback((e: React.PointerEvent) => {
    if (disabled) return;
    isDragging.current = true;
    externalDriving.current = false;
    startX.current = e.clientX;
    basePos.current = position;
    setAnimating(false);
    (e.target as HTMLElement).setPointerCapture?.(e.pointerId);
  }, [disabled, position]);

  const handlePointerMove = useCallback((e: React.PointerEvent) => {
    if (!isDragging.current) return;
    const walk = e.clientX - startX.current;
    const newPos = Math.max(0, Math.min(MAX_DRAG, basePos.current + walk * 0.8));
    setPosition(newPos);
  }, []);

  const handlePointerUp = useCallback(() => {
    if (!isDragging.current) return;
    isDragging.current = false;
    setAnimating(true);

    if (position > MAX_DRAG - SNAP_THRESHOLD) {
      setPosition(MAX_DRAG);
      setSnapping(true);
      setTimeout(() => {
        setSnapping(false);
        onSwipe("like");
        setAnimating(true);
        setPosition(CENTER);
      }, 300);
    } else if (position < SNAP_THRESHOLD) {
      setPosition(0);
      setSnapping(true);
      setTimeout(() => {
        setSnapping(false);
        onSwipe("dislike");
        setAnimating(true);
        setPosition(CENTER);
      }, 300);
    } else {
      setPosition(CENTER);
    }
  }, [position, onSwipe]);

  const transitionStyle = animating
    ? "all 0.3s cubic-bezier(0.4, 0, 0.2, 1)"
    : "none";

  const knobScale = snapping ? 1.15 : 1;

  // Determine stroke color: cyan (primary) when neutral, red/green when dragging
  const knobStroke =
    leftProgress > 0.05
      ? `rgba(231, 85, 69, ${leftProgress})`
      : rightProgress > 0.05
        ? `rgba(75, 204, 107, ${rightProgress})`
        : "hsl(var(--primary))";

  const knobStrokeWidth = leftProgress > 0.05 || rightProgress > 0.05 ? 4 : 2.5;

    return (
      <div
        className="select-none rounded-full relative"
        style={{ touchAction: "none", cursor: disabled ? "default" : "grab" }}
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        onPointerUp={handlePointerUp}
        onPointerCancel={handlePointerUp}
      >
        <svg viewBox="0 0 180 100" width="140" height="78" xmlns="http://www.w3.org/2000/svg">
        <defs>
          <radialGradient id="st-redRadial" cx={`${radialCxPercent}%`} cy="50%" r="60%">
            <stop offset="0%" stopColor="#E75545" stopOpacity="1" />
            <stop offset="100%" stopColor="#E75545" stopOpacity="0" />
          </radialGradient>
          <radialGradient id="st-greenRadial" cx={`${radialCxPercent}%`} cy="50%" r="60%">
            <stop offset="0%" stopColor="#4BCC6B" stopOpacity="1" />
            <stop offset="100%" stopColor="#4BCC6B" stopOpacity="0" />
          </radialGradient>
          <filter id="st-shadowBg" x="-10%" y="-10%" width="120%" height="120%">
            <feDropShadow dx="0" dy="5" stdDeviation="5" floodColor="#000000" floodOpacity="0.15" />
          </filter>
          <filter id="st-shadowKnob" x="-20%" y="-20%" width="140%" height="140%">
            <feDropShadow dx="0" dy="4" stdDeviation="4" floodColor="#000000" floodOpacity="0.2" />
          </filter>
        </defs>

        {/* Pill background — liquid glass */}
        <rect
          x="10" y="10" width="160" height="80" rx="40"
          fill="transparent"
          stroke="none"
        />

        {/* Red radial glow (left drag) */}
        <rect
          x="10" y="10" width="160" height="80" rx="40"
          fill="url(#st-redRadial)"
          opacity={leftProgress}
          style={{ transition: transitionStyle }}
        />

        {/* Green radial glow (right drag) */}
        <rect
          x="10" y="10" width="160" height="80" rx="40"
          fill="url(#st-greenRadial)"
          opacity={rightProgress}
          style={{ transition: transitionStyle }}
        />

        {/* Knob */}
        <g
          transform={`translate(${position}, 0)`}
          style={{ transition: transitionStyle }}
        >
          <g
            transform={`translate(50, 50) scale(${knobScale}) translate(-50, -50)`}
            style={{ transition: "transform 0.15s ease-out" }}
          >
            <circle
              cx="50" cy="50" r="38"
              fill="transparent"
              stroke="none"
              style={{ transition: transitionStyle }}
            />

          </g>
        </g>
      </svg>

      {/* Botões fixos — Flopou (Repeat) e Hypou (Handshake) sempre visíveis e clicáveis */}
      {(() => {
        const iconSize = 24;
        const svgWidth = 140;
        const leftCenter = 50 * (svgWidth / 180); // posição 0
        const rightCenter = 130 * (svgWidth / 180); // posição MAX_DRAG
        const topPx = 39 - iconSize / 2;
        const baseOpacity = 0.55;
        const leftOpacity = Math.min(1, baseOpacity + leftProgress * 0.45);
        const rightOpacity = Math.min(1, baseOpacity + rightProgress * 0.45);
        const leftScaleBtn = 1 + leftProgress * 0.15;
        const rightScaleBtn = 1 + rightProgress * 0.15;
        const stopDrag = (e: React.PointerEvent) => e.stopPropagation();
        return (
          <>
            <button
              type="button"
              aria-label="Flopou"
              disabled={disabled}
              onPointerDown={stopDrag}
              onPointerMove={stopDrag}
              onPointerUp={stopDrag}
              onClick={(e) => { e.stopPropagation(); if (!disabled) onSwipe("dislike"); }}
              className="absolute flex items-center justify-center active:scale-90"
              style={{
                top: topPx - 4,
                left: leftCenter - iconSize / 2 - 4,
                width: iconSize + 8,
                height: iconSize + 8,
                opacity: leftOpacity,
                transform: `scale(${leftScaleBtn})`,
                transition: "opacity 0.2s, transform 0.2s",
                color: "hsl(var(--danger))",
                background: "transparent",
                border: "none",
                cursor: disabled ? "default" : "pointer",
              }}
            >
              <Repeat size={iconSize} weight="bold" />
            </button>
            <button
              type="button"
              aria-label="Hypou"
              disabled={disabled}
              onPointerDown={stopDrag}
              onPointerMove={stopDrag}
              onPointerUp={stopDrag}
              onClick={(e) => { e.stopPropagation(); if (!disabled) onSwipe("like"); }}
              className="absolute flex items-center justify-center active:scale-90"
              style={{
                top: topPx - 4,
                left: rightCenter - iconSize / 2 - 4,
                width: iconSize + 8,
                height: iconSize + 8,
                opacity: rightOpacity,
                transform: `scale(${rightScaleBtn})`,
                transition: "opacity 0.2s, transform 0.2s",
                color: "hsl(var(--success))",
                background: "transparent",
                border: "none",
                cursor: disabled ? "default" : "pointer",
              }}
            >
              <Handshake size={iconSize} weight="bold" />
            </button>
          </>
        );
      })()}
    </div>
  );
};

export default SwipeToggle;
