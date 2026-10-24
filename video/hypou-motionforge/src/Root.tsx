import "./index.css";
import { Composition } from "remotion";
import { Film } from "./Film";
export const RemotionRoot = () => (
  <Composition
    id="Hypou20"
    component={Film}
    durationInFrames={600}
    fps={30}
    width={1080}
    height={1920}
  />
);
