import React from 'react';
import {AbsoluteFill, Audio, staticFile, useCurrentFrame, useVideoConfig} from 'remotion';
import {C, Logo} from './Film';
import {NativeTradeScreen} from './NativeTradeScreen';
import {cameraAt, ramp, story} from './TradeTimeline';

const Heading = ({t}: {t: number}) => <div style={{position: 'absolute', left: 72, top: 207, width: 936}}>
  {story.map((line, i) => {
    const start = i ? ramp(t, line.at, line.at + .28) : 1;
    const end = story[i + 1] ? 1 - ramp(t, story[i + 1].at - .16, story[i + 1].at + .1) : 1;
    return <div key={line.at} style={{position: 'absolute', width: '100%', opacity: start * end, translate: `0 ${(1 - start) * 35 - (1 - end) * 25}px`, fontSize: line.size, fontWeight: 800, letterSpacing: '-.045em', lineHeight: 1.15}}>
      <div style={{whiteSpace: 'nowrap'}}>{line.first}</div><div style={{whiteSpace: 'nowrap', color: C.cyan}}>{line.second}</div>
    </div>;
  })}
</div>;

export const TradeFilm = () => {
  const t = useCurrentFrame() / useVideoConfig().fps;
  const camera = cameraAt(t), scale = 936 / camera.view;
  const nativeTop = t >= 10.65 && t < 14 ? 530 : camera.top;
  const end = ramp(t, 17.6, 18.4);
  return <AbsoluteFill style={{background: C.ink, color: C.white, fontFamily: 'Hypou Jakarta', overflow: 'hidden'}}>
    <svg width="1080" height="1920" viewBox="0 0 1080 1920" style={{position: 'absolute'}}>
      <path d="M980 -95C1150 -25 1190 180 1115 290C1058 371 975 346 982 270C996 135 870 145 879 45C883 1 920 -66 980 -95Z" fill={C.cyan}/>
      <circle cx={-150 + ramp(t, 2, 17) * 25} cy="1560" r="238" fill={C.pink}/>
      <path d="M860 1900C948 1810 1042 1715 1160 1774L1190 1980H746Z" fill={C.cyan}/>
    </svg>
    <div style={{position: 'absolute', left: 72, top: 84, opacity: 1 - end}}><Logo width={196}/></div>
    <Heading t={t}/>
    <div style={{position: 'absolute', left: 72, top: camera.y, width: 936, height: camera.height, borderRadius: 44, overflow: 'hidden', background: '#1e1e1e', boxShadow: '0 38px 90px #0006', border: '1px solid #ffffff20', transform: `perspective(2200px) rotateY(${camera.tilt * 1.3}deg) rotateZ(${camera.tilt}deg)`}}>
      <div style={{position: 'absolute', left: -(1320 - camera.view) / 2 * scale, top: -nativeTop * scale, width: 1320, height: 2868, transformOrigin: '0 0', scale}}><NativeTradeScreen focus/></div>
    </div>
    <div style={{position: 'absolute', left: 250, top: 1290, opacity: end, translate: `0 ${(1 - end) * 45}px`}}><Logo width={580}/></div>
    <div style={{position: 'absolute', left: 72, top: 1818, fontSize: 36, fontWeight: 600, letterSpacing: '-.025em', color: '#fcfcfac9'}}>Dados de demonstração • Requer conta</div>
    <Audio src={staticFile('assets/trade-film/mix.wav')}/>
  </AbsoluteFill>;
};

export const TradeStorePreview = () => {
  const t = useCurrentFrame() / useVideoConfig().fps;
  const line = t >= 17.4 ? {first: 'HYPOU.', second: 'Sua próxima troca.'} : [...story].reverse().find(s => t >= s.at) ?? story[0];
  return <AbsoluteFill style={{background: '#1e1e1e', color: C.white, fontFamily: 'Hypou Jakarta', overflow: 'hidden'}}>
    <div style={{position: 'absolute', left: 44, right: 44, top: 42, fontSize: 53, fontWeight: 800, letterSpacing: '-.03em', lineHeight: 1.15}}>{line.first}<br/><span style={{color: C.cyan}}>{line.second}</span></div>
    <div style={{position: 'absolute', left: 61, top: 174, width: 764, height: 1660, overflow: 'hidden'}}>
      <div style={{position: 'absolute', width: 1320, height: 2868, transformOrigin: '0 0', scale: 764 / 1320}}><NativeTradeScreen/></div>
    </div>
    <div style={{position: 'absolute', left: 44, top: 1865, fontSize: 30, fontWeight: 600}}>Dados de demonstração • Requer conta</div>
    <Audio src={staticFile('assets/trade-film/mix.wav')}/>
  </AbsoluteFill>;
};
