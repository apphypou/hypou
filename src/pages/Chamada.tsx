import { useCallback, useEffect, useRef, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import {
  LiveKitRoom,
  RoomAudioRenderer,
  useConnectionState,
  useTracks,
  useLocalParticipant,
  useRoomContext,
  TrackRefContext,
  VideoTrack,
} from "@livekit/components-react";
import { ConnectionState, Track, Room, RoomEvent } from "livekit-client";
import { Microphone as Mic, MicrophoneSlash as MicOff, VideoCamera as Video, VideoCameraSlash as VideoOff, PhoneDisconnect as PhoneOff, CameraRotate as SwitchCamera, CircleNotch as Loader2 } from "@phosphor-icons/react";
import { endCall, markMissed } from "@/services/callService";
import { useAuth } from "@/hooks/useAuth";
import { supabase } from "@/integrations/supabase/client";
import {
  describeCallError,
  getCallRuntimeDiagnostics,
  redactCallRouteState,
} from "@/lib/callDiagnostics";
import "@livekit/components-styles";

interface CallNavState {
  token: string;
  url: string;
  callSessionId: string;
  kind: "video" | "audio";
  conversationId: string;
  isCaller: boolean;
}

export default function Chamada() {
  const location = useLocation();
  const navigate = useNavigate();
  const userId = useAuth().user?.id;
  const state = location.state as CallNavState | undefined;

  const missedTimerRef = useRef<number | null>(null);
  const remoteJoinedRef = useRef(false);
  const sessionEndedRef = useRef(false);
  const callStatusRef = useRef<"ringing" | "accepted" | "connected">("ringing");
  const [callStatus, setCallStatus] = useState<"ringing" | "accepted" | "connected">("ringing");
  const [connectionError, setConnectionError] = useState<string | null>(null);

  useEffect(() => {
    if (!state?.kind) return;
    console.info("[call] route-enter", {
      state: redactCallRouteState(state),
      runtime: getCallRuntimeDiagnostics(state.kind),
    });
  }, [state?.callSessionId, state?.kind]);

  const updateCallStatus = (next: "ringing" | "accepted" | "connected") => {
    callStatusRef.current = next;
    setCallStatus(next);
  };

  const clearMissedTimer = () => {
    if (missedTimerRef.current) {
      clearTimeout(missedTimerRef.current);
      missedTimerRef.current = null;
    }
  };

  useEffect(() => {
    if (!state?.token) {
      navigate("/chat", { replace: true });
    }
  }, [state, navigate]);

  // Caller-side: 45s ringing timeout → mark missed
  useEffect(() => {
    if (!state?.isCaller) return;
    const t = window.setTimeout(async () => {
      if (!remoteJoinedRef.current && callStatusRef.current === "ringing" && !sessionEndedRef.current) {
        sessionEndedRef.current = true;
        try { await markMissed(state.callSessionId); } catch {/* noop */}
        navigate(-1);
      }
    }, 45000);
    missedTimerRef.current = t;
    return clearMissedTimer;
  }, [state?.isCaller, state?.callSessionId, navigate]);

  const handleLeave = useCallback(() => {
    if (!state || !userId || sessionEndedRef.current) return;
    sessionEndedRef.current = true;
    clearMissedTimer();
    const unanswered = state.isCaller &&
      !remoteJoinedRef.current &&
      callStatusRef.current === "ringing";
    const saveEnd = unanswered ? markMissed(state.callSessionId) : endCall(state.callSessionId, userId);
    void saveEnd
      .then(() => console.info("[call] session-ended", redactCallRouteState(state)))
      .catch((error) => console.warn("[call] end-call-failed", describeCallError(error)));
    navigate(-1);
  }, [navigate, state, userId]);

  // Realtime fallback: if the call_session is set to ended/declined/missed by the
  // other side, force-leave the room (handles abrupt drops).
  useEffect(() => {
    if (!state?.callSessionId || !userId) return;
    const channel = supabase
      .channel(`call-session-${state.callSessionId}`)
      .on(
        "postgres_changes",
        { event: "UPDATE", schema: "public", table: "call_sessions", filter: `id=eq.${state.callSessionId}` },
        (payload) => {
          const row: any = payload.new;
          if (row.status === "accepted") {
            updateCallStatus("accepted");
            clearMissedTimer();
            // If the callee cannot obtain a room token, do not leave the caller
            // waiting forever in the accepted state.
            if (state.isCaller && !remoteJoinedRef.current) {
              missedTimerRef.current = window.setTimeout(() => {
                if (remoteJoinedRef.current || sessionEndedRef.current) return;
                sessionEndedRef.current = true;
                void endCall(state.callSessionId, userId).catch(() => {});
                navigate(-1);
              }, 30000);
            }
          }
          if (["ended", "declined", "missed"].includes(row.status) && !sessionEndedRef.current) {
            sessionEndedRef.current = true;
            clearMissedTimer();
            navigate(-1);
          }
        },
      )
      .subscribe();
    return () => { supabase.removeChannel(channel); };
  }, [state?.callSessionId, state?.isCaller, userId, navigate]);

  if (!state?.token) return null;

  return (
    <div className="fixed inset-0 z-[90] bg-background text-foreground">
      <LiveKitRoom
        token={state.token}
        serverUrl={state.url}
        connect
        video={state.kind === "video"}
        audio
        onConnected={() => {
          console.info("[call] livekit-connected", {
            state: redactCallRouteState(state),
            runtime: getCallRuntimeDiagnostics(state.kind),
          });
        }}
        onError={(error) => {
          console.error("[call] livekit-error", {
            error: describeCallError(error),
            state: redactCallRouteState(state),
            runtime: getCallRuntimeDiagnostics(state.kind),
          });
          setConnectionError(error?.message ?? "Falha ao conectar a chamada.");
        }}
        onDisconnected={(reason) => {
          console.warn("[call] livekit-disconnected", {
            reason,
            state: redactCallRouteState(state),
          });
          handleLeave();
        }}
        onMediaDeviceFailure={(failure, kind) => {
          console.error("[call] media-device-failure", {
            failure,
            kind,
            state: redactCallRouteState(state),
            runtime: getCallRuntimeDiagnostics(state.kind),
          });
          setConnectionError("Não foi possível acessar câmera ou microfone.");
        }}
        data-lk-theme="default"
        className="!h-full !w-full !bg-background"
      >
        <RoomAudioRenderer />
        <CallStage
          kind={state.kind}
          isCaller={state.isCaller}
          callStatus={callStatus}
          connectionError={connectionError}
          onLeave={handleLeave}
          onRemoteJoined={() => {
            remoteJoinedRef.current = true;
            updateCallStatus("connected");
            clearMissedTimer();
          }}
        />
      </LiveKitRoom>
    </div>
  );
}

function CallStage({
  kind,
  isCaller,
  callStatus,
  connectionError,
  onLeave,
  onRemoteJoined,
}: {
  kind: "video" | "audio";
  isCaller: boolean;
  callStatus: "ringing" | "accepted" | "connected";
  connectionError: string | null;
  onLeave: () => void;
  onRemoteJoined: () => void;
}) {
  const room = useRoomContext();
  const connectionState = useConnectionState(room);
  const reconnecting = connectionState === ConnectionState.Reconnecting ||
    connectionState === ConnectionState.SignalReconnecting;
  const { localParticipant } = useLocalParticipant();
  const [micOn, setMicOn] = useState(true);
  const [camOn, setCamOn] = useState(kind === "video");
  const [callDuration, setCallDuration] = useState(0);
  const [connected, setConnected] = useState(false);

  // Track remote participants
  useEffect(() => {
    const markConnected = () => {
      setConnected(true);
      onRemoteJoined();
    };
    const checkExisting = () => {
      if (room.remoteParticipants.size > 0 || room.numParticipants > 1) {
        markConnected();
      }
    };
    const onConnected = (_p: any) => markConnected();
    const onDisconnected = () => onLeave();
    const onParticipantLeft = () => onLeave();
    const onRoomConnected = () => checkExisting();
    const onTrackSubscribed = (_t: any, _pub: any, participant: any) => {
      if (!participant?.isLocal) markConnected();
    };
    const onConnectionStateChanged = (state: any) => {
      console.info("[call] room-state", {
        state,
        participants: room.numParticipants,
        remoteParticipants: room.remoteParticipants.size,
      });
    };
    const onLocalTrackPublished = (publication: any) => {
      console.info("[call] local-track-published", {
        source: publication?.source,
        kind: publication?.kind,
        muted: publication?.isMuted,
      });
    };
    const onMediaDevicesError = (error: Error, mediaKind?: MediaDeviceKind) => {
      console.error("[call] room-media-devices-error", {
        kind: mediaKind,
        error: describeCallError(error),
      });
    };
    const onTrackSubscriptionFailed = (trackSid: string, participant: any, reason?: any) => {
      console.error("[call] track-subscription-failed", {
        trackSid,
        participant: participant?.identity,
        reason,
      });
    };

    room.on(RoomEvent.ParticipantConnected, onConnected);
    room.on(RoomEvent.Disconnected, onDisconnected);
    room.on(RoomEvent.ParticipantDisconnected, onParticipantLeft);
    room.on(RoomEvent.Connected, onRoomConnected);
    room.on(RoomEvent.TrackSubscribed, onTrackSubscribed);
    room.on(RoomEvent.ConnectionStateChanged, onConnectionStateChanged);
    room.on(RoomEvent.LocalTrackPublished, onLocalTrackPublished);
    room.on(RoomEvent.MediaDevicesError, onMediaDevicesError);
    room.on(RoomEvent.TrackSubscriptionFailed, onTrackSubscriptionFailed);

    // If a remote was already there when we mounted/joined
    checkExisting();

    return () => {
      room.off(RoomEvent.ParticipantConnected, onConnected);
      room.off(RoomEvent.Disconnected, onDisconnected);
      room.off(RoomEvent.ParticipantDisconnected, onParticipantLeft);
      room.off(RoomEvent.Connected, onRoomConnected);
      room.off(RoomEvent.TrackSubscribed, onTrackSubscribed);
      room.off(RoomEvent.ConnectionStateChanged, onConnectionStateChanged);
      room.off(RoomEvent.LocalTrackPublished, onLocalTrackPublished);
      room.off(RoomEvent.MediaDevicesError, onMediaDevicesError);
      room.off(RoomEvent.TrackSubscriptionFailed, onTrackSubscriptionFailed);
    };
  }, [room, onRemoteJoined, onLeave]);

  // Duration ticker once connected
  useEffect(() => {
    if (!connected) return;
    const i = window.setInterval(() => setCallDuration((s) => s + 1), 1000);
    return () => clearInterval(i);
  }, [connected]);

  const toggleMic = async () => {
    const next = !micOn;
    try {
      await localParticipant.setMicrophoneEnabled(next);
      setMicOn(next);
      console.info("[call] mic-toggle", { enabled: next });
    } catch (error) {
      console.error("[call] mic-toggle-failed", describeCallError(error));
    }
  };
  const toggleCam = async () => {
    const next = !camOn;
    try {
      await localParticipant.setCameraEnabled(next);
      setCamOn(next);
      console.info("[call] camera-toggle", { enabled: next });
    } catch (error) {
      console.error("[call] camera-toggle-failed", describeCallError(error));
    }
  };
  const switchCam = async () => {
    try {
      const devices = await Room.getLocalDevices("videoinput");
      if (devices.length < 2) return;
      const current = localParticipant.getTrackPublication(Track.Source.Camera)?.track?.mediaStreamTrack?.getSettings().deviceId;
      const next = devices.find((d) => d.deviceId !== current) ?? devices[0];
      await room.switchActiveDevice("videoinput", next.deviceId);
      console.info("[call] camera-switched", { devices: devices.length });
    } catch (error) {
      console.error("[call] camera-switch-failed", describeCallError(error));
    }
  };

  return (
    <div className="absolute inset-0 flex flex-col">
      {/* Remote video area */}
      <div className="flex-1 relative bg-scrim overflow-hidden">
        <RemoteRenderer kind={kind} />
        {reconnecting && (
          <div className="pointer-events-none absolute inset-0 z-10 grid place-items-center p-4">
            <div role="status" className="flex items-center gap-3 rounded-full bg-background px-4 py-3 text-sm font-medium text-foreground shadow-lg">
              <Loader2 aria-hidden="true" className="h-5 w-5 shrink-0 text-primary motion-safe:animate-spin" />
              <span>Conexão interrompida. Reconectando…</span>
            </div>
          </div>
        )}
        {!connected && !reconnecting && (
          <div className="absolute inset-0 flex flex-col items-center justify-center gap-3 text-foreground/80">
            {connectionError ? (
              <>
                <p className="max-w-xs text-center text-sm font-semibold text-destructive">Falha na chamada</p>
                <p className="max-w-xs text-center text-xs text-foreground/50">{connectionError}</p>
              </>
            ) : (
              <>
                <Loader2 className="h-8 w-8 animate-spin text-primary" />
                <p className="text-sm">
                  {isCaller
                    ? callStatus === "accepted"
                      ? "Conectando chamada..."
                      : "Tocando..."
                    : "Conectando..."}
                </p>
              </>
            )}
          </div>
        )}
        {connected && !reconnecting && (
          <div className="absolute top-[max(env(safe-area-inset-top),1rem)] left-1/2 -translate-x-1/2 px-4 py-1.5 rounded-full bg-card/60 backdrop-blur-xl border border-foreground/10 text-xs font-mono">
            {formatTime(callDuration)}
          </div>
        )}

        {/* Local self-view PiP (only for video calls) */}
        {kind === "video" && (
          <div className="absolute top-[max(env(safe-area-inset-top),1rem)] right-4 w-28 h-40 rounded-2xl overflow-hidden border border-foreground/10 shadow-2xl bg-scrim">
            <LocalCameraView />
          </div>
        )}
      </div>

      {/* Controls */}
      <div className="shrink-0 px-6 pt-5 pb-[max(env(safe-area-inset-bottom),1.5rem)] flex items-center justify-center gap-4 bg-background/80 backdrop-blur-2xl border-t border-foreground/5">
        <ControlButton onClick={toggleMic} active={micOn} label={micOn ? "Mutar" : "Ativar microfone"}>
          {micOn ? <Mic className="h-5 w-5" /> : <MicOff className="h-5 w-5" />}
        </ControlButton>

        {kind === "video" && (
          <>
            <ControlButton onClick={toggleCam} active={camOn} label={camOn ? "Desligar câmera" : "Ligar câmera"}>
              {camOn ? <Video className="h-5 w-5" /> : <VideoOff className="h-5 w-5" />}
            </ControlButton>
            <ControlButton onClick={switchCam} active label="Trocar câmera">
              <SwitchCamera className="h-5 w-5" />
            </ControlButton>
          </>
        )}

        <button
          onClick={onLeave}
          aria-label="Encerrar"
          className="h-14 w-14 rounded-full bg-destructive text-destructive-foreground flex items-center justify-center active:scale-95 transition shadow-lg"
        >
          <PhoneOff className="h-6 w-6" />
        </button>
      </div>
    </div>
  );
}

function ControlButton({
  children,
  onClick,
  active,
  label,
}: {
  children: React.ReactNode;
  onClick: () => void;
  active: boolean;
  label: string;
}) {
  return (
    <button
      onClick={onClick}
      aria-label={label}
      className={`h-12 w-12 rounded-full flex items-center justify-center border transition active:scale-95 ${
        active
          ? "bg-card/60 backdrop-blur-xl border-foreground/10 text-foreground"
          : "bg-foreground/10 border-foreground/5 text-foreground/40"
      }`}
    >
      {children}
    </button>
  );
}

function RemoteRenderer({ kind }: { kind: "video" | "audio" }) {
  const tracks = useTracks(
    [
      { source: Track.Source.Camera, withPlaceholder: false },
      { source: Track.Source.Microphone, withPlaceholder: false },
    ],
    { onlySubscribed: true },
  );
  const remoteVideo = tracks.find(
    (t) => t.source === Track.Source.Camera && !t.participant.isLocal && (t as any).publication,
  ) as any;

  if (kind === "video" && remoteVideo) {
    return (
      <TrackRefContext.Provider value={remoteVideo}>
        <VideoTrack trackRef={remoteVideo} className="!h-full !w-full object-cover" />
      </TrackRefContext.Provider>
    );
  }
  // Audio call: full-screen abstract gradient. Audio is handled by RoomAudioRenderer.
  return (
    <div className="absolute inset-0 bg-gradient-to-br from-primary/30 via-background to-purple-500/20" />
  );
}

function LocalCameraView() {
  const tracks = useTracks([{ source: Track.Source.Camera, withPlaceholder: false }], { onlySubscribed: false });
  const local = tracks.find((t) => t.participant.isLocal && (t as any).publication) as any;
  if (!local) return <div className="h-full w-full bg-scrim" />;
  return (
    <TrackRefContext.Provider value={local}>
      <VideoTrack trackRef={local} className="!h-full !w-full object-cover" />
    </TrackRefContext.Provider>
  );
}

function formatTime(s: number) {
  const m = Math.floor(s / 60);
  const sec = s % 60;
  return `${String(m).padStart(2, "0")}:${String(sec).padStart(2, "0")}`;
}
