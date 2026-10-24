import { useTicker } from '@diffusionstudio/jsx';

const W = 886, H = 1920, K = H / 2868;
const media = (name: string) => `/Volumes/ADATA SC735/DEV/HYPOU/video/hypou-appstore-preview/media/${name}`;
const clamp = (n: number) => Math.max(0, Math.min(1, n));
const smooth = (n: number) => { const x = clamp(n); return x*x*(3-2*x); };
const screens: [string, number, number][] = [
  ['explore',3.4,4.7], ['photo-two',4.7,6.1], ['profile',6.1,7.7],
  ['explore',7.7,8.55], ['offer-empty',8.55,9.65], ['offer-selected',9.65,12],
  ['pending',12,13.65], ['proposals',13.65,15.2], ['chat-typed',15.2,17.2], ['chat',17.2,20],
];
// Coordinates belong to the 1320×2868 native captures, so gestures stay on their controls.
const gestures = [
  {at:1.1,x:1060,y:1550,dx:-760,dy:0,duration:.55},
  {at:4.5,x:1208,y:1370,dx:0,dy:0,duration:.2},
  {at:8.2,x:787,y:2412,dx:0,dy:0,duration:.2},
  {at:9.45,x:1200,y:2185,dx:0,dy:0,duration:.2},
  {at:11.75,x:660,y:2588,dx:0,dy:0,duration:.2},
  {at:15.03,x:1180,y:690,dx:0,dy:0,duration:.2},
  {at:17.0,x:1210,y:2690,dx:0,dy:0,duration:.2},
];
function Touch({at,x,y,dx,dy,duration}: typeof gestures[number]) {
  const {time} = useTicker();
  const age=()=>time()-at;
  const alpha=()=>clamp((age()+.12)/.12)*(1-clamp((age()-duration)/.3));
  const px=()=>((x+dx*smooth(age()/duration))*K)+(W-1320*K)/2;
  const py=()=>(y+dy*smooth(age()/duration))*K;
  return <group start={at-.12} end={at+duration+.3} id="0qa5h2">
    <rect x={px()-28} y={py()-28} width={56} height={56} cornerRadius={28} opacity={alpha()} id="2hb79o"><stroke color="#00DEE0" width={3} id="gybekm"/></rect>
    <rect x={px()-9} y={py()-9} width={18} height={18} cornerRadius={9} fill="#FFFFFF" opacity={alpha()} id="80xcs7"/>
  </group>;
}
function Label({id,start,end,y,text}: {id:string;start:number;end:number;y:number;text:string}) {
  return <group start={start} end={end} id="v2ccoj">
    <rect x={70} y={y} width={746} height={58} cornerRadius={29} fill="#191A18" id="kirf17"/>
    <text x={86} y={y+11} width={714} height={40} fontFamily="Plus Jakarta Sans" fontSize={27} fontWeight={700} textAlign="center" color="#FFFFFF" id="ok5tkf">{text}</text>
  </group>;
}
export default function Preview() {
  const {time} = useTicker();
  return <stage id="stage" background="#191A18" camera={[.35,0,0,.35,40,35]}>
    <scene id="hypou-appstore-preview" name="HYPOU · Troque em poucos toques" width={W} height={H} workarea={[0,20]} active>
      <rect id="background" width={W} height={H} fill="#191A18" end={20}/>
      <sequence id="native-screens" name="Telas do tutorial · fluxo rápido">
        <group id="discover" start={0} end={3.4}>
          <image id="house" src={media('luxury-house.png')} x={(W-1320*K)/2} y={0} width={1320*K} height={H} end={3.4}/>
          <group id="swiping-card" end={3.4}>
            <rect id="card-clip" clipPath x={0} y={115} width={W} height={1420}/>
            <image id="yacht" src={media('luxury-yacht.png')} x={(W-1320*K)/2} y={0} width={1320*K} height={H} offsetX={-W*1.2*smooth((time()-1.1)/.55)} end={3.4}/>
          </group>
        </group>
        {screens.map(([name,start,end],i)=><image name={name} src={media(`${name}.png`)} x={(W-1320*K)/2} y={0} width={1320*K} height={H} start={start} end={end} id="usz7ww"/>)}
      </sequence>
      <sequence id="touches" name="Toques e deslize">{gestures.map(g=><Touch {...g}/>)}</sequence>
      <Label id="discover-label" start={0} end={2.7} y={1665} text="Deslize e descubra novas trocas"/>
      <Label id="photo-label" start={3.4} end={6.1} y={1665} text="Veja os detalhes de cada item"/>
      <Label id="your-item-label" start={6.1} end={7.7} y={1650} text="Seu item. Sua próxima troca."/>
      <Label id="offer-label" start={8.55} end={11.4} y={760} text="Escolha seu item e faça uma proposta"/>
      <Label id="pending-label" start={12} end={13.65} y={1645} text="Proposta enviada"/>
      <Label id="accepted-label" start={13.65} end={15.2} y={1645} text="Exemplo: após o aceite"/>
      <Label id="disclosure" start={17.2} end={20} y={1685} text="Requer conta · Dados de demonstração"/>
      <audio id="music-and-sfx" name="Mixkit · Groove + gestos sincronizados" src={media('mix.wav')} start={0} end={20}/>
    </scene>
  </stage>;
}
