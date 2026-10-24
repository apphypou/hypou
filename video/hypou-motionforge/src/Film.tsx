import React from "react";
import {
  AbsoluteFill,
  CanvasImage,
  Easing,
  interpolate,
  Sequence,
  useCurrentFrame,
} from "remotion";
import { loadFont } from "@remotion/fonts";
import { staticFile } from "remotion";
import { ExploreScreen, Photo, Phone, Wordmark, teal, ink } from "./Product";
import { Audio } from "@remotion/media";
import { ArrowRight, Check, Handshake, MessageSquare } from "lucide-react";
loadFont({
  family: "Jakarta",
  url: staticFile("assets/Jakarta.ttf"),
  weight: "200 800",
});
const clamp = { extrapolateLeft: "clamp", extrapolateRight: "clamp" } as const;
const out = Easing.bezier(0.16, 1, 0.3, 1);
export const p = (f: number, a: number, b: number) =>
  interpolate(f, [a, b], [0, 1], { ...clamp, easing: out });
export const q = (f: number, a: number, b: number) =>
  interpolate(f, [a, b], [0, 1], {
    ...clamp,
    easing: Easing.bezier(0.65, 0, 0.35, 1),
  });
export const Heading: React.FC<{
  children: React.ReactNode;
  delay?: number;
  f: number;
  style?: React.CSSProperties;
}> = ({ children, delay = 0, f, style }) => (
  <div
    style={{
      fontSize: 116,
      fontWeight: 800,
      letterSpacing: "-.05em",
      wordSpacing: ".02em",
      lineHeight: 1.03,
      ...style,
    }}
  >
    <div style={{ overflow: "hidden", paddingBottom: 16 }}>
      <div
        style={{
          transform: `translateY(${(1 - p(f, delay, delay + 19)) * 120}%)`,
        }}
      >
        {children}
      </div>
    </div>
  </div>
);
const Opening = () => {
  const f = useCurrentFrame();
  const change = q(f, 103, 122);
  const sw = q(f, 175, 197);
  const dark = q(f, 82, 102);
  const w =
    interpolate(p(f, 7, 48), [0, 1], [690, 560]) +
    interpolate(dark, [0, 1], [0, -10]);
  return (
    <AbsoluteFill style={{ background: "#e9eee7", overflow: "hidden" }}>
      <div
        style={{
          position: "absolute",
          inset: 0,
          background: ink,
          clipPath: `inset(0 0 0 ${100 * (1 - dark)}%)`,
        }}
      />
      <svg
        width="1080"
        height="1920"
        style={{ position: "absolute", opacity: 0.13 }}
      >
        <path
          d="M-180 1390 C -90 550, 1210 610, 900 1270 C 720 1690, 110 1330, 760 900"
          fill="none"
          stroke={dark > 0.93 ? teal : ink}
          strokeWidth="2"
        />
        <path
          d="M698 901 L766 891 L748 956"
          fill="none"
          stroke={dark > 0.93 ? teal : ink}
          strokeWidth="2"
        />
      </svg>
      <div
        style={{
          position: "absolute",
          left: 80,
          top: 300,
          color: ink,
          opacity: 1 - p(f, 78, 89),
          transform: `translateY(${-p(f, 78, 94) * 90}px)`,
        }}
      >
        <Heading f={f + 19} style={{ fontSize: 154 }}>
          Parado aí?
        </Heading>
        <div style={{ fontSize: 46, letterSpacing: "-.035em", marginTop: 22 }}>
          Troque o que não usa.
        </div>
      </div>
      <div
        style={{
          position: "absolute",
          left: 84,
          top: 300,
          color: "#f3f5ef",
          opacity: p(f, 99, 106) * (1 - p(f, 183, 191)),
        }}
      >
        <Heading f={f} delay={100}>
          Ache o<br />
          <span style={{ color: teal }}>que quer.</span>
        </Heading>
      </div>
      <Phone
        width={w}
        style={{
          left: interpolate(p(f, 0, 42), [0, 1], [440, 285]) - dark * 20,
          top: interpolate(p(f, 0, 38), [0, 1], [980, 630]) - dark * 30,
          transform: `rotate(${interpolate(p(f, 0, 48), [0, 1], [18, -7]) + dark * 7}deg)`,
          transformOrigin: "50% 55%",
        }}
      >
        <ExploreScreen
          item={f >= 123 ? "notebook" : "ps5"}
          change={f >= 123 ? 0 : change}
          swipe={sw * 440}
          stamp={p(f, 174, 184) * (1 - p(f, 196, 203))}
        />
      </Phone>
    </AbsoluteFill>
  );
};
const Offer = () => {
  const f = useCurrentFrame();
  const enter = p(f, 0, 24);
  const selected = p(f, 46, 54);
  const sent = p(f, 99, 107);
  const touch = p(f, 43, 54);
  const press = p(f, 94, 103);
  return (
    <AbsoluteFill>
      <AbsoluteFill style={{ background: ink, opacity: p(f, 0, 15) }} />
      <div
        style={{ position: "absolute", left: 84, top: 300, color: "#f3f5ef" }}
      >
        <Heading f={f} delay={6}>
          Ofereça
          <br />
          <span style={{ color: teal }}>o que tem.</span>
        </Heading>
      </div>
      <svg
        width="1080"
        height="1920"
        style={{ position: "absolute", pointerEvents: "none", opacity: 0.7 }}
      >
        <path
          d="M210 1035 C-40 800 142 578 534 615 C925 650 1028 993 788 1070"
          fill="none"
          stroke={teal}
          strokeWidth="3"
          pathLength="1"
          strokeDasharray="1"
          strokeDashoffset={1 - p(f, 46, 86)}
        />
      </svg>
      <div
        style={{
          position: "absolute",
          left: 265 - 181 * enter,
          top: 925 - 250 * enter,
          width: 834,
          height: 880,
          borderRadius: 44,
          background: "linear-gradient(145deg,#242929,#161b1b)",
          border: "1px solid #ffffff22",
          padding: "34px 38px",
          transform: `scale(${550 / 834 + (1 - 550 / 834) * enter})`,
          transformOrigin: "0 0",
          boxShadow: "0 36px 90px #0006",
        }}
      >
        <div
          style={{
            width: 70,
            height: 6,
            background: "#737b78",
            borderRadius: 9,
            margin: "0 auto 33px",
          }}
        />
        <div
          style={{
            fontSize: 42,
            fontWeight: 800,
            letterSpacing: "-.04em",
            lineHeight: 1.15,
            color: "#f3f5ef",
          }}
        >
          Você curtiu! Monte sua oferta
        </div>
        <div style={{ fontSize: 29, color: "#aab6b1", marginTop: 18 }}>
          Ofereça dinheiro, até 3 itens, ou combine os dois por
        </div>
        <div
          style={{ fontSize: 35, fontWeight: 700, color: teal, marginTop: 13 }}
        >
          Notebook · R$ 3.500
        </div>
        <div
          style={{
            marginTop: 35,
            height: 208,
            borderRadius: 23,
            border: `2px solid ${selected > 0.5 ? teal : "#ffffff25"}`,
            background: selected > 0.5 ? "#0fe6df0a" : "#ffffff04",
            display: "flex",
            alignItems: "center",
            gap: 23,
            padding: 18,
            transform: `scale(${1 - Math.sin(selected * Math.PI) * 0.018})`,
          }}
        >
          <div
            style={{
              width: 140,
              height: 170,
              borderRadius: 12,
              overflow: "hidden",
              background: "#000",
            }}
          >
            <Photo style={{ opacity: f >= 130 ? 0 : 1 }} />
          </div>
          <div style={{ flex: 1, color: "#f4f6f0" }}>
            <div
              style={{ fontSize: 36, fontWeight: 750, letterSpacing: "-.03em" }}
            >
              PlayStation 5
            </div>
            <div style={{ fontSize: 32, color: "#acbbb5", marginTop: 13 }}>
              R$ 3.500
            </div>
          </div>
          <div
            style={{
              width: 48,
              height: 48,
              borderRadius: 50,
              border: `2px solid ${selected > 0.5 ? teal : "#7b8983"}`,
              background: selected > 0.5 ? teal : "transparent",
              color: ink,
              display: "grid",
              placeItems: "center",
              position: "relative",
              transform: `scale(${1 + Math.sin(selected * Math.PI) * 0.18})`,
            }}
          >
            {selected > 0.5 && <Check size={31} strokeWidth={3} />}
            <div
              style={{
                position: "absolute",
                inset: -10,
                border: `3px solid ${teal}`,
                borderRadius: "50%",
                scale: 1 + touch * 0.55,
                opacity: Math.sin(touch * Math.PI) * 0.7,
              }}
            />
          </div>
        </div>
        <div
          style={{
            marginTop: 30,
            display: "flex",
            justifyContent: "space-between",
            color: "#d4ddd8",
            fontSize: 29,
          }}
        >
          <span>Sua oferta {selected > 0.5 ? "(1/3 itens)" : ""}</span>
          <span style={{ color: teal, fontWeight: 700 }}>
            {selected > 0.5 ? "R$ 3.500" : "R$ 0"}
          </span>
        </div>
        <div
          style={{
            height: 98,
            borderRadius: 22,
            background: teal,
            opacity: 0.45 + 0.55 * selected,
            color: ink,
            fontSize: 39,
            fontWeight: 800,
            display: "flex",
            alignItems: "center",
            justifyContent: "center",
            marginTop: 31,
            transform: `scale(${1 - Math.sin(press * Math.PI) * 0.055})`,
          }}
        >
          Enviar proposta
        </div>
        <div
          style={{
            textAlign: "center",
            fontSize: 27,
            color: "#b6c2bc",
            marginTop: 22,
          }}
        >
          Cancelar
        </div>
        <div
          style={{
            position: "absolute",
            left: 64,
            right: 64,
            bottom: 34,
            background: "#e7f6ee",
            borderRadius: 22,
            color: ink,
            padding: "22px 27px",
            fontSize: 34,
            fontWeight: 750,
            display: "flex",
            alignItems: "center",
            gap: 18,
            boxShadow: "0 10px 40px #0005",
            opacity: sent,
            transform: `translateY(${(1 - sent) * 25}px)`,
          }}
        >
          <Handshake size={36} />
          Proposta enviada!
        </div>
      </div>
    </AbsoluteFill>
  );
};
const Match = () => {
  const f = useCurrentFrame();
  const enter = p(f, 0, 19);
  const merge = p(f, 8, 32);
  const chat = p(f, 51, 68);
  const chatTouch = p(f, 110, 120);
  const exitControls = 1 - p(f, 129, 135);
  return (
    <AbsoluteFill
      style={{
        background: "#e9eee7",
        clipPath: `circle(${enter * 145}% at 50% 56%)`,
        overflow: "hidden",
      }}
    >
      <div style={{ position: "absolute", left: 84, top: 317, color: ink }}>
        <div
          style={{
            fontSize: 26,
            fontWeight: 700,
            letterSpacing: 2.1,
            marginBottom: 28,
            opacity: p(f, 6, 17),
          }}
        >
          APÓS O ACEITE DA PROPOSTA
        </div>
        <Heading f={f} delay={9} style={{ fontSize: 132 }}>
          Deu match.
        </Heading>
      </div>
      <svg
        width="1080"
        height="1920"
        style={{ position: "absolute", opacity: 0.19 }}
      >
        <ellipse
          cx="540"
          cy="1010"
          rx={330 + merge * 130}
          ry="490"
          fill="none"
          stroke="#52655b"
          strokeWidth="2"
          transform={`rotate(${35 + merge * 25} 540 1010)`}
        />
      </svg>
      <div
        style={{
          position: "absolute",
          left: 84,
          top: 688,
          width: 834,
          height: 806,
          borderRadius: 49,
          background: ink,
          boxShadow: "0 28px 75px #0b21172b",
          overflow: "hidden",
          transform: `translateY(${(1 - enter) * 25}px)`,
        }}
      >
        <div
          style={{
            position: "absolute",
            left: 0,
            top: 78,
            width: "100%",
            textAlign: "center",
            fontSize: 100,
            fontWeight: 800,
            letterSpacing: "-.06em",
            color: teal,
            opacity: exitControls,
          }}
        >
          Hypou!
        </div>
        {(["ps5", "notebook"] as const).map((item, i) => (
          <div
            key={item}
            style={{
              position: "absolute",
              top: 238,
              left: 150 + i * 252 + (i === 0 ? 0 : (1 - merge) * 64),
              width: 286,
              height: 286,
              opacity: i === 0 && f < 34 ? 0 : 1,
              background: "#000",
              border: `4px solid ${teal}90`,
              outline: `9px solid ${ink}`,
              borderRadius: "50%",
              overflow: "hidden",
              transform: `rotate(${(1 - merge) * (i === 0 ? -16 : 16)}deg)`,
            }}
          >
            <Photo
              item={item}
              style={{ scale: item === "notebook" ? 1.22 : 1 }}
            />
          </div>
        ))}
        <div
          style={{
            position: "absolute",
            top: 336,
            left: 364,
            width: 106,
            height: 106,
            borderRadius: "50%",
            background: teal,
            color: ink,
            border: `9px solid ${ink}`,
            display: "grid",
            placeItems: "center",
            transform: `scale(${p(f, 27, 41)})`,
            opacity: exitControls,
          }}
        >
          <Handshake size={49} strokeWidth={2.3} />
        </div>
        <div
          style={{
            position: "absolute",
            left: 75,
            right: 75,
            top: 571,
            height: 88,
            borderRadius: 23,
            background: teal,
            color: ink,
            fontSize: 36,
            fontWeight: 750,
            display: "flex",
            justifyContent: "center",
            alignItems: "center",
            gap: 16,
            opacity: chat * exitControls,
            transform: `translateY(${(1 - chat) * 22}px) scale(${1 - Math.sin(chatTouch * Math.PI) * 0.035})`,
          }}
        >
          <MessageSquare size={35} />
          Iniciar conversa
          <div
            style={{
              position: "absolute",
              inset: -8,
              border: `2px solid ${teal}`,
              borderRadius: 30,
              scale: 1 + chatTouch * 0.035,
              opacity: Math.sin(chatTouch * Math.PI) * 0.7,
            }}
          />
        </div>
        <div
          style={{
            position: "absolute",
            top: 703,
            left: 0,
            width: "100%",
            textAlign: "center",
            fontSize: 28,
            color: "#b3c4bc",
            opacity: chat * exitControls,
          }}
        >
          Ver mais trocas
        </div>
      </div>
      <div
        style={{
          position: "absolute",
          left: 84,
          top: 1555,
          color: ink,
          fontSize: 50,
          fontWeight: 650,
          letterSpacing: "-.045em",
          opacity: p(f, 64, 82),
        }}
      >
        Combinem a troca.
      </div>
    </AbsoluteFill>
  );
};
const Close = () => {
  const f = useCurrentFrame();
  const enter = q(f, 0, 18);
  const draw = p(f, 8, 44);
  return (
    <AbsoluteFill
      style={{
        background: ink,
        clipPath: `inset(${688 * (1 - enter) - 4 * enter}px ${162 * (1 - enter) - 4 * enter}px ${426 * (1 - enter) - 4 * enter}px ${84 * (1 - enter) - 4 * enter}px round ${49 * (1 - enter)}px)`,
        color: "#f2f5ee",
      }}
    >
      <svg width="1080" height="1920" style={{ position: "absolute" }}>
        <path
          d="M155 794 C45 544 436 486 528 675 C620 865 1018 804 911 548"
          fill="none"
          stroke={teal}
          strokeWidth="10"
          strokeLinecap="round"
          pathLength="1"
          strokeDasharray="1"
          strokeDashoffset={1 - draw}
        />
        <path
          d="M925 822 C1019 1070 634 1120 533 926 C431 733 38 785 155 1042"
          fill="none"
          stroke={teal}
          strokeWidth="10"
          strokeLinecap="round"
          pathLength="1"
          strokeDasharray="1"
          strokeDashoffset={1 - p(f, 15, 51)}
        />
        <path
          d="M876 576 L911 545 L948 585"
          fill="none"
          stroke={teal}
          strokeWidth="10"
          strokeLinecap="round"
          opacity={p(f, 41, 47)}
        />
        <path
          d="M116 1009 L155 1046 L186 1005"
          fill="none"
          stroke={teal}
          strokeWidth="10"
          strokeLinecap="round"
          opacity={p(f, 48, 54)}
        />
      </svg>
      {(["ps5", "notebook"] as const).map((item, i) => (
        <div
          key={item}
          style={{
            position: "absolute",
            left: 234 + i * 252 + (i === 0 ? -1 : 1) * enter * 30,
            top: 926 - enter * 180,
            width: 286,
            height: 286,
            borderRadius: "50%",
            overflow: "hidden",
            border: `4px solid ${teal}90`,
            background: "#000",
            opacity: 1 - p(f, 5, 23),
            transform: `scale(${1 - enter * 0.3})`,
          }}
        >
          <Photo
            item={item}
            style={{ scale: item === "notebook" ? 1.22 : 1 }}
          />
        </div>
      ))}
      <div
        style={{
          position: "absolute",
          left: 150,
          top: 725,
          width: 740,
          height: 285,
          opacity: p(f, 24, 41),
          transform: `scale(${0.94 + 0.06 * p(f, 22, 42)})`,
        }}
      >
        <CanvasImage
          src={staticFile("assets/logo.png")}
          style={{ width: "100%", height: "100%", objectFit: "contain" }}
        />
      </div>
      <div style={{ position: "absolute", left: 84, top: 282 }}>
        <Heading f={f} delay={21} style={{ fontSize: 100 }}>
          Troque o que tem.
          <br />
          <span style={{ color: teal }}>Pelo que quer.</span>
        </Heading>
      </div>
      <div
        style={{
          position: "absolute",
          left: 84,
          right: 156,
          top: 1213,
          opacity: p(f, 34, 49),
          transform: `translateY(${(1 - p(f, 34, 51)) * 36}px)`,
        }}
      >
        <div
          style={{
            height: 111,
            borderRadius: 56,
            background: teal,
            color: ink,
            display: "flex",
            justifyContent: "space-between",
            alignItems: "center",
            padding: "0 41px",
            fontSize: 43,
            fontWeight: 800,
          }}
        >
          Participe do beta
          <ArrowRight size={45} />
        </div>
        <div
          style={{
            fontSize: 49,
            fontWeight: 650,
            letterSpacing: "-.04em",
            marginTop: 43,
            textAlign: "center",
          }}
        >
          hypou.app/teste
        </div>
        <div
          style={{
            fontSize: 28,
            color: "#a7bbb1",
            marginTop: 21,
            textAlign: "center",
          }}
        >
          iOS e Android
        </div>
      </div>
    </AbsoluteFill>
  );
};
const ProductHandoff = () => {
  const f = useCurrentFrame();
  const t = q(f, 0, 46);
  const radius = 18 + 125 * t;
  return (
    <div
      style={{
        position: "absolute",
        left: 142 + 92 * t,
        top: 963 - 37 * t,
        width: 140 + 146 * t,
        height: 170 + 116 * t,
        borderRadius: radius,
        overflow: "hidden",
        background: "#000",
        border: `${4 * t}px solid ${teal}90`,
        outline: `${9 * t}px solid ${ink}`,
        zIndex: 5,
      }}
    >
      <Photo />
    </div>
  );
};
const Lockup = () => {
  const f = useCurrentFrame();
  const light = f < 97 || (f >= 332 && f < 479);
  return f < 495 ? (
    <div
      style={{
        opacity: 1 - p(f, 467, 485),
        position: "absolute",
        left: 84,
        top: 175,
        color: light ? ink : "#becbc5",
      }}
    >
      <div style={{ display: "flex", alignItems: "center", gap: 24 }}>
        <Wordmark light={light} size={46} />
        <div
          style={{
            height: 28,
            width: 1,
            background: "currentColor",
            opacity: 0.3,
          }}
        />
        <span style={{ fontSize: 24, letterSpacing: 3, fontWeight: 700 }}>
          O APP DE TROCAS
        </span>
      </div>
      <div
        style={{
          fontSize: 23,
          fontWeight: 500,
          letterSpacing: 0.6,
          marginTop: 24,
        }}
      >
        Demonstração ilustrativa
      </div>
    </div>
  ) : null;
};
export const Film = () => (
  <AbsoluteFill style={{ fontFamily: "Jakarta", background: ink }}>
    <Audio src={staticFile("score.wav")} />
    <Sequence durationInFrames={221}>
      <Opening />
    </Sequence>
    <Sequence from={188} durationInFrames={165}>
      <Offer />
    </Sequence>
    <Sequence from={330} durationInFrames={165}>
      <Match />
    </Sequence>
    <Sequence from={318} durationInFrames={46}>
      <ProductHandoff />
    </Sequence>
    <Sequence from={465} durationInFrames={135}>
      <Close />
    </Sequence>
    <Lockup />
  </AbsoluteFill>
);
