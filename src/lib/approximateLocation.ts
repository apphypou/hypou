/** About a city district, not a doorstep. Apply before transmitting coordinates. */
export const approximateCoordinates = (lat: number, lng: number) => ({
  lat: Math.round(lat * 10) / 10,
  lng: Math.round(lng * 10) / 10,
});
