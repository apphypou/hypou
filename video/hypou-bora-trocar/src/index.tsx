import React from 'react';
import {Composition, registerRoot} from 'remotion';
import {Film, ShortFilm} from './Film';
import {TutorialMotion} from './TutorialMotion';
import {TradeFilm, TradeStorePreview} from './TradeFilm';
import {NativeTradeScreen} from './NativeTradeScreen';
import {ReferenceFilm} from './ReferenceFilm';
import {referenceTiming} from './ReferenceTimeline';

const Root = () => <>
  <Composition id="BoraTrocar" component={Film} width={1080} height={1920} fps={30} durationInFrames={720}/>
  <Composition id="BoraTrocarShort" component={ShortFilm} width={1080} height={1920} fps={30} durationInFrames={240}/>
  <Composition id="HypouMotion20" component={TutorialMotion} width={1080} height={1920} fps={30} durationInFrames={600}/>
  <Composition id="UmaTroca" component={TradeFilm} width={1080} height={1920} fps={30} durationInFrames={600}/>
  <Composition id="UmaTrocaAppStore" component={TradeStorePreview} width={886} height={1920} fps={30} durationInFrames={600}/>
  <Composition id="NativeTradeQA" component={NativeTradeScreen} width={1320} height={2868} fps={30} durationInFrames={600}/>
  <Composition id="HypouBoraTrocar30" component={ReferenceFilm} width={886} height={1920} fps={30} durationInFrames={referenceTiming.duration * 30}/>
</>;

registerRoot(Root);
