export const getTradeRange = (valueCents: number, marginDown: number, marginUp: number) => ({
  min: Math.floor(valueCents * (100 - marginDown) / 100),
  max: Math.floor(valueCents * (100 + marginUp) / 100),
});
