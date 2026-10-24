import React, {type CSSProperties} from 'react';
import {AbsoluteFill, Audio, Img, Sequence, staticFile, useCurrentFrame, useVideoConfig} from 'remotion';
import {C, ease, pop, Position, Spark, Arrow, Logo, Background, TitleLine, Footer, Phone, Badge} from './Film';

const source = (name: string) => staticFile(`assets/tutorial/${name}.png`);
const Screen = ({name, style}: {name: string; style?: CSSProperties}) =>
  <Img src={source(name)} style={{position: 'absolute', inset: 0, width: '100%', height: '100%', ...style}}/>;

// Capturas nativas do tutorial; os gestos são reconstruídos para a montagem.
const Tap = ({f, at, x, y, toX = x, toY = y, duration = 0}: {f: number; at: number; x: number; y: number; toX?: number; toY?: number; duration?: number}) => {
  const t = f - at;
  const move = ease(t, 0, Math.max(1, duration));
  const alpha = ease(t, -6, 5) * (1 - ease(t, duration + 5, 10));
  return <div style={{position: 'absolute', left: `${(x + (toX - x) * move) / 1320 * 100}%`, top: `${(y + (toY - y) * move) / 2868 * 100}%`, width: 38, height: 38, transform: 'translate(-50%,-50%)', opacity: alpha}}>
    <div style={{position: 'absolute', inset: -16, border: '3px solid white', borderRadius: '50%', transform: `scale(${.6 + ease(t, 0, 16) * .9})`, opacity: 1 - ease(t, duration + 1, 14)}}/>
    <div style={{position: 'absolute', inset: 0, borderRadius: '50%', background: '#ffffffeb', border: `4px solid ${C.cyan}`, boxShadow: '0 4px 18px #0006', transform: `scale(${.85 + .15 * pop(t + 6)})`}}/>
  </div>;
};

const Hero = ({f, children, tilt = -2, zoom = 1}: {f: number; children: React.ReactNode; tilt?: number; zoom?: number}) => <Position x={248} y={550} style={{transformOrigin: '50% 48%', transform: `perspective(2200px) translateY(${(1 - ease(f, 0, 22)) * 170 - ease(f, 0, 150) * 20}px) rotateY(${(1 - ease(f, 0, 32)) * -12 + Math.sin(f / 60) * 2}deg) rotateZ(${tilt + (1 - ease(f, 0, 28)) * 6}deg) scale(${(.92 + .08 * ease(f, 0, 30)) * zoom})`}}>
  <Phone width={584}>{children}</Phone>
</Position>;

const Crop = ({name, x, y, width, height, outputWidth, style}: {name: string; x: number; y: number; width: number; height: number; outputWidth: number; style?: CSSProperties}) => {
  const scale = outputWidth / width;
  return <div style={{width: outputWidth, height: height * scale, overflow: 'hidden', position: 'relative', borderRadius: 26, boxShadow: '0 24px 65px #0007', ...style}}>
    <Img src={source(name)} style={{position: 'absolute', width: 1320 * scale, height: 2868 * scale, left: -x * scale, top: -y * scale}}/>
  </div>;
};

export const MotionHook = () => {
  const f = useCurrentFrame();
  return <AbsoluteFill>
    <Background f={f}/>
    <Position x={78} y={236}><TitleLine f={f + 6} size={126}>Seu próximo</TitleLine><TitleLine f={f} delay={4} size={145} color={C.cyan}>achado?</TitleLine></Position>
    <Hero f={f} tilt={-4}><Screen name="luxury-yacht"/></Hero>
    <Arrow x={73} y={713} f={f} delay={11} size={190} rotate={-20}/>
    <Spark x={869} y={625} size={85} f={f} delay={18} color={C.pink}/>
    <Position x={81} y={1515}><Badge f={f} at={23} color={C.pink}>Bora descobrir.</Badge></Position>
    <Footer>Um mundo de possibilidades no HYPOU.</Footer>
  </AbsoluteFill>;
};

export const MotionExplore = () => {
  const f = useCurrentFrame();
  const swipe = ease(f, 20, 19);
  const gallery = ease(f, 85, 11);
  return <AbsoluteFill>
    <Background f={f} variant={1}/>
    <Position x={78} y={228}><TitleLine f={f + 5} size={126}>Deslize.</TitleLine><TitleLine f={f} delay={3} size={126} color={C.cyan}>Descubra.</TitleLine></Position>
    <Hero f={f} tilt={1.2} zoom={1 + ease(f, 69, 22) * .035}>
      {f < 61 ? <>
        <Screen name="luxury-house"/>
        <div style={{position: 'absolute', inset: 0, clipPath: 'inset(7% 0 8% 0)', transform: `translateX(${-swipe * 125}%) rotate(${-swipe * 10}deg)`, transformOrigin: '50% 80%'}}><Screen name="luxury-yacht"/></div>
        <div style={{position: 'absolute', inset: 0, clipPath: 'inset(0 0 93% 0)'}}><Screen name="luxury-yacht"/></div>
        <Tap f={f} at={20} x={1070} y={1200} toX={220} toY={1260} duration={19}/>
      </> : <>
        <Screen name="photo-two"/>
        <div style={{position: 'absolute', inset: 0, clipPath: 'inset(7% 0 8% 0)', transform: `translateX(${-gallery * 100}%)`}}><Screen name="explore"/></div>
        <div style={{position: 'absolute', inset: 0, clipPath: 'inset(92% 0 0 0)'}}><Screen name="explore"/></div>
        <Tap f={f} at={82} x={1180} y={1240}/>
      </>}
    </Hero>
    <Spark x={885} y={709} size={70} f={f} delay={15}/>
    <Position x={76} y={1642}><Badge f={f} at={17} color={f < 61 ? C.cyan : C.pink}>{f < 61 ? 'Seu próximo achado.' : 'Veja cada detalhe.'}</Badge></Position>
    <Footer>Encontre o que combina com você.</Footer>
  </AbsoluteFill>;
};

export const MotionOffer = () => {
  const f = useCurrentFrame();
  const sheet = ease(f, 17, 10);
  const lift = ease(f, 64, 13) * (1 - ease(f, 102, 10));
  return <AbsoluteFill>
    <Background f={f}/>
    <Position x={78} y={228}><TitleLine f={f + 5} size={126}>Gostou?</TitleLine><TitleLine f={f} delay={3} size={126} color={C.cyan}>Bora trocar.</TitleLine></Position>
    <Hero f={f} tilt={-1} zoom={1 + ease(f, 49, 70) * .025}>
      <Screen name="explore"/>
      {f >= 17 && <>
        <div style={{position: 'absolute', inset: 0, clipPath: 'inset(0 0 49% 0)', opacity: sheet}}><Screen name="offer-empty"/></div>
        <div style={{position: 'absolute', inset: 0, clipPath: 'inset(51% 0 0 0)', transform: `translateY(${(1 - sheet) * 51}%)`}}><Screen name={f < 46 ? 'offer-empty' : 'offer-selected'}/></div>
      </>}
      <Tap f={f} at={8} x={790} y={2430}/>
      <Tap f={f} at={44} x={670} y={1960}/>
      <Tap f={f} at={126} x={650} y={2590}/>
    </Hero>
    <Position x={99} y={1035} style={{opacity: lift, transformOrigin: '50% 100%', transform: `perspective(1600px) translateY(${(1 - lift) * 100}px) rotateY(${-6 * lift}deg) rotateZ(${-3 * lift}deg) scale(${.85 + lift * .15})`}}>
      <Crop name="offer-selected" x={50} y={1852} width={1220} height={246} outputWidth={880}/>
    </Position>
    <Arrow x={849} y={1330} f={f} delay={102} rotate={110} size={164} color={C.pink}/>
    <Spark x={90} y={740} f={f} delay={24} size={68}/>
    <Footer>Ofereça seu item e envie uma proposta.</Footer>
  </AbsoluteFill>;
};

export const MotionConnect = () => {
  const f = useCurrentFrame();
  const chat = f >= 66;
  const focus = ease(f, 132, 12);
  return <AbsoluteFill>
    <Background f={f} variant={1}/>
    <Position x={78} y={228}><TitleLine f={f + 5} size={108}>Uma boa troca</TitleLine><TitleLine f={f} delay={3} size={108} color={C.cyan}>começa no chat.</TitleLine></Position>
    <Hero f={f} tilt={chat ? -1.2 : 1.2}>
      <Screen name={f < 33 ? 'pending' : f < 66 ? 'proposals' : f < 123 ? 'chat-typed' : 'chat'}/>
      <Tap f={f} at={60} x={1095} y={680}/>
      <Tap f={f} at={119} x={1205} y={2670}/>
    </Hero>
    {chat && <Position x={94} y={1010} style={{opacity: focus, transform: `perspective(1600px) translateY(${(1 - focus) * 65}px) rotateY(${focus * 4}deg) rotateZ(${-focus * 3}deg) scale(${.92 + .08 * focus})`}}>
      <Crop name="chat-typed" x={49} y={1219} width={750} height={207} outputWidth={815}/>
    </Position>}
    <Spark x={883} y={1335} f={f} delay={23} size={71} color={C.pink}/>
    <Footer>{f < 33 ? 'Acompanhe suas propostas.' : f < 66 ? 'Exemplo após o aceite da proposta.' : 'Converse e combine os detalhes.'}</Footer>
  </AbsoluteFill>;
};

export const MotionEnd = () => {
  const f = useCurrentFrame();
  return <AbsoluteFill>
    <Background f={f}/>
    <Position x={78} y={298}><TitleLine f={f + 5} size={105}>Troque o que tem.</TitleLine><div style={{height: 24}}/><TitleLine f={f} delay={4} size={105} color={C.cyan}>Encontre o</TitleLine><TitleLine f={f} delay={7} size={105} color={C.cyan}>que quer.</TitleLine></Position>
    <Position x={185} y={1022} style={{transform: `scale(${.9 + .1 * pop(f, 8)})`}}><Logo width={710}/></Position>
    <Arrow x={765} y={1240} f={f} delay={15} rotate={77} size={225} color={C.pink}/>
    <Spark x={102} y={925} f={f} delay={17} size={80}/>
    <Spark x={866} y={819} f={f} delay={25} size={85} color={C.pink}/>
    <Position x={302} y={1495}><div style={{padding: '27px 62px', borderRadius: 72, background: C.cyan, color: C.ink, fontSize: 52, fontWeight: 800, letterSpacing: '-.04em', transform: `scale(${pop(f, 21)})`}}>hypou.app ↗</div></Position>
    <Position x={79} y={1795} style={{fontSize: 23, fontWeight: 600, color: '#fcfcfabf'}}>Demonstração com dados fictícios • Requer conta</Position>
  </AbsoluteFill>;
};

const MotionWipe = () => {
  const f = useCurrentFrame();
  const {fps} = useVideoConfig();
  const beat = [2.4, 6.8, 11.6, 17].find(t => Math.abs(f - t * fps) < 7);
  if (beat === undefined) return null;
  const t = (f - beat * fps + 7) / 14;
  return <div style={{position: 'absolute', top: -300, left: -3000 + t * 5000, width: 2100, height: 2600, borderRadius: 240, background: beat === 6.8 || beat === 17 ? C.pink : C.cyan, transform: 'rotate(-12deg)'}}/>;
};

export const TutorialMotion = () => {
  const {fps} = useVideoConfig();
  return <AbsoluteFill style={{fontFamily: 'Hypou Jakarta', background: C.ink, color: C.white, overflow: 'hidden'}}>
    <Sequence name="Seu próximo achado" durationInFrames={2.4 * fps} premountFor={fps}><MotionHook/></Sequence>
    <Sequence name="Deslize e veja as fotos" from={2.4 * fps} durationInFrames={4.4 * fps} premountFor={fps}><MotionExplore/></Sequence>
    <Sequence name="Monte e envie uma proposta" from={6.8 * fps} durationInFrames={4.8 * fps} premountFor={fps}><MotionOffer/></Sequence>
    <Sequence name="Da proposta ao chat" from={11.6 * fps} durationInFrames={5.4 * fps} premountFor={fps}><MotionConnect/></Sequence>
    <Sequence name="Bora trocar" from={17 * fps} durationInFrames={3 * fps} premountFor={fps}><MotionEnd/></Sequence>
    <Audio src={staticFile('assets/tutorial/mix.wav')}/>
    <MotionWipe/>
  </AbsoluteFill>;
};
