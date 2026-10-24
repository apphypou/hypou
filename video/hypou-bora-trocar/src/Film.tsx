import React, {type CSSProperties} from 'react';
import {AbsoluteFill, Img, staticFile, useCurrentFrame} from 'remotion';
import {loadFont} from '@remotion/fonts';

loadFont({family: 'Hypou Jakarta', url: staticFile('assets/Jakarta.ttf'), weight: '200 800'});

const C = {ink: '#191A18', cyan: '#00DEE0', pink: '#FF329E', white: '#FCFCFA'};
const clamp = (v: number) => Math.max(0, Math.min(1, v));
const ease = (f: number, start = 0, duration = 14) => 1 - Math.pow(1 - clamp((f - start) / duration), 4);
const pop = (f: number, start = 0) => {
  const t = Math.max(0, (f - start) / 30);
  return f < start ? 0 : 1 - Math.exp(-12 * t) * Math.cos(17 * t);
};
const drift = (f: number, phase = 0) => Math.sin(f / 23 + phase);
const asset = (name: string) => staticFile(`assets/${name}`);

const Position = ({x, y, children, style}: {x: number; y: number; children: React.ReactNode; style?: CSSProperties}) =>
  <div style={{position: 'absolute', left: x, top: y, ...style}}>{children}</div>;

const Spark = ({x, y, size = 70, color = C.cyan, f, delay = 0}: {x: number; y: number; size?: number; color?: string; f: number; delay?: number}) =>
  <Position x={x} y={y} style={{width: size, height: size, transform: `rotate(${Math.sin(f / 26) * 13}deg) scale(${pop(f, delay)})`}}>
    <svg viewBox="0 0 100 100" width="100%" height="100%"><path d="M50 4C53 34 65 46 96 50C65 53 53 66 50 96C46 66 35 54 4 50C35 46 46 34 50 4Z" fill={color}/></svg>
  </Position>;

const Arrow = ({x, y, f, delay = 0, color = C.cyan, rotate = 0, size = 210}: {x: number; y: number; f: number; delay?: number; color?: string; rotate?: number; size?: number}) => {
  const draw = ease(f, delay, 20);
  return <Position x={x} y={y} style={{width: size, height: size, transform: `rotate(${rotate}deg)`}}>
    <svg width="100%" height="100%" viewBox="0 0 220 220" fill="none" stroke={color} strokeWidth="10" strokeLinecap="round" strokeLinejoin="round">
      <path d="M26 175C10 73 92 5 167 51C200 71 201 122 186 153" pathLength="1" strokeDasharray="1" strokeDashoffset={1 - draw}/>
      <path d="M161 133L185 161L207 131" opacity={ease(f, delay + 13, 6)}/>
    </svg>
  </Position>;
};

const Logo = ({width = 190, style}: {width?: number; style?: CSSProperties}) =>
  <div style={{width, height: width * .322, overflow: 'hidden', ...style}}>
    <Img src={asset('logo.png')} style={{width, display: 'block'}}/>
  </div>;

const Background = ({f, variant = 0, branding = true}: {f: number; variant?: number; branding?: boolean}) => {
  const sway = Math.sin(f / 45) * 16;
  return <AbsoluteFill style={{background: C.ink, overflow: 'hidden'}}>
    <svg width="100%" height="100%" viewBox="0 0 1080 1920" preserveAspectRatio="none" style={{position: 'absolute'}}>
      <g transform={`translate(${sway} 0)`}>
        <path d={variant % 2 ? 'M850 -90C1190 -50 1230 251 1035 386C963 436 870 378 923 281C975 188 821 178 806 66Z' : 'M880 -140C1070 -142 1196 19 1178 177C1160 335 1009 414 934 354C859 294 1057 202 943 124C829 46 743 -94 880 -140Z'} fill={C.cyan}/>
        <circle cx={variant % 2 ? 18 : -80} cy={variant % 2 ? 1640 : 1340} r="235" fill={C.pink}/>
        <path d="M718 1770C889 1651 954 1555 1124 1583L1177 1960H512C569 1881 615 1840 718 1770Z" fill={C.cyan}/>
        <circle cx="-73" cy="-55" r="150" fill={C.pink}/>
      </g>
    </svg>
    {branding && <>
      <Position x={78} y={84}><Logo/></Position>
      <Position x={810} y={108} style={{fontSize: 18, letterSpacing: 3.1, color: C.white, fontWeight: 700}}>BORA TROCAR</Position>
    </>}
  </AbsoluteFill>;
};

const TitleLine = ({children, f, delay = 0, color = C.white, size = 122, rotate = 0}: {children: React.ReactNode; f: number; delay?: number; color?: string; size?: number; rotate?: number}) =>
  <div style={{fontSize: size, fontWeight: 800, letterSpacing: '-.035em', wordSpacing: '.025em', lineHeight: 1.065, color, opacity: ease(f, delay, 7), transform: `translateY(${(1 - ease(f, delay, 13)) * 100}px) rotate(${rotate * (1 - ease(f, delay, 22))}deg)`, whiteSpace: 'nowrap'}}>{children}</div>;

const Footer = ({children}: {children: React.ReactNode}) =>
  <Position x={80} y={1808} style={{fontSize: 27, fontWeight: 600, letterSpacing: '-.025em', color: C.white}}>{children}</Position>;

// Native simulator captures: the approved luxury inventory in the real HYPOU UI.
// The account data is an isolated fixture; gestures are reconstructed for the film.
const SW = 1320;
const SH = 2868;
const Shot = ({name, style}: {name: string; style?: CSSProperties}) => <Img src={asset(`capture/${name}.png`)} style={{position: 'absolute', width: '100%', height: '100%', objectFit: 'fill', ...style}}/>;

const Touch = ({f, at, x, y, endX = x, endY = y, duration = 0}: {f: number; at: number; x: number; y: number; endX?: number; endY?: number; duration?: number}) => {
  const t = f - at;
  if (t < -9 || t > duration + 20) return null;
  const travel = ease(t, 0, Math.max(1, duration));
  const px = x + (endX - x) * travel, py = y + (endY - y) * travel;
  const alpha = ease(t, -9, 7) * (1 - ease(t, duration + 9, 11));
  return <>
    {duration > 0 && <svg viewBox="0 0 1320 2868" width="100%" height="100%" style={{position:'absolute', opacity: alpha * .65}}><path d={`M${x} ${y} L${px} ${py}`} stroke={C.cyan} strokeWidth="14" strokeLinecap="round" strokeDasharray="18 24"/></svg>}
    <div style={{position:'absolute', left: `${px / SW * 100}%`, top:`${py / SH * 100}%`, width:112, height:112, transform:`translate(-50%,-50%) scale(${.7 + ease(t,-6,8) * .3})`, opacity:alpha}}>
      <div style={{position:'absolute',inset:-25,border:'5px solid white',borderRadius:'50%',transform:`scale(${1 + ease(t,0,16) * .7})`,opacity:1-ease(t,0,18)}}/>
      <div style={{position:'absolute',inset:6,borderRadius:'50%',background:'#ffffffd9',border:`8px solid ${C.cyan}`,boxShadow:'0 7px 25px #0008'}}/>
    </div>
  </>;
};

const Swipe = ({f, at = 37}: {f: number; at?: number}) => {
  const t=ease(f,at,19);
  return <>
    <Shot name="luxury-house"/>
    <div style={{position:'absolute',inset:0,transform:`translateX(${-t * 125}%) rotate(${-t * 11}deg)`,transformOrigin:'50% 80%',opacity:1-ease(f,at+16,5)}}><Shot name="luxury-yacht"/></div>
    <div style={{position:'absolute',inset:0,clipPath:'inset(92% 0 0 0)'}}><Shot name="luxury-house"/></div>
    <Touch f={f} at={at} x={1050} y={1200} endX={200} endY={1250} duration={19}/>
  </>;
};

const Phone = ({children,width=602}: {children:React.ReactNode;width?:number}) => <div style={{width,height:(width-24)*SH/SW+24,boxSizing:'border-box',padding:9,background:'#070909',borderRadius:87,border:'3px solid #565955',boxShadow:'0 26px 70px #0007',position:'relative'}}><div style={{position:'relative',width:'100%',height:'100%',borderRadius:75,overflow:'hidden',background:'#1c1c1c'}}>{children}</div></div>;

const Badge=({children,f,at=0,color=C.cyan}: {children:React.ReactNode;f:number;at?:number;color?:string})=><div style={{background:color,color:C.ink,borderRadius:60,padding:'20px 32px',fontSize:30,fontWeight:800,transform:`scale(${pop(f,at)}) rotate(-4deg)`,boxShadow:'0 15px 30px #0005',whiteSpace:'nowrap'}}>{children}</div>;

const Intro=({f}:{f:number})=><AbsoluteFill>
  <Background f={f}/>
  <Position x={77} y={245}><TitleLine f={f+6} size={132}>Sua próxima</TitleLine><TitleLine f={f} delay={4} size={145} color={C.cyan}>troca?</TitleLine></Position>
  <Position x={248} y={555 + (1-ease(f,6,26))*280 + drift(f)*12} style={{transform:`rotate(${-5+ease(f,10,65)*6}deg) scale(.92)`}}><Phone><Shot name="luxury-yacht"/></Phone></Position>
  <Position x={63} y={1245}><Badge f={f} at={27} color={C.pink}>Bora descobrir.</Badge></Position>
  <Arrow x={71} y={740} f={f} delay={16} rotate={-25} size={210}/>
  <Spark x={872} y={586} f={f} delay={19} size={100} color={C.pink}/>
  <Footer>Um mundo de possibilidades no HYPOU.</Footer>
</AbsoluteFill>;

const Explore=({f}:{f:number})=>{
  const filters=ease(f,91,12);
  return <AbsoluteFill>
    <Background f={f} variant={1}/>
    <Position x={78} y={225}><TitleLine f={f+5} size={126}>Deslize.</TitleLine><TitleLine f={f} delay={3} size={126} color={C.cyan}>Descubra.</TitleLine></Position>
    <Position x={224} y={487+drift(f)*4}><Phone width={610}>
      <Swipe f={f}/>
      {f>=91&&<div style={{position:'absolute',inset:0,clipPath:'inset(49% 0 0 0)',transform:`translateY(${(1-filters)*53}%)`}}><Shot name={f>=126?'luxury-filters-selected':'luxury-filters-yacht'}/></div>}
      <Touch f={f} at={90} x={1220} y={540}/>
      <Touch f={f} at={125} x={600} y={1920}/>
    </Phone></Position>
    <Position x={65} y={1233}><Badge f={f} at={12}>{f<76?'Deslize para explorar.':'Toque e filtre.'}</Badge></Position>
    <Spark x={897} y={623} f={f} delay={23} size={74}/>
    <Footer>Encontre o que combina com você.</Footer>
  </AbsoluteFill>;
};

const Proposals=({f}:{f:number})=><AbsoluteFill>
  <Background f={f}/>
  <Position x={78} y={230}><TitleLine f={f+5} size={118}>Suas propostas.</TitleLine><TitleLine f={f} delay={4} size={118} color={C.cyan}>Tudo junto.</TitleLine></Position>
  <Position x={233} y={492+drift(f)*6} style={{transform:`rotate(${(1-ease(f,0,22))*5}deg)`}}><Phone width={608}><Shot name="luxury-proposals"/><Touch f={f} at={114} x={1095} y={680}/></Phone></Position>
  <Position x={70} y={1415}><Badge f={f} at={18} color={C.pink}>MacBook ↔ iPhone</Badge></Position>
  <Arrow x={841} y={749} f={f} delay={51} rotate={135} size={178}/>
  <Spark x={71} y={796} f={f} delay={31} size={58}/>
  <Footer>Toque no chat para continuar a conversa.</Footer>
</AbsoluteFill>;

const Chat=({f}:{f:number})=>{
 const sent=ease(f,84,5);
 return <AbsoluteFill>
  <Background f={f} variant={1}/>
  <Position x={78} y={228}><TitleLine f={f+5} size={113}>Uma boa troca.</TitleLine><TitleLine f={f} delay={4} size={113} color={C.cyan}>Uma conversa.</TitleLine></Position>
  <Position x={231} y={494+drift(f)*5}><Phone width={608}>
    <Shot name={f<38?"luxury-chat-top":"luxury-chat-typed"}/>
    <div style={{position:'absolute',inset:0,opacity:sent}}><Shot name="luxury-chat"/></div>
    <Touch f={f} at={32} x={530} y={2670}/>
    <Touch f={f} at={80} x={1205} y={2670}/>

  </Phone></Position>

  <Spark x={881} y={1110} f={f} delay={35} size={72} color={C.pink}/>
  <Footer>Converse. Combine. Dê o próximo passo.</Footer>
 </AbsoluteFill>;
};

const Outro=({f}:{f:number})=><AbsoluteFill>
 <Background f={f}/>
 <Position x={78} y={315}><TitleLine f={f+5} size={105}>Troque o que tem.</TitleLine><div style={{height:22}}/><TitleLine f={f} delay={4} size={105} color={C.cyan}>Encontre o</TitleLine><TitleLine f={f} delay={7} size={105} color={C.cyan}>que quer.</TitleLine></Position>
 <Position x={185} y={1062} style={{transform:`scale(${.94+.06*pop(f,10)})`}}><Logo width={710}/></Position>
 <Arrow x={775} y={1291} f={f} delay={21} rotate={77} size={240} color={C.pink}/>
 <Spark x={98} y={951} f={f} delay={19} size={80}/>
 <Spark x={869} y={885} f={f} delay={31} size={86} color={C.pink}/>
 <Position x={302} y={1517}><div style={{padding:'27px 62px',borderRadius:72,background:C.cyan,color:C.ink,fontSize:52,fontWeight:800,letterSpacing:'-.04em',transform:`scale(${pop(f,26)})`}}>hypou.app ↗</div></Position>
 <Position x={79} y={1808} style={{fontSize:23,fontWeight:600,color:'#fcfcfabf'}}>Demonstração com dados fictícios • Voz gerada por IA</Position>
</AbsoluteFill>;

const Wipe=({f}:{f:number})=>{
 const boundaries=[90,240,360,570];const b=boundaries.find(v=>f>=v-4&&f<v+5);if(b===undefined)return null;
 return <div style={{position:'absolute',top:-150,left:-1400+(f-b+4)/9*2850,width:640,height:2300,background:boundaries.indexOf(b)%2?C.pink:C.cyan,borderRadius:200,transform:'rotate(-14deg)'}}/>;
};
const Frame=({frame}:{frame:number})=><AbsoluteFill style={{fontFamily:'Hypou Jakarta',background:C.ink,color:C.white,overflow:'hidden'}}>
 {frame<90?<Intro f={frame}/>:frame<240?<Explore f={frame-90}/>:frame<360?<Proposals f={frame-240}/>:frame<570?<Chat f={frame-360}/>:<Outro f={frame-570}/>}
 <Wipe f={frame}/>
</AbsoluteFill>;
export const Film=()=> <Frame frame={useCurrentFrame()}/>;
export const ShortFilm=()=>{const f=useCurrentFrame();const mapped=f<42?90+f*2:f<68?181+(f-42)*2:f<96?280+(f-68)*2.7:570+(f-96)*149/144;return <Frame frame={mapped}/>;};

export {C, ease, pop, drift, Position, Spark, Arrow, Logo, Background, TitleLine, Footer, Phone, Badge};
