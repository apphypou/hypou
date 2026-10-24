import React from "react";
import { CanvasImage, staticFile } from "remotion";
import {
  BatteryFull,
  ChevronRight,
  Compass,
  Handshake,
  Heart,
  MapPin,
  MessageSquare,
  Search,
  Signal,
  SlidersHorizontal,
  UserCircle,
  Wifi,
  X,
} from "lucide-react";
export const teal = "#0fe6df";
export const ink = "#090c0d";
export const Photo: React.FC<{
  item?: "ps5" | "notebook";
  style?: React.CSSProperties;
}> = ({ item = "ps5", style }) => (
  <CanvasImage
    src={staticFile(`assets/${item}-hero.jpg`)}
    style={{ width: "100%", height: "100%", objectFit: "contain", ...style }}
  />
);
export const Wordmark: React.FC<{ size?: number; light?: boolean }> = ({
  size = 42,
  light = false,
}) => (
  <span
    style={{
      fontSize: size,
      fontWeight: 800,
      letterSpacing: "-.06em",
      lineHeight: 1,
      color: light ? ink : "#f3f5f0",
    }}
  >
    hyp<span style={{ color: light ? ink : teal }}>ou</span>
  </span>
);
// Ad-only deterministic excerpt of SwipeCard, SwipeActionButtons and BottomNav.
// Item names/values are fictional demonstration data, disclosed in the film.
export const ExploreScreen: React.FC<{
  item?: "ps5" | "notebook";
  swipe?: number;
  stamp?: number;
  change?: number;
}> = ({ item = "ps5", swipe = 0, stamp = 0, change = 0 }) => (
  <div
    style={{
      position: "absolute",
      inset: 0,
      overflow: "hidden",
      background: "#1c1c1c",
      color: "#fff",
    }}
  >
    <div
      style={{
        height: 41,
        padding: "15px 23px 0",
        display: "flex",
        justifyContent: "space-between",
        fontSize: 13,
        fontWeight: 700,
      }}
    >
      <span>9:41</span>
      <div style={{ display: "flex", gap: 5 }}>
        <Signal size={14} />
        <Wifi size={14} />
        <BatteryFull size={18} />
      </div>
    </div>
    <div
      style={{
        height: 59,
        padding: "9px 20px",
        display: "flex",
        alignItems: "center",
        justifyContent: "space-between",
      }}
    >
      <Wordmark size={30} />
      <div style={{ display: "flex", gap: 19 }}>
        <Search size={22} />
        <SlidersHorizontal size={21} />
      </div>
    </div>
    <div
      style={{
        position: "absolute",
        left: 0,
        right: 0,
        top: 103,
        bottom: 64,
        background: "#000",
      }}
    >
      {(change > 0 || swipe > 0) && (
        <Photo
          item="notebook"
          style={{ position: "absolute", top: 30, left: 0, height: 425 }}
        />
      )}
      <div
        style={{
          position: "absolute",
          inset: 0,
          background: "#000",
          transform: `translateX(${swipe + change * -470}px) rotate(${swipe / 80}deg)`,
          transformOrigin: "50% 88%",
        }}
      >
        <Photo
          item={item}
          style={{
            position: "absolute",
            top: 12,
            height: 450,
            scale: item === "notebook" ? 1.18 : 1,
          }}
        />
        <div
          style={{
            position: "absolute",
            inset: 0,
            background: "linear-gradient(0deg,#101214 0%,transparent 60%)",
          }}
        />
        <div style={{ position: "absolute", left: 22, right: 22, bottom: 99 }}>
          <div style={{ fontSize: 24, fontWeight: 700, lineHeight: 1.1 }}>
            {item === "ps5" ? "PlayStation 5" : "Notebook"}
          </div>
          <div
            style={{
              fontSize: 22,
              marginTop: 7,
              fontWeight: 600,
              display: "flex",
              alignItems: "center",
              gap: 15,
            }}
          >
            R$ 3.500{" "}
            <span
              style={{
                fontSize: 12,
                fontWeight: 500,
                display: "flex",
                alignItems: "center",
              }}
            >
              Detalhes <ChevronRight size={12} />
            </span>
          </div>
          <div
            style={{
              display: "flex",
              gap: 6,
              marginTop: 12,
              fontSize: 10,
              color: "#ccc",
            }}
          >
            <span
              style={{
                padding: "5px 8px",
                background: "#ffffff13",
                borderRadius: 20,
              }}
            >
              {item === "ps5" ? "GAMES" : "ELETRÔNICOS"}
            </span>
            <span
              style={{
                padding: "5px 8px",
                background: "#ffffff13",
                borderRadius: 20,
                display: "flex",
                gap: 4,
              }}
            >
              <MapPin size={11} /> SÃO PAULO, SP
            </span>
          </div>
        </div>
        <div
          style={{
            position: "absolute",
            left: 86,
            top: 214,
            opacity: stamp,
            transform: "rotate(-15deg)",
            border: `3px solid ${teal}`,
            borderRadius: 10,
            padding: "9px 18px",
            fontSize: 37,
            fontWeight: 900,
            color: teal,
            boxShadow: `0 0 40px ${teal}22`,
          }}
        >
          HYPOU
        </div>
      </div>
      <div
        style={{
          position: "absolute",
          left: 112,
          bottom: 24,
          display: "flex",
          gap: 28,
        }}
      >
        {[false, true].map((like) => (
          <div
            key={String(like)}
            style={{
              width: 56,
              height: 56,
              borderRadius: 100,
              display: "grid",
              placeItems: "center",
              background: like && stamp > 0 ? teal : "#ffffff0d",
              border: "1px solid #ffffff1c",
              color: like ? (stamp > 0 ? ink : teal) : "#ff298b",
            }}
          >
            {like ? (
              <Heart size={25} strokeWidth={2.4} fill="currentColor" />
            ) : (
              <X size={26} strokeWidth={3.2} />
            )}
          </div>
        ))}
      </div>
    </div>
    <div
      style={{
        position: "absolute",
        bottom: 13,
        left: 16,
        right: 16,
        height: 52,
        border: "1px solid #ffffff18",
        borderRadius: 35,
        background: "#22282a",
        display: "flex",
        padding: 4,
        gap: 4,
      }}
    >
      {[Compass, Handshake, MessageSquare, UserCircle].map((Icon, i) => (
        <div
          key={i}
          style={{
            flex: 1,
            borderRadius: 35,
            background: i === 0 ? teal : "transparent",
            color: i === 0 ? ink : "#b5bbbd",
            display: "flex",
            flexDirection: "column",
            alignItems: "center",
            justifyContent: "center",
            gap: 2,
            fontSize: 10,
            fontWeight: 600,
          }}
        >
          <Icon size={18} />
          {["Explorar", "Trocas", "Chat", "Perfil"][i]}
        </div>
      ))}
    </div>
  </div>
);
export const Phone: React.FC<{
  children: React.ReactNode;
  width?: number;
  style?: React.CSSProperties;
}> = ({ children, width = 610, style }) => (
  <div
    style={{
      position: "absolute",
      width,
      height: width * 2.06,
      borderRadius: width * 0.115,
      padding: width * 0.014,
      background:
        "linear-gradient(112deg,#8e9292 0%,#303536 5%,#090b0c 45%,#585e5e 95%,#979c9a)",
      boxShadow: "0 35px 65px #0005, 0 4px 6px #0005",
      ...style,
    }}
  >
    <div
      style={{
        position: "absolute",
        inset: width * 0.014,
        borderRadius: width * 0.105,
        overflow: "hidden",
        background: ink,
      }}
    >
      <div
        style={{
          position: "absolute",
          width: 390,
          height: 804,
          transform: `scale(${(width * 0.972) / 390})`,
          transformOrigin: "0 0",
        }}
      >
        {children}
      </div>
    </div>
    <div
      style={{
        position: "absolute",
        top: width * 0.025,
        left: "36%",
        width: "28%",
        height: width * 0.06,
        borderRadius: 30,
        background: "#000",
      }}
    />
  </div>
);
