import { createEffect, createSignal, onCleanup, onMount } from 'solid-js';
import { useTicker, useResolution, type SceneNode } from '@diffusionstudio/jsx';
import * as THREE from 'three';
import motion from './motion.json';

// One camera carries the complete screenshot through every close-up.
// Screen coordinates stay in the original 1320 × 2868 capture space.
const WIDTH = 500;
const HEIGHT = WIDTH * 2868 / 1320;
const VIEW_WIDTH = 1080;
const VIEW_HEIGHT = 1170;
const ease = (x: number) => x * x * (3 - 2 * x);
const clamp = (x: number) => Math.max(0, Math.min(1, x));

function poseAt(t: number) {
  const keys = motion.camera;
  let b = keys.findIndex(k => k[0] > t);
  if (b < 0) b = keys.length - 1;
  const a = Math.max(0, b - 1);
  const f = ease(clamp((t - keys[a][0]) / Math.max(.001, keys[b][0] - keys[a][0])));
  return keys[a].map((v, i) => v + (keys[b][i] - v) * f);
}

function roundedScreen() {
  const w = WIDTH / 2, h = HEIGHT / 2, r = 42;
  const s = new THREE.Shape();
  s.moveTo(-w + r, -h); s.lineTo(w - r, -h); s.quadraticCurveTo(w, -h, w, -h + r);
  s.lineTo(w, h - r); s.quadraticCurveTo(w, h, w - r, h);
  s.lineTo(-w + r, h); s.quadraticCurveTo(-w, h, -w, h - r);
  s.lineTo(-w, -h + r); s.quadraticCurveTo(-w, -h, -w + r, -h);
  return s;
}

export default function ScreenMotion() {
  const { time, hold } = useTicker();
  const resolution = useResolution();
  const [loaded, setLoaded] = createSignal(false);
  let surface!: SceneNode;
  onMount(() => {
    const canvas = surface.element!;
    const renderer = new THREE.WebGLRenderer({ canvas, alpha: true, antialias: true, preserveDrawingBuffer: true });
    renderer.outputColorSpace = THREE.SRGBColorSpace;
    renderer.setClearColor(0x000000, 0);
    const scene = new THREE.Scene();
    const camera = new THREE.PerspectiveCamera(32, VIEW_WIDTH / VIEW_HEIGHT, 1, 10000);
    const distance = VIEW_HEIGHT / (2 * Math.tan(THREE.MathUtils.degToRad(16)));
    const plane = new THREE.Group(); scene.add(plane);
    const shape = roundedScreen();
    const geometry = new THREE.ShapeGeometry(shape, 12);
    const pos = geometry.getAttribute('position'), uv = geometry.getAttribute('uv');
    for (let i = 0; i < uv.count; i++) uv.setXY(i, pos.getX(i) / WIDTH + .5, pos.getY(i) / HEIGHT + .5);
    const bodyGeometry = new THREE.ExtrudeGeometry(shape, { depth: 7, bevelEnabled: true, bevelSize: 2.3, bevelThickness: 2.3, bevelSegments: 3, steps: 1 });
    const bodyMaterial = new THREE.MeshStandardMaterial({ color: '#555953', roughness: .36, metalness: .6 });
    plane.add(new THREE.Mesh(bodyGeometry, bodyMaterial));
    scene.add(new THREE.HemisphereLight(0xffffff, 0x252622, 2.8));
    const light = new THREE.DirectionalLight(0xffffff, 2.5); light.position.set(-700, 900, 1600); scene.add(light);
    const frontMaterial = new THREE.MeshBasicMaterial({ transparent: true, depthWrite: false });
    const incomingMaterial = new THREE.MeshBasicMaterial({ transparent: true, depthWrite: false });
    const front = new THREE.Mesh(geometry, frontMaterial); front.position.z = 10; front.renderOrder = 1;
    const incoming = new THREE.Mesh(geometry, incomingMaterial); incoming.position.z = 10.1; incoming.renderOrder = 2;
    plane.add(front, incoming);
    const dotGeometry = new THREE.CircleGeometry(9, 32), ringGeometry = new THREE.RingGeometry(20, 22, 48);
    const dotMaterial = new THREE.MeshBasicMaterial({ color: '#FFFFFF', transparent: true, depthTest: false });
    const ringMaterial = new THREE.MeshBasicMaterial({ color: '#00DEE0', transparent: true, depthTest: false });
    const dot = new THREE.Mesh(dotGeometry, dotMaterial), ring = new THREE.Mesh(ringGeometry, ringMaterial);
    dot.renderOrder = 4; ring.renderOrder = 3; plane.add(dot, ring);
    const textures = new Map<string, THREE.Texture>();
    const loader = new THREE.TextureLoader();
    let disposed = false;
    const ready = Promise.all(Object.entries(motion.sources).map(async ([name, path]) => {
      const texture = await loader.loadAsync(path);
      texture.colorSpace = THREE.SRGBColorSpace;
      texture.anisotropy = Math.min(8, renderer.capabilities.getMaxAnisotropy());
      if (disposed) texture.dispose(); else textures.set(name, texture);
    })).then(() => { if (!disposed) setLoaded(true); });
    hold(ready);
    createEffect(() => {
      const t = time();
      renderer.setSize(Math.round(VIEW_WIDTH * resolution()), Math.round(VIEW_HEIGHT * resolution()), false);
      if (!loaded()) return;
      const [, zoom, focus, rx, ry] = poseAt(t);
      plane.rotation.set(THREE.MathUtils.degToRad(rx), THREE.MathUtils.degToRad(ry), 0);
      plane.updateMatrixWorld(true);
      const target = plane.localToWorld(new THREE.Vector3(0, HEIGHT * (.5 - focus), 10));
      // Dolly changes distance, while pan tracks the narrated control.
      camera.position.set(target.x, target.y, target.z + distance / zoom);
      camera.lookAt(target);
      let index = motion.screens.findIndex(s => s.start > t) - 1;
      if (index < 0) index = t < motion.screens[0].start ? 0 : motion.screens.length - 1;
      const current = motion.screens[index];
      const blend = index === 0 ? 1 : ease(clamp((t - current.start) / .24));
      frontMaterial.map = textures.get(motion.screens[Math.max(0, index - 1)].src)!;
      frontMaterial.opacity = 1;
      incomingMaterial.map = textures.get(current.src)!;
      incomingMaterial.opacity = blend;
      frontMaterial.needsUpdate = incomingMaterial.needsUpdate = true;
      dot.visible = ring.visible = false;
      const gesture = motion.gestures.find(g => t >= g.at - .16 && t < g.at + (g.kind === 'swipe' ? .85 : .5));
      if (gesture) {
        const age = t - gesture.at;
        const f = ease(clamp(age / .65));
        const x = gesture.x + (gesture.dx || 0) * f;
        const y = gesture.y + (gesture.dy || 0) * f;
        dot.visible = ring.visible = true;
        dot.position.set((x / 1320 - .5) * WIDTH, (.5 - y / 2868) * HEIGHT, 15);
        ring.position.copy(dot.position);
        const alpha = age < 0 ? clamp((age + .16) / .16) : clamp(1 - age / (gesture.kind === 'swipe' ? .85 : .5));
        dotMaterial.opacity = alpha; ringMaterial.opacity = alpha;
        ring.scale.setScalar(1 + Math.max(0, age) * 1.7);
      }
      renderer.render(scene, camera);
    });
    onCleanup(() => {
      disposed = true;
      textures.forEach(t => t.dispose());
      [geometry, bodyGeometry, dotGeometry, ringGeometry].forEach(g => g.dispose());
      [bodyMaterial, frontMaterial, incomingMaterial, dotMaterial, ringMaterial].forEach(m => m.dispose());
      renderer.dispose();
    });
  });
  return <surface id="screen-motion-3d" name="Tela inteira · câmera 3D" x={0} y={430} width={1080} height={1170} end={112.8667} ref={surface}/>;
}
