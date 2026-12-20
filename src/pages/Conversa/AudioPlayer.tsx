import { Play, Pause } from "@phosphor-icons/react";
import { useEffect, useRef, useState } from "react";

interface AudioPlayerProps {
  src: string | null;
  onRetry?: () => Promise<unknown>;
  mine?: boolean;
}

const formatTime = (s: number) => {
  if (!isFinite(s) || s < 0) s = 0;
  const m = Math.floor(s / 60);
  const sec = Math.floor(s % 60).toString().padStart(2, "0");
  return `${m}:${sec}`;
};

// Fix duration for WebM/Opus blobs that report Infinity (Chrome MediaRecorder bug)
const fixDuration = (audio: HTMLAudioElement): Promise<number> =>
  new Promise((resolve) => {
    if (isFinite(audio.duration) && audio.duration > 0) {
      resolve(audio.duration);
      return;
    }
    let done = false;
    const finish = (d: number) => {
      if (done) return;
      done = true;
      audio.removeEventListener("durationchange", onDur);
      audio.removeEventListener("seeked", onSeeked);
      try { audio.currentTime = 0; } catch { /* */ }
      resolve(isFinite(d) && d > 0 ? d : 0);
    };
    const onSeeked = () => finish(audio.duration);
    const onDur = () => {
      if (isFinite(audio.duration) && audio.duration > 0 && audio.duration !== Infinity) {
        finish(audio.duration);
      }
    };
    audio.addEventListener("durationchange", onDur);
    audio.addEventListener("seeked", onSeeked);
    try {
      audio.currentTime = 1e101;
    } catch {
      finish(0);
    }
    // safety timeout — never block UI for more than 1.5s
    setTimeout(() => finish(audio.duration), 1500);
  });

const findPlayableOffset = (buffer: ArrayBuffer) => {
  const bytes = new Uint8Array(buffer);
  for (let i = 0; i <= bytes.length - 4; i++) {
    if (bytes[i] === 0x1a && bytes[i + 1] === 0x45 && bytes[i + 2] === 0xdf && bytes[i + 3] === 0xa3) return i;
    if (bytes[i] === 0x4f && bytes[i + 1] === 0x67 && bytes[i + 2] === 0x67 && bytes[i + 3] === 0x53) return i;
    if (i >= 4 && bytes[i] === 0x66 && bytes[i + 1] === 0x74 && bytes[i + 2] === 0x79 && bytes[i + 3] === 0x70) return i - 4;
  }
  return -1;
};

export const AudioPlayer = ({ src, mine, onRetry }: AudioPlayerProps) => {
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const [duration, setDuration] = useState(0);
  const [current, setCurrent] = useState(0);
  const [playing, setPlaying] = useState(false);
  const [ready, setReady] = useState(false);
  const [errored, setErrored] = useState(false);
  const [retrying, setRetrying] = useState(false);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    if (!src) return;
    let cancelled = false;
    let repairing = false;
    let repairedUrl: string | null = null;

    setDuration(0);
    setCurrent(0);
    setPlaying(false);
    setReady(false);
    setErrored(false);

    const audio = new Audio();
    audio.preload = "metadata";
    audio.src = src;
    audioRef.current = audio;

    const onLoaded = async () => {
      const d = await fixDuration(audio);
      if (cancelled) return;
      setDuration(d);
      setReady(true);
    };
    const onCanPlay = () => setReady(true);
    const onTime = () => setCurrent(audio.currentTime);
    const onEnd = () => {
      setPlaying(false);
      setCurrent(0);
    };
    const onError = async () => {
      if (!repairing && !repairedUrl && src.startsWith("http")) {
        repairing = true;
        try {
          const response = await fetch(src, { cache: "no-store" });
          const buffer = await response.arrayBuffer();
          const offset = findPlayableOffset(buffer);
          if (!cancelled && offset > 0) {
            console.warn("[audio] repairing corrupted prefix", { offset });
            repairedUrl = URL.createObjectURL(new Blob([buffer.slice(offset)], { type: "audio/webm" }));
            setErrored(false);
            audio.src = repairedUrl;
            audio.load();
            return;
          }
        } catch (e) {
          console.error("[audio] repair failed", e);
        }
      }
      if (cancelled) return;
      console.error("[audio] player error", audio.error?.code);
      setPlaying(false);
      setErrored(true);
      setReady(true);
    };

    audio.addEventListener("loadedmetadata", onLoaded);
    audio.addEventListener("canplay", onCanPlay);
    audio.addEventListener("timeupdate", onTime);
    audio.addEventListener("ended", onEnd);
    audio.addEventListener("error", onError);

    return () => {
      cancelled = true;
      audio.pause();
      audio.removeEventListener("loadedmetadata", onLoaded);
      audio.removeEventListener("canplay", onCanPlay);
      audio.removeEventListener("timeupdate", onTime);
      audio.removeEventListener("ended", onEnd);
      audio.removeEventListener("error", onError);
      if (repairedUrl) URL.revokeObjectURL(repairedUrl);
      audioRef.current = null;
    };
  }, [src, attempt]);

  const toggle = () => {
    const a = audioRef.current;
    if (!a) return;
    if (playing) {
      a.pause();
      setPlaying(false);
    } else {
      a.play().then(() => setPlaying(true)).catch((e) => {
        console.error("[audio] play() failed", e);
        setErrored(true);
      });
    }
  };

  const onSeek = (e: React.ChangeEvent<HTMLInputElement>) => {
    const a = audioRef.current;
    if (!a || !duration) return;
    const v = Number(e.target.value);
    a.currentTime = (v / 100) * duration;
    setCurrent(a.currentTime);
  };

  const progress = duration > 0 ? (current / duration) * 100 : 0;

  // Mine bubble is cyan; use WHITE accents (not black) for legibility.
  const accent = mine ? "bg-white" : "bg-primary";
  const trackBg = mine ? "bg-white/30" : "bg-foreground/10";
  const accentText = mine ? "text-white/85" : "text-foreground/70";
  const btnBg = mine ? "bg-white/25 text-white" : "bg-primary/15 text-primary";

  if (!src && !onRetry) return <span className="text-sm italic text-current/60">Mídia indisponível</span>;

  if (errored || !src) {
    return (
      <button type="button" disabled={retrying} className="min-h-11 text-sm underline" onClick={async () => {
        setRetrying(true);
        try {
          await onRetry?.();
        } catch {
          // Reload the current source if renewal fails.
        } finally {
          setAttempt((value) => value + 1);
          setRetrying(false);
        }
      }}>
        {retrying ? "Carregando áudio..." : "Tentar carregar áudio novamente"}
      </button>
    );
  }

  return (
    <div className="flex items-center gap-3 min-w-[200px]">
      <button
        onClick={toggle}
        className={`h-11 w-11 shrink-0 rounded-full ${btnBg} flex items-center justify-center transition-transform active:scale-95`}
        aria-label={playing ? "Pausar" : "Reproduzir"}
      >
        {playing ? <Pause className="h-4 w-4" /> : <Play className="h-4 w-4 ml-0.5" />}
      </button>
      <div className="flex-1 flex flex-col gap-1">
        <div className={`relative h-1.5 rounded-full ${trackBg} overflow-hidden`}>
          <div className={`absolute inset-y-0 left-0 ${accent} rounded-full`} style={{ width: `${progress}%` }} />
          <input
            type="range"
            min={0}
            max={100}
            value={progress}
            onChange={onSeek}
            className="absolute inset-0 w-full h-full opacity-0 cursor-pointer"
            aria-label="Posição do áudio"
          />
        </div>
        <span className={`text-xs font-mono tabular-nums ${accentText}`}>
          {ready ? formatTime(playing || current > 0 ? current : duration) : "0:00"}
        </span>
      </div>
    </div>
  );
};
