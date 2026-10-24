// @inspect font
const FONT = "Plus Jakarta Sans";
// @inspect color
const BACKGROUND = "#191A18";

export default function HypouPreview() {
 return <stage id="hypou-stage" background="#242522" camera={[0.3, 0, 0, 0.3, 180, -31.71]}>
  <scene id="hypou-preview" name="HYPOU · tutorial clean · agente" width={1080} height={1920} fill={BACKGROUND} workarea={[0,10]} active playhead={1.5} timeline={[42.86, -0.19, 0]}>
   <html id="original-background" name="Fundo original da vitrine" width={1080} height={1920} end={10}>
    <svg width="1080" height="1920" viewBox="0 0 1080 1920">
     <path d="M880 -140C1070 -142 1196 19 1178 177C1160 335 1009 414 934 354C859 294 1057 202 943 124C829 46 743 -94 880 -140Z" fill="#00DEE0" />
     <circle cx="-80" cy="1340" r="235" fill="#FF329E" />
     <path d="M718 1770C889 1651 954 1555 1124 1583L1177 1960H512C569 1881 615 1840 718 1770Z" fill="#00DEE0" />
     <circle cx="-73" cy="-55" r="150" fill="#FF329E" />
    </svg>
   </html>
   <image id="brand" name="HYPOU" src="logo.png" x={90} y={100} width={175} height={57} objectFit="contain" end={10} />
   <group id="explore" name="Explorar · aproximar e curtir" start={0} end={3.85}>
    <rect id="explore-viewport" clipPath x={80} y={440} width={920} height={1220} />
    <image id="native-phone" name="Tela real do HYPOU" src="explore.png" x={265} y={450} width={550} height={1195} objectFit="fill" cornerRadius={62} end={3.85}>
     <stroke id="phone-edge" color="#666761" width={4} />
     <shadow id="phone-shadow" color="#000000" opacity={.3} blur={30} offsetY={16} />
<keyframeTrack id="phone-x" property="x"><keyframe id="phone-x-0" time={0} value={265} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="phone-x-1" time={1.9} value={265} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="phone-x-2" time={2.65} value={224} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack><keyframeTrack id="phone-y" property="y"><keyframe id="phone-y-0" time={0} value={540} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="phone-y-1" time={0.65} value={450} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="phone-y-2" time={1.9} value={450} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="phone-y-3" time={2.65} value={300} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack><keyframeTrack id="phone-width" property="width"><keyframe id="phone-width-0" time={0} value={550} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="phone-width-1" time={1.9} value={550} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="phone-width-2" time={2.65} value={632} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack><keyframeTrack id="phone-height" property="height"><keyframe id="phone-height-0" time={0} value={1195} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="phone-height-1" time={1.9} value={1195} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="phone-height-2" time={2.65} value={1374} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack></image><keyframeTrack id="phone-exit" property="opacity"><keyframe id="phone-exit-0" time={0} value={1} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="phone-exit-1" time={3.55} value={1} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="phone-exit-2" time={3.85} value={0} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack><group id="toque-coracao" name="toque-coracao" x={599} y={1464} start={3.0} end={3.7}>
 <rect id="toque-coracao-ring" x={-28} y={-28} width={56} height={56} cornerRadius={100} end={.7}>
 <stroke id="toque-coracao-ring-stroke" color="#00DEE0" width={3} />
 <keyframeTrack id="toque-coracao-ring-size" property="scale"><keyframe id="toque-coracao-ring-size-0" time={0} value={0.65} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="toque-coracao-ring-size-1" time={0.22} value={0.65} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="toque-coracao-ring-size-2" time={0.7} value={1.7} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="toque-coracao-ring-x" property="offsetX"><keyframe id="toque-coracao-ring-x-0" time={0} value={10} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="toque-coracao-ring-x-1" time={0.22} value={10} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="toque-coracao-ring-x-2" time={0.7} value={-20} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="toque-coracao-ring-y" property="offsetY"><keyframe id="toque-coracao-ring-y-0" time={0} value={10} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="toque-coracao-ring-y-1" time={0.22} value={10} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="toque-coracao-ring-y-2" time={0.7} value={-20} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="toque-coracao-ring-fade" property="opacity"><keyframe id="toque-coracao-ring-fade-0" time={0} value={0} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="toque-coracao-ring-fade-1" time={0.21} value={0} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="toque-coracao-ring-fade-2" time={0.22} value={1} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="toque-coracao-ring-fade-3" time={0.7} value={0} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 </rect>
 <rect id="toque-coracao-dot" x={-12} y={-12} width={24} height={24} cornerRadius={20} fill="#FCFCFA" end={.7}>
 <stroke id="toque-coracao-dot-stroke" color="#00DEE0" width={4} />
 <keyframeTrack id="toque-coracao-dot-x" property="offsetX"><keyframe id="toque-coracao-dot-x-0" time={0} value={24} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="toque-coracao-dot-x-1" time={0.22} value={0} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="toque-coracao-dot-y" property="offsetY"><keyframe id="toque-coracao-dot-y-0" time={0} value={45} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="toque-coracao-dot-y-1" time={0.22} value={0} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="toque-coracao-dot-fade" property="opacity"><keyframe id="toque-coracao-dot-fade-0" time={0} value={0} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="toque-coracao-dot-fade-1" time={0.12} value={1} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="toque-coracao-dot-fade-2" time={0.42} value={1} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="toque-coracao-dot-fade-3" time={0.7} value={0} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 </rect>
 </group></group><group id="offer" name="Montar oferta" x={100} y={585} start={3.55} end={10}>
 <rect id="offer-clip" clipPath width={880} height={948} cornerRadius={38} />
 <rect id="offer-base" width={880} height={948} cornerRadius={38} fill="#1d1e1c" end={6.45} />
 <sequence id="offer-states" name="Seleção do MacBook">
  <image id="offer-empty" name="Oferta sem seleção" src="offer-empty.png" width={880} height={1912} y={-1124} start={0} end={2.03} objectFit="fill" />
  <image id="offer-selected" name="MacBook selecionado" src="offer-selected.png" width={880} height={1912} y={-982.667} start={2.03} end={6.45} objectFit="fill" />
 </sequence>
<keyframeTrack id="offer-entry" property="offsetY"><keyframe id="offer-entry-0" time={0} value={230} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="offer-entry-1" time={0.6} value={0} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="offer-entry-2" time={4.85} value={0} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="offer-entry-3" time={5.3} value={85} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack><keyframeTrack id="offer-fade" property="opacity"><keyframe id="offer-fade-0" time={0} value={0} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="offer-fade-1" time={0.28} value={1} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack><group id="selecionar-item" name="selecionar-item" x={802} y={334} start={1.78} end={2.48}>
 <rect id="selecionar-item-ring" x={-28} y={-28} width={56} height={56} cornerRadius={100} end={.7}>
 <stroke id="selecionar-item-ring-stroke" color="#00DEE0" width={3} />
 <keyframeTrack id="selecionar-item-ring-size" property="scale"><keyframe id="selecionar-item-ring-size-0" time={0} value={0.65} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="selecionar-item-ring-size-1" time={0.22} value={0.65} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="selecionar-item-ring-size-2" time={0.7} value={1.7} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="selecionar-item-ring-x" property="offsetX"><keyframe id="selecionar-item-ring-x-0" time={0} value={10} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="selecionar-item-ring-x-1" time={0.22} value={10} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="selecionar-item-ring-x-2" time={0.7} value={-20} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="selecionar-item-ring-y" property="offsetY"><keyframe id="selecionar-item-ring-y-0" time={0} value={10} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="selecionar-item-ring-y-1" time={0.22} value={10} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="selecionar-item-ring-y-2" time={0.7} value={-20} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="selecionar-item-ring-fade" property="opacity"><keyframe id="selecionar-item-ring-fade-0" time={0} value={0} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="selecionar-item-ring-fade-1" time={0.21} value={0} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="selecionar-item-ring-fade-2" time={0.22} value={1} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="selecionar-item-ring-fade-3" time={0.7} value={0} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 </rect>
 <rect id="selecionar-item-dot" x={-12} y={-12} width={24} height={24} cornerRadius={20} fill="#FCFCFA" end={.7}>
 <stroke id="selecionar-item-dot-stroke" color="#00DEE0" width={4} />
 <keyframeTrack id="selecionar-item-dot-x" property="offsetX"><keyframe id="selecionar-item-dot-x-0" time={0} value={24} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="selecionar-item-dot-x-1" time={0.22} value={0} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="selecionar-item-dot-y" property="offsetY"><keyframe id="selecionar-item-dot-y-0" time={0} value={45} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="selecionar-item-dot-y-1" time={0.22} value={0} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="selecionar-item-dot-fade" property="opacity"><keyframe id="selecionar-item-dot-fade-0" time={0} value={0} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="selecionar-item-dot-fade-1" time={0.12} value={1} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="selecionar-item-dot-fade-2" time={0.42} value={1} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="selecionar-item-dot-fade-3" time={0.7} value={0} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 </rect>
 </group><group id="enviar-proposta" name="enviar-proposta" x={440} y={743} start={4.08} end={4.779999999999999}>
 <rect id="enviar-proposta-ring" x={-28} y={-28} width={56} height={56} cornerRadius={100} end={.7}>
 <stroke id="enviar-proposta-ring-stroke" color="#00DEE0" width={3} />
 <keyframeTrack id="enviar-proposta-ring-size" property="scale"><keyframe id="enviar-proposta-ring-size-0" time={0} value={0.65} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="enviar-proposta-ring-size-1" time={0.22} value={0.65} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="enviar-proposta-ring-size-2" time={0.7} value={1.7} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="enviar-proposta-ring-x" property="offsetX"><keyframe id="enviar-proposta-ring-x-0" time={0} value={10} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="enviar-proposta-ring-x-1" time={0.22} value={10} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="enviar-proposta-ring-x-2" time={0.7} value={-20} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="enviar-proposta-ring-y" property="offsetY"><keyframe id="enviar-proposta-ring-y-0" time={0} value={10} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="enviar-proposta-ring-y-1" time={0.22} value={10} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="enviar-proposta-ring-y-2" time={0.7} value={-20} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="enviar-proposta-ring-fade" property="opacity"><keyframe id="enviar-proposta-ring-fade-0" time={0} value={0} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="enviar-proposta-ring-fade-1" time={0.21} value={0} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="enviar-proposta-ring-fade-2" time={0.22} value={1} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="enviar-proposta-ring-fade-3" time={0.7} value={0} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 </rect>
 <rect id="enviar-proposta-dot" x={-12} y={-12} width={24} height={24} cornerRadius={20} fill="#FCFCFA" end={.7}>
 <stroke id="enviar-proposta-dot-stroke" color="#00DEE0" width={4} />
 <keyframeTrack id="enviar-proposta-dot-x" property="offsetX"><keyframe id="enviar-proposta-dot-x-0" time={0} value={24} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="enviar-proposta-dot-x-1" time={0.22} value={0} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="enviar-proposta-dot-y" property="offsetY"><keyframe id="enviar-proposta-dot-y-0" time={0} value={45} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="enviar-proposta-dot-y-1" time={0.22} value={0} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="enviar-proposta-dot-fade" property="opacity"><keyframe id="enviar-proposta-dot-fade-0" time={0} value={0} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="enviar-proposta-dot-fade-1" time={0.12} value={1} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="enviar-proposta-dot-fade-2" time={0.42} value={1} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="enviar-proposta-dot-fade-3" time={0.7} value={0} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 </rect>
 </group></group><sequence id="tutorial-steps" name="Instruções"><group id="discover" start={0} end={1.9}>
 <keyframeTrack id="discover-rise" property="offsetY"><keyframe id="discover-rise-0" time={0} value={30} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="discover-rise-1" time={0.42} value={0} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="discover-fade" property="opacity"><keyframe id="discover-fade-0" time={0} value={0} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="discover-fade-1" time={0.16} value={1} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <text id="discover-white" x={90} y={225} width={910} height={106} fontFamily={FONT} fontSize={91} fontWeight={800} letterSpacing={-4} color="#FCFCFA" end={1.9}>Gostou de</text>
 <text id="discover-cyan" x={90} y={328} width={910} height={106} fontFamily={FONT} fontSize={91} fontWeight={800} letterSpacing={-4} color="#00DEE0" end={1.9}>um item?</text>
 </group><group id="heart" start={1.9} end={3.6}>
 <keyframeTrack id="heart-rise" property="offsetY"><keyframe id="heart-rise-0" time={0} value={30} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="heart-rise-1" time={0.42} value={0} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="heart-fade" property="opacity"><keyframe id="heart-fade-0" time={0} value={0} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="heart-fade-1" time={0.16} value={1} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <text id="heart-white" x={90} y={225} width={910} height={106} fontFamily={FONT} fontSize={91} fontWeight={800} letterSpacing={-4} color="#FCFCFA" end={1.7000000000000002}>Toque no</text>
 <text id="heart-cyan" x={90} y={328} width={910} height={106} fontFamily={FONT} fontSize={91} fontWeight={800} letterSpacing={-4} color="#00DEE0" end={1.7000000000000002}>coração.</text>
 </group><group id="choose" start={3.6} end={5.85}>
 <keyframeTrack id="choose-rise" property="offsetY"><keyframe id="choose-rise-0" time={0} value={30} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="choose-rise-1" time={0.42} value={0} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="choose-fade" property="opacity"><keyframe id="choose-fade-0" time={0} value={0} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="choose-fade-1" time={0.16} value={1} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <text id="choose-white" x={90} y={225} width={910} height={106} fontFamily={FONT} fontSize={91} fontWeight={800} letterSpacing={-4} color="#FCFCFA" end={2.25}>Escolha o que</text>
 <text id="choose-cyan" x={90} y={328} width={910} height={106} fontFamily={FONT} fontSize={91} fontWeight={800} letterSpacing={-4} color="#00DEE0" end={2.25}>vai oferecer.</text>
 </group><group id="send" start={5.85} end={8.4}>
 <keyframeTrack id="send-rise" property="offsetY"><keyframe id="send-rise-0" time={0} value={30} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="send-rise-1" time={0.42} value={0} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="send-fade" property="opacity"><keyframe id="send-fade-0" time={0} value={0} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="send-fade-1" time={0.16} value={1} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <text id="send-white" x={90} y={225} width={910} height={106} fontFamily={FONT} fontSize={91} fontWeight={800} letterSpacing={-4} color="#FCFCFA" end={2.55}>Envie sua</text>
 <text id="send-cyan" x={90} y={328} width={910} height={106} fontFamily={FONT} fontSize={91} fontWeight={800} letterSpacing={-4} color="#00DEE0" end={2.55}>proposta.</text>
 </group><group id="sent" start={8.4} end={10}>
 <keyframeTrack id="sent-rise" property="offsetY"><keyframe id="sent-rise-0" time={0} value={30} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="sent-rise-1" time={0.42} value={0} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <keyframeTrack id="sent-fade" property="opacity"><keyframe id="sent-fade-0" time={0} value={0} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="sent-fade-1" time={0.16} value={1} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack>
 <text id="sent-white" x={90} y={225} width={910} height={106} fontFamily={FONT} fontSize={91} fontWeight={800} letterSpacing={-4} color="#FCFCFA" end={1.5999999999999996}>Proposta</text>
 <text id="sent-cyan" x={90} y={328} width={910} height={106} fontFamily={FONT} fontSize={91} fontWeight={800} letterSpacing={-4} color="#00DEE0" end={1.5999999999999996}>enviada.</text>
 </group></sequence>
 <group id="confirmation" name="Confirmação de envio" x={439} y={444} start={8.4} end={10}>
 <html id="confirmation-art" width={202} height={202} end={1.6}>
  <svg width="202" height="202" viewBox="0 0 202 202"><circle cx="101" cy="101" r="101" fill="#00DEE0"/><path d="m66 101 26 26 48-54" fill="none" stroke="#191A18" stroke-width="8" stroke-linecap="round" stroke-linejoin="round"/></svg>
 </html>
<keyframeTrack id="success-rise" property="offsetY"><keyframe id="success-rise-0" time={0} value={24} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="success-rise-1" time={0.45} value={0} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack><keyframeTrack id="success-fade" property="opacity"><keyframe id="success-fade-0" time={0} value={0} easing="cubicBezier(0,0.6,0.4,1)" /><keyframe id="success-fade-1" time={0.2} value={1} easing="cubicBezier(0,0.6,0.4,1)" /></keyframeTrack></group>
 <text id="credit" x={90} y={1765} width={800} height={45} fontFamily={FONT} fontSize={25} color="#C5C5C2" end={10}>Demonstração do app · Voz gerada por IA</text>
 <audio id="female-narration" name="Marin · narração feminina e toques" src="mix.wav" start={0} end={10} volume={0} />
 </scene>
 </stage>;
}
