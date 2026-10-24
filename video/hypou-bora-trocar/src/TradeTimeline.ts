export const ramp = (t: number, start: number, end: number) => {
  const p = Math.max(0, Math.min(1, (t - start) / (end - start)));
  return p * p * (3 - 2 * p);
};

const shots = [
  {at: 0, top: 1775, view: 1320, y: 700, height: 750, tilt: -2.2},
  {at: 2.15, top: 1775, view: 1320, y: 700, height: 750, tilt: -1.2},
  {at: 2.95, top: 180, view: 1320, y: 470, height: 1280, tilt: 0},
  {at: 3.9, top: 180, view: 1320, y: 470, height: 1280, tilt: 0},
  {at: 5.6, top: 950, view: 1320, y: 470, height: 1280, tilt: 0},
  {at: 6.55, top: 1330, view: 1220, y: 540, height: 1160, tilt: 0},
  {at: 10.3, top: 1330, view: 1220, y: 540, height: 1160, tilt: 0},
  {at: 11.3, top: 530, view: 1220, y: 740, height: 500, tilt: 0},
  {at: 14, top: 530, view: 1220, y: 740, height: 500, tilt: 0},
  {at: 14.35, top: 2290, view: 1220, y: 760, height: 430, tilt: 0},
  {at: 15.5, top: 2290, view: 1220, y: 760, height: 430, tilt: 0},
  {at: 15.95, top: 2052, view: 1220, y: 670, height: 620, tilt: 0},
  {at: 16.85, top: 2052, view: 1160, y: 670, height: 620, tilt: 0},
  {at: 17.15, top: 2052, view: 1160, y: 670, height: 620, tilt: 0},
  {at: 18.35, top: 390, view: 1320, y: 780, height: 170, tilt: 0},
  {at: 20, top: 390, view: 1320, y: 780, height: 170, tilt: 0},
];

export const cameraAt = (t: number) => {
  const end = shots.findIndex(p => p.at > t);
  if (end < 1) return {...shots[end === 0 ? 0 : shots.length - 1]};
  const a = shots[end - 1], b = shots[end], p = ramp(t, a.at, b.at);
  return {at: t, top: a.top + (b.top - a.top) * p, view: a.view + (b.view - a.view) * p, y: a.y + (b.y - a.y) * p, height: a.height + (b.height - a.height) * p, tilt: a.tilt + (b.tilt - a.tilt) * p};
};

export const story = [
  {at: 0, first: 'Troque o que tem.', second: 'Encontre o que quer.', size: 94},
  {at: 2.4, first: 'Encontrou algo?', second: 'Veja os detalhes.', size: 102},
  {at: 5.8, first: 'Ofereça seu item.', second: 'Envie a proposta.', size: 99},
  {at: 10.6, first: 'Proposta enviada.', second: 'Aguarde o aceite.', size: 96},
  {at: 12.2, first: 'Após o aceite,', second: 'combine no chat.', size: 102},
  {at: 17.4, first: 'Seu item.', second: 'Novas possibilidades.', size: 87},
];
