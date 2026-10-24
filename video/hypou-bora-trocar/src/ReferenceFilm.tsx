import React, {type CSSProperties} from 'react';
import {AbsoluteFill, Audio, Easing, Freeze, interpolate, OffthreadVideo, Sequence, staticFile, useCurrentFrame, useVideoConfig} from 'remotion';
import {Background, C, Logo} from './Film';
import {NativeTradeScreen} from './NativeTradeScreen';
import {ramp} from './TradeTimeline';
import {nativeTime, referenceTitles, referenceTiming} from './ReferenceTimeline';

const snappyOut = Easing.bezier(0, .6, .4, 1);
const enter = (t: number, at: number, duration = .4) => interpolate(t, [at, at + duration], [0, 1], {extrapolateLeft: 'clamp', extrapolateRight: 'clamp', easing: snappyOut});

const Words = ({text, t, at}: {text: string; t: number; at: number}) => <div style={{overflow: 'hidden', paddingBottom: 7, marginBottom: -7, whiteSpace: 'nowrap', wordSpacing: '.025em'}}>
  {text.split(' ').map((word, i) => {
    const p = enter(t, at + i * .045, .32);
    return <span key={i} style={{display: 'inline-block', whiteSpace: 'pre', fontWeight: 800, opacity: p, translate: `0 ${(1 - p) * 72}px`}}>{word}{i < text.split(' ').length - 1 ? ' ' : ''}</span>;
  })}
</div>;

const ScreenContent = () => {
  const frame = useCurrentFrame(), {fps} = useVideoConfig(), t = frame / fps;
  return <>
    <NativeTradeScreen time={nativeTime(t)} chatTime={t - referenceTiming.chatStart}/>
    <Sequence name="Gravação nativa — fotos e proposta" from={Math.round(referenceTiming.nativeStart * fps)} durationInFrames={Math.round(referenceTiming.nativeEnd * fps) - Math.round(referenceTiming.nativeStart * fps)} premountFor={fps}>
      <OffthreadVideo src={staticFile('assets/reference-film/native-iphone-edited.mp4')} muted style={{width: 1320, height: 2868}}/>
    </Sequence>
  </>;
};

const ScreenTransitions = () => {
  const frame = useCurrentFrame(), {fps} = useVideoConfig();
  const duration = Math.round(.3 * fps);
  const cut = [Math.round(referenceTiming.nativeStart * fps), Math.round(referenceTiming.nativeEnd * fps), Math.round(referenceTiming.chatStart * fps)]
    .find(at => frame >= at && frame < at + duration);
  if (cut === undefined) return <ScreenContent/>;
  const progress = ramp(frame, cut, cut + duration);
  return <AbsoluteFill style={{overflow: 'hidden'}}>
    <Freeze frame={cut - 1}><ScreenContent/></Freeze>
    {/* A barra de status e a ilha do aparelho ficam paradas durante a navegação. */}
    <AbsoluteFill style={{clipPath: 'inset(160px 0 68px)'}}>
      <AbsoluteFill style={{translate: `${-1320 * progress}px 0`}}>
        <Freeze frame={cut - 1}><ScreenContent/></Freeze>
      </AbsoluteFill>
      <AbsoluteFill style={{translate: `${1320 * (1 - progress)}px 0`}}><ScreenContent/></AbsoluteFill>
    </AbsoluteFill>
  </AbsoluteFill>;
};

export const ReferenceFilm = () => {
  const frame = useCurrentFrame(), {fps, width} = useVideoConfig(), t = frame / fps;
  const phoneIn = enter(t, 1.18, .78);
  const phoneOut = enter(t, referenceTiming.outro - .35, .35);
  const introExit = ramp(t, 1.1, 1.58);
  return <AbsoluteFill style={{fontFamily: 'Hypou Jakarta', color: C.white, background: C.ink, overflow: 'hidden'}}>
    <Background f={frame * .45} branding={false}/>

    {t < 1.6 && <div style={{position: 'absolute', left: 40, right: 40, top: 755 - introExit * 1050, textAlign: 'center', fontSize: 93, lineHeight: 1.07, letterSpacing: '-.035em', opacity: 1 - ramp(t, 1.35, 1.58)}}>
      <Words text="Tem algo" t={t} at={-.18}/>
      <div style={{color: C.cyan}}><Words text="parado aí?" t={t} at={-.08}/></div>
    </div>}

    {referenceTitles.map(title => {
      if (t < title.at || t >= title.end) return null;
      const out = ramp(t, title.end - .16, title.end);
      return <div key={title.at} data-title style={{position: 'absolute', left: 40, right: 40, top: 171, textAlign: 'center', fontSize: 58, lineHeight: 1.15, letterSpacing: '-.035em', opacity: 1 - out, translate: `0 ${-out * 24}px`}}>
        <Words text={title.first} t={t} at={title.at}/>
        <div style={{color: C.cyan}}><Words text={title.emphasis} t={t} at={title.at + .08}/></div>
      </div>;
    })}

    {t < referenceTiming.outro && <div data-phone style={{position: 'absolute', left: (width - 666) / 2, top: 390 + (1 - phoneIn) * 1550 + phoneOut * 80, opacity: 1 - phoneOut, scale: 1 - phoneOut * .035, width: 666, height: 642 * 2868 / 1320 + 24, borderRadius: 88, padding: 9, boxSizing: 'border-box', background: '#080b0b', border: '3px solid #848a85', boxShadow: '0 24px 50px #0006', '--gesture-scale': 2.2} as CSSProperties}>
      <div style={{position: 'relative', width: '100%', height: '100%', borderRadius: 75, overflow: 'hidden', background: '#1e1e1e'}}>
        <div style={{position: 'absolute', width: 1320, height: 2868, transformOrigin: '0 0', scale: 642 / 1320}}>
          <ScreenTransitions/>
        </div>
      </div>
    </div>}

    {t >= referenceTiming.outro && <div data-outro style={{position: 'absolute', left: 40, right: 40, top: '50%', textAlign: 'center', opacity: enter(t, referenceTiming.outro), transform: `translateY(-50%) scale(${.9 + .1 * enter(t, referenceTiming.outro)})`}}>
      <Logo width={680} style={{margin: '0 auto'}}/>
      <div style={{fontSize: 100, lineHeight: 1.1, fontWeight: 800, color: C.cyan, letterSpacing: '-.035em', marginTop: 30, opacity: enter(t, referenceTiming.outro + .78, .3), translate: `0 ${(1 - enter(t, referenceTiming.outro + .78, .3)) * 24}px`}}>Bora trocar?</div>
    </div>}
    <Audio src={staticFile('assets/reference-film/mix.wav')}/>
  </AbsoluteFill>;
};
