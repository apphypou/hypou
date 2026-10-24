import React from 'react';
import {AbsoluteFill,CanvasImage,Easing,Interactive,Sequence,interpolate,staticFile,useCurrentFrame,useVideoConfig} from 'remotion';
import {Audio} from '@remotion/media';
import {loadFont} from '@remotion/fonts';
loadFont({family:'Hypou Clean',url:staticFile('assets/Jakarta.ttf'),weight:'200 800'});
const fit={extrapolateLeft:'clamp',extrapolateRight:'clamp'} as const;
const smooth=Easing.bezier(.22,1,.36,1);

// Same original vector background from Bora Trocar, with color kept at the edges.
function OriginalBackground(){const frame=useCurrentFrame();const {fps}=useVideoConfig();return <AbsoluteFill style={{background:'#191A18'}}>
  <Interactive.Svg name="Fundo original — formas da vitrine" width={1080} height={1920} viewBox="0 0 1080 1920" premountFor={fps} style={{position:'absolute',translate:interpolate(frame,[0,10*fps],['0px 0px','10px 0px'],fit)}}>
    <path d="M880 -140C1070 -142 1196 19 1178 177C1160 335 1009 414 934 354C859 294 1057 202 943 124C829 46 743 -94 880 -140Z" fill="#00DEE0"/>
    <circle cx={-80} cy={1340} r={235} fill="#FF329E"/>
    <path d="M718 1770C889 1651 954 1555 1124 1583L1177 1960H512C569 1881 615 1840 718 1770Z" fill="#00DEE0"/>
    <circle cx={-73} cy={-55} r={150} fill="#FF329E"/>
  </Interactive.Svg>
</AbsoluteFill>;}

function Touch({x,y,at}:{x:number;y:number;at:number}){const frame=useCurrentFrame();const {fps}=useVideoConfig();const age=frame-at*fps;return <div style={{position:'absolute',left:x,top:y,width:0,height:0,opacity:interpolate(age,[-.3*fps,-.05*fps,.25*fps,.65*fps],[0,1,1,0],fit),translate:interpolate(age,[-.3*fps,0],['20px 44px','0px 0px'],{...fit,easing:smooth})}}>
  <div style={{position:'absolute',width:72,height:72,left:-36,top:-36,borderRadius:100,border:'3px solid #00DEE0',scale:interpolate(age,[0,.6*fps],[.6,1.5],fit),opacity:interpolate(age,[0,.6*fps],[1,0],fit)}}/>
  <div style={{position:'absolute',width:25,height:25,left:-12.5,top:-12.5,borderRadius:100,background:'#FCFCFA',border:'4px solid #00DEE0',boxShadow:'0 4px 12px #0007',scale:interpolate(age,[0,.09*fps,.24*fps],[1,.72,1],fit)}}/>
</div>;}

function ExplorePhone(){const frame=useCurrentFrame();const {fps}=useVideoConfig();return <Interactive.Div name="Explorar — aproximação do coração" premountFor={fps} style={{position:'absolute',left:80,top:440,width:920,height:1220,overflow:'hidden',opacity:interpolate(frame,[3.55*fps,3.85*fps],[1,0],fit),translate:interpolate(frame,[0,.7*fps,3.55*fps,3.85*fps],['0px 95px','0px 0px','0px 0px','0px -90px'],{...fit,easing:smooth})}}>
  <Interactive.Div name="Tela nativa Explorar" premountFor={fps} style={{position:'absolute',left:185,top:10,width:550,height:1195,borderRadius:65,overflow:'hidden',border:'5px solid #5a5b57',background:'#191A18',boxShadow:'0 22px 50px #0007',transformOrigin:'50% 85%',scale:interpolate(frame,[0,.75*fps,1.9*fps,2.65*fps],[.94,1,1,1.23],{...fit,easing:smooth}),rotate:interpolate(frame,[0,.9*fps],['5deg','0deg'],{...fit,easing:smooth})}}>
    <CanvasImage name="Captura real do HYPOU" src={staticFile('clean-preview/explore-hq.png')} premountFor={fps} style={{width:550,height:1195}}/>
    <Touch x={326} y={1012} at={3.22}/>
  </Interactive.Div>
</Interactive.Div>;}

function OfferPanel(){const frame=useCurrentFrame();const {fps}=useVideoConfig();const chosen=frame>=5.58*fps;return <Interactive.Div name="Oferta — painel e seleção" premountFor={fps} style={{position:'absolute',left:100,top:585,width:880,height:948,borderRadius:38,overflow:'hidden',border:'2px solid #41443e',background:'#1d1e1c',boxShadow:'0 25px 60px #0006',translate:interpolate(frame,[3.55*fps,4.15*fps,8.4*fps,8.85*fps],['0px 230px','0px 0px','0px 0px','0px 85px'],{...fit,easing:smooth}),opacity:interpolate(frame,[3.55*fps,3.9*fps],[0,1],fit),scale:interpolate(frame,[3.55*fps,4.2*fps,8.4*fps,8.85*fps],[.96,1,1,.94],{...fit,easing:smooth})}}>
    <CanvasImage name="Oferta sem seleção" src={staticFile('assets/capture/offer-empty.png')} premountFor={fps} style={{position:'absolute',width:880,height:1912,top:-1124,opacity:chosen?0:1}}/>
    <CanvasImage name="Oferta com MacBook selecionado" src={staticFile('assets/capture/offer-selected.png')} premountFor={fps} style={{position:'absolute',width:880,height:1912,top:-982.667,opacity:chosen?1:0}}/>
    <div style={{position:'absolute',inset:0,background:'#191A18',opacity:interpolate(frame,[8.4*fps,8.85*fps],[0,.12],fit)}}/>
    <Touch x={802} y={334} at={5.55}/>
    <Touch x={440} y={743} at={7.85}/>
</Interactive.Div>;}

function Confirmation(){const frame=useCurrentFrame();const {fps}=useVideoConfig();return <Interactive.Div name="Confirmação de envio" premountFor={fps} style={{position:'absolute',left:439,top:444,width:202,height:202,borderRadius:101,background:'#00DEE0',display:'grid',placeItems:'center',boxShadow:'0 12px 30px #0004',opacity:interpolate(frame,[8.4*fps,8.7*fps],[0,1],fit),scale:interpolate(frame,[8.4*fps,9.1*fps],[.65,1],{...fit,easing:Easing.spring({damping:24,stiffness:180}),output:'perceptual-scale'})}}>
  <svg width={94} height={94} viewBox="0 0 100 100"><path d="m20 50 20 20 40-45" fill="none" stroke="#191A18" strokeWidth={8} strokeLinecap="round" strokeLinejoin="round" pathLength={1} strokeDasharray={1} strokeDashoffset={interpolate(frame,[8.6*fps,9.15*fps],[1,0],fit)}/></svg>
</Interactive.Div>;}

function Copy({top=225,children}:{top?:number;children:React.ReactNode}){const frame=useCurrentFrame();const {fps}=useVideoConfig();return <Interactive.Div name="Instrução principal" premountFor={fps} style={{position:'absolute',left:90,top,width:900,fontSize:91,fontWeight:800,letterSpacing:-4,lineHeight:1.08,color:'#FCFCFA',opacity:interpolate(frame,[0,.18*fps],[0,1],fit),translate:interpolate(frame,[0,.45*fps],['0px 28px','0px 0px'],{...fit,easing:smooth})}}>{children}</Interactive.Div>;}

export function CleanPreview(){const {fps}=useVideoConfig();return <>
  <AbsoluteFill style={{fontFamily:'Hypou Clean',overflow:'hidden'}}>
    <OriginalBackground/>
    <Interactive.Div name="Marca HYPOU" premountFor={fps} style={{position:'absolute',left:90,top:100,width:175,height:57,overflow:'hidden'}}><CanvasImage src={staticFile('assets/logo.png')} premountFor={fps} style={{width:175}}/></Interactive.Div>
    <Sequence name="01 — descobrir" durationInFrames={1.9*fps} premountFor={fps}><Copy>Gostou de<br/><span style={{color:'#00DEE0'}}>um item?</span></Copy></Sequence>
    <Sequence name="01 — tocar no coração" from={1.9*fps} durationInFrames={1.7*fps} premountFor={fps}><Copy>Toque no<br/><span style={{color:'#00DEE0'}}>coração.</span></Copy></Sequence>
    <Sequence name="02 — escolher a oferta" from={3.6*fps} durationInFrames={3.3*fps} premountFor={fps}><Copy>Escolha o que<br/><span style={{color:'#00DEE0'}}>vai oferecer.</span></Copy></Sequence>
    <Sequence name="02 — enviar" from={6.9*fps} durationInFrames={1.5*fps} premountFor={fps}><Copy>Envie sua<br/><span style={{color:'#00DEE0'}}>proposta.</span></Copy></Sequence>
    <Sequence name="03 — confirmação" from={8.4*fps} durationInFrames={1.6*fps} premountFor={fps}><Copy top={220}>Proposta<br/><span style={{color:'#00DEE0'}}>enviada.</span></Copy></Sequence>
    <ExplorePhone/>
    <OfferPanel/>
    <Confirmation/>
    <Interactive.Div name="Crédito discreto" premountFor={fps} style={{position:'absolute',left:90,top:1765,width:660,fontSize:25,lineHeight:1.5,color:'#fcfcfab3'}}>Demonstração do app · Voz gerada por IA</Interactive.Div>
    <Audio name="Narração feminina e toques" src={staticFile('clean-preview/mix.wav')} premountFor={fps}/>
  </AbsoluteFill>
</>;}
