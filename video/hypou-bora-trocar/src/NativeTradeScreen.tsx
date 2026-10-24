import React, {type CSSProperties} from 'react';
import {AbsoluteFill, Img, staticFile, useCurrentFrame, useVideoConfig} from 'remotion';
import {ramp} from './TradeTimeline';

const shot = (name: string) => staticFile(name === 'chat-top' ? 'assets/capture/luxury-chat-top.png' : `assets/${name === 'profile' ? 'trade-film' : 'tutorial'}/${name}.png`);
const Image = ({name, style}: {name: string; style?: CSSProperties}) => <Img src={shot(name)} style={{position: 'absolute', left: 0, top: 0, width: 1320, height: 2868, ...style}}/>;
const region = (top: number, right: number, bottom: number, left: number) => `inset(${top}px ${1320 - right}px ${2868 - bottom}px ${left}px)`;

const Touch = ({t, at, x, y, endX = x, duration = 0}: {t: number; at: number; x: number; y: number; endX?: number; duration?: number}) => {
  const p = ramp(t, at - .1, at) * (1 - ramp(t, at + duration + .1, at + duration + .35));
  if (!p) return null;
  return <div style={{position: 'absolute', left: x + (endX - x) * ramp(t, at, at + Math.max(duration, .001)) - 26, top: y - 26, width: 52, height: 52, borderRadius: '50%', background: '#ffffffd9', border: '5px solid #00DEE0', opacity: p, boxShadow: '0 0 0 17px #ffffff33', scale: .75 + p * .25, transform: 'scale(var(--gesture-scale, 1))'}}/>;
};

const Photos = ({t}: {t: number}) => <AbsoluteFill>
  <Image name="explore"/>
  <div style={{position: 'absolute', inset: 0, clipPath: region(160, 1320, 1880, 0), opacity: ramp(t, 3.5, 3.77)}}><Image name="photo-two"/></div>
  <Image name="explore" style={{clipPath: 'inset(224px 1022px 2557px 43px round 44px)'}}/>
  <Image name="explore" style={{clipPath: 'circle(54px at 1218px 277px)'}}/>
  <Image name="explore" style={{clipPath: 'circle(54px at 1218px 407px)'}}/>
  <Image name="explore" style={{clipPath: 'circle(54px at 1218px 540px)'}}/>
  <div style={{position: 'absolute', inset: 0, opacity: ramp(t, 3.5, 3.77)}}><Image name="photo-two" style={{clipPath: region(230, 735, 290, 580)}}/></div>
  <Touch t={t} at={3.45} x={1100} y={1160}/>
  <Touch t={t} at={5.65} x={790} y={2430}/>
</AbsoluteFill>;

const Offer = ({t}: {t: number}) => {
  const open = ramp(t, 5.9, 6.25), selected = ramp(t, 7.23, 7.43);
  return <AbsoluteFill>
    <Photos t={t}/>
    <AbsoluteFill style={{background: '#000', opacity: .84 * open}}/>
    <Image name="offer-empty" style={{clipPath: region(0, 1320, 155, 0), opacity: open}}/>
    <div style={{position: 'absolute', inset: 0, translate: `0 ${(1 - open) * 1196}px`, opacity: 1 - selected}}><Image name="offer-empty" style={{clipPath: region(1672, 1320, 2868, 0)}}/></div>
    <Image name="offer-selected" style={{clipPath: region(1462, 1320, 2868, 0), opacity: selected}}/>
    <Touch t={t} at={7.2} x={1170} y={2180}/>
    <Touch t={t} at={10.3} x={660} y={2590}/>
  </AbsoluteFill>;
};

const Chat = ({t}: {t: number}) => {
  if (t >= 15.95) return <Image name="chat"/>;
  const send = ramp(t, 15.55, 15.85);
  return <AbsoluteFill>
    <Image name="chat-typed"/>
    {t >= 15.55 && <>
      <div style={{position: 'absolute', left: 0, top: 870, width: 1320, height: 1680, background: '#1e1e1e'}}/>
      <div style={{position: 'absolute', inset: 0, clipPath: region(870, 1320, 2550, 0)}}>
        <div style={{position: 'absolute', inset: 0, translate: `0 ${-238 * send}px`}}><Image name="chat-typed" style={{clipPath: region(870, 1320, 2550, 0)}}/></div>
        <Image name="chat" style={{clipPath: region(2295, 1295, 2525, 1005), opacity: send}}/>
      </div>
      <Image name="chat" style={{clipPath: region(2550, 1320, 2868, 0)}}/>
    </>}
    <Touch t={t} at={15.5} x={1205} y={2670}/>
  </AbsoluteFill>;
};

const ClosingChat = ({t}: {t: number}) => {
  if (t >= 5.65) return <Image name="chat-top"/>;
  const send = ramp(t, 3.4, 3.7), reply = ramp(t, 5.25, 5.6);
  const message = 'Pode ser! Vamos escolher um lugar público e conferir tudo com calma.';
  const typed = message.slice(0, Math.floor(message.length * ramp(t, .2, 2.7)));
  const composing = t >= .2 && t < 3.4;
  return <AbsoluteFill data-chat-closing>
    <Image name="chat-top"/>
    <div style={{position: 'absolute', left: 0, top: 1980, width: 1320, height: 570, background: '#1c1c1c'}}/>
    {/* As bolhas mantêm os pixels da conversa nativa; só a entrada é animada. */}
    <div style={{position: 'absolute', inset: 0, opacity: send, translate: `0 ${(1 - send) * 85}px`}}><Image name="chat-top" style={{clipPath: region(1995, 1280, 2270, 260)}}/></div>
    <div style={{position: 'absolute', inset: 0, opacity: reply, translate: `0 ${(1 - reply) * 40}px`}}><Image name="chat-top" style={{clipPath: region(2295, 660, 2510, 44)}}/></div>
    {composing && <>
      <div style={{position: 'absolute', left: 110, top: 2618, width: 822, height: 112, background: '#262626', overflow: 'hidden', fontFamily: 'Hypou Jakarta', fontSize: 48, fontWeight: 400, color: '#fafafa'}}>
        <div style={{position: 'absolute', top: 20, width: '100%', height: 72, overflow: 'hidden'}}>
          <div style={{position: 'absolute', bottom: 0, width: '100%', lineHeight: '72px'}}>{typed}<span style={{opacity: Math.floor(t * 3) % 2, borderRight: '3px solid #00DEE0'}}/></div>
        </div>
      </div>
      <Image name="chat-typed" style={{clipPath: 'circle(67px at 1205px 2670px)'}}/>
    </>}
    <Touch t={t} at={3.35} x={1205} y={2670}/>
  </AbsoluteFill>;
};

// Capturas nativas da mesma conta; gestos reconstruídos, sem gravação nova.
export const NativeTradeScreen = ({focus = false, time, chatTime}: {focus?: boolean; time?: number; chatTime?: number}) => {
  const frame = useCurrentFrame(), {fps} = useVideoConfig();
  const t = time ?? frame / fps;
  return <AbsoluteFill style={{width: 1320, height: 2868, background: '#1e1e1e', overflow: 'hidden'}}>
    <Image name="profile"/>
    {t < 2.4 && <Touch t={t} at={2.32} x={250} y={2695}/>}
    {t >= 2.4 && <Photos t={t}/>}
    {t >= 5.9 && <Offer t={t}/>}
    {t >= 10.65 && <AbsoluteFill style={{background: '#1e1e1e'}}><Image name="pending" style={{clipPath: focus ? region(565, 1320, 1155, 0) : undefined}}/></AbsoluteFill>}
    {t >= 12.2 && <AbsoluteFill style={{background: '#1e1e1e'}}><Image name="proposals" style={{clipPath: focus ? region(565, 1320, 1155, 0) : undefined}}/><Touch t={t} at={13.8} x={1100} y={680}/></AbsoluteFill>}
    {t >= 14 && (chatTime === undefined ? <Chat t={t}/> : <ClosingChat t={chatTime}/>)}
  </AbsoluteFill>;
};
