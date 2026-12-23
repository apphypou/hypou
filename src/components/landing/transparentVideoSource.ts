export function transparentVideoSource(name: string) {
  const agent = navigator.userAgent;
  // Safari and iOS need the HEVC alpha stream; other browsers use VP9 alpha.
  const apple = /iPhone|iPad|iPod/.test(agent) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1) || (/Safari/.test(agent) && !/Chrome|Chromium|Edg|OPR|Android/.test(agent));
  return `/marketing/${name}.${apple ? "mov" : "webm"}`;
}
