import React from 'react';
import {Composition,registerRoot} from 'remotion';
import {Tutorial} from './Tutorial';
import {CleanPreview} from './CleanPreview';
const Root=()=> <>
  <Composition id="HypouTutorial" component={Tutorial} width={1080} height={1920} fps={30} durationInFrames={1440}/>
  <Composition id="HypouCleanPreview" component={CleanPreview} width={1080} height={1920} fps={30} durationInFrames={300}/>
</>;
registerRoot(Root);
