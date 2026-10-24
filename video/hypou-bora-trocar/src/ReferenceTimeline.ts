// Tempo do anúncio → tempo da demonstração nativa; mantém os gestos e estados juntos.
export const referenceTiming = {duration: 24, nativeStart: 116 / 30, nativeEnd: 346 / 30, chatStart: 15.2, outro: 21.3} as const;

export const nativeBeats = [
  [0, 0], [1.3, 0], [3.8, 2.39], [116 / 30, 2.4],
  [5.05, 3.45], [6.73, 5.65], [7.1, 6.25], [8.3, 7.2],
  [10.25, 10.3], [346 / 30, 10.65], [14.16, 12.19], [14.2, 12.2],
  [14.95, 13.8], [15.2, 14], [18.45, 15.5], [18.8, 15.95], [24, 16],
] as const;

export const nativeTime = (t: number) => {
  const i = nativeBeats.findIndex(([at]) => at > t);
  if (i < 0) return nativeBeats.at(-1)![1];
  if (i === 0) return nativeBeats[0][1];
  const [a, from] = nativeBeats[i - 1], [b, to] = nativeBeats[i];
  return from + (to - from) * (t - a) / (b - a);
};

export const referenceTitles = [
  {at: 1.45, end: 3.8, first: 'No HYPOU,', emphasis: 'seu item vira troca.'},
  {at: 3.8, end: 6.7, first: 'Encontre o que', emphasis: 'combina com você.'},
  {at: 6.7, end: referenceTiming.nativeEnd, first: 'Ofereça seu item.', emphasis: 'Envie a proposta.'},
  {at: referenceTiming.nativeEnd, end: 14.3, first: 'Proposta enviada.', emphasis: 'Aguarde o aceite.'},
  {at: 14.3, end: referenceTiming.outro, first: 'Depois do aceite,', emphasis: 'combine pelo chat.'},
] as const;
