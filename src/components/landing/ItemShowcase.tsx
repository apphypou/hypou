import { useEffect, useRef, useState, type PointerEvent } from "react";
import { ArrowLeft, ArrowRight, MoveHorizontal } from "lucide-react";
import { useMarketingMotion } from "./marketingMotion";

const items = [
  { name: "Um novo som.", category: "Tecnologia", image: "/marketing/fone-recortado.webp", tone: "cyan", shape: "headphones" },
  { name: "Outro ponto de vista.", category: "Fotografia", image: "/marketing/camera-recortada.webp", tone: "ink", shape: "camera" },
  { name: "Um próximo passo.", category: "Moda & esportes", image: "/marketing/tenis-recortado.webp", tone: "pink", shape: "sneaker" },
];

export default function ItemShowcase() {
  const viewport = useRef<HTMLDivElement>(null);
  const gesture = useRef({ pointer: -1, x: 0, time: 0, velocity: 0 });
  const momentum = useRef(0);
  const [edges, setEdges] = useState({ start: true, end: false });
  const { reducedMotion } = useMarketingMotion();

  useEffect(() => {
    const element = viewport.current;
    if (!element) return;
    const measure = () => {
      const next = { start: element.scrollLeft <= 1, end: element.scrollLeft >= element.scrollWidth - element.clientWidth - 1 };
      setEdges(old => old.start === next.start && old.end === next.end ? old : next);
    };
    measure();
    element.addEventListener("scroll", measure, { passive: true });
    const observer = typeof ResizeObserver === "undefined" ? null : new ResizeObserver(measure);
    observer?.observe(element);
    return () => { element.removeEventListener("scroll", measure); observer?.disconnect(); cancelAnimationFrame(momentum.current); };
  }, []);

  useEffect(() => { if (reducedMotion) cancelAnimationFrame(momentum.current); }, [reducedMotion]);

  function start(event: PointerEvent<HTMLDivElement>) {
    if (event.pointerType !== "mouse" || event.button !== 0) return;
    cancelAnimationFrame(momentum.current);
    gesture.current = { pointer: event.pointerId, x: event.clientX, time: event.timeStamp, velocity: 0 };
    event.currentTarget.setPointerCapture(event.pointerId);
    event.currentTarget.dataset.dragging = "true";
  }
  function move(event: PointerEvent<HTMLDivElement>) {
    const last = gesture.current;
    if (last.pointer !== event.pointerId) return;
    const distance = last.x - event.clientX;
    event.currentTarget.scrollLeft += distance;
    gesture.current = { pointer: last.pointer, x: event.clientX, time: event.timeStamp, velocity: distance / Math.max(1, event.timeStamp - last.time) };
  }
  function end(event: PointerEvent<HTMLDivElement>) {
    if (gesture.current.pointer !== event.pointerId) return;
    const element = event.currentTarget;
    let velocity = event.timeStamp - gesture.current.time > 100 ? 0 : Math.max(-2, Math.min(2, gesture.current.velocity));
    gesture.current.pointer = -1;
    delete element.dataset.dragging;
    if (element.hasPointerCapture(event.pointerId)) element.releasePointerCapture(event.pointerId);
    if (reducedMotion || event.type === "pointercancel") return;
    let previous = performance.now();
    const coast = (now: number) => {
      const elapsed = Math.min(32, now - previous);
      previous = now;
      const before = element.scrollLeft;
      element.scrollLeft += velocity * elapsed;
      velocity *= Math.pow(.92, elapsed / 16);
      if (Math.abs(velocity) > .02 && Math.abs(element.scrollLeft - before) > .1) momentum.current = requestAnimationFrame(coast);
    };
    momentum.current = requestAnimationFrame(coast);
  }
  function step(direction: number, pointerInput: boolean) {
    cancelAnimationFrame(momentum.current);
    viewport.current?.scrollBy({ left: direction * viewport.current.clientWidth * .75, behavior: reducedMotion || !pointerInput ? "auto" : "smooth" });
  }

  return <div className="showcase">
    <div className="showcase-toolbar"><p><MoveHorizontal size={18} aria-hidden="true" />Arraste. Imagine sua próxima troca.</p><div className="showcase-controls"><button type="button" aria-label="Ver itens anteriores" aria-controls="item-showcase" disabled={edges.start} onClick={event => step(-1, event.detail > 0)}><ArrowLeft size={20} aria-hidden="true" /></button><button type="button" aria-label="Ver próximos itens" aria-controls="item-showcase" disabled={edges.end} onClick={event => step(1, event.detail > 0)}><ArrowRight size={20} aria-hidden="true" /></button></div></div>
    <div ref={viewport} id="item-showcase" className="showcase-viewport" role="region" aria-label="Vitrine de possibilidades" tabIndex={0} onPointerDown={start} onPointerMove={move} onPointerUp={end} onPointerCancel={end} onLostPointerCapture={event => { if (gesture.current.pointer === event.pointerId) { gesture.current.pointer = -1; delete event.currentTarget.dataset.dragging; } }} onKeyDown={event => {
      if (event.key !== "ArrowRight" && event.key !== "ArrowLeft") return;
      event.preventDefault();
      cancelAnimationFrame(momentum.current);
      event.currentTarget.scrollBy({ left: (event.key === "ArrowRight" ? 1 : -1) * 280, behavior: "auto" });
    }}>
      <ul className="showcase-track">{items.map(item => <li className={`showcase-item showcase-item--${item.tone}`} key={item.name}><span className="showcase-category">{item.category}</span><div className={`showcase-product showcase-product--${item.shape}`}><img src={item.image} alt="" width="700" height="700" loading="lazy" draggable={false} /></div><h3>{item.name}</h3></li>)}</ul>
    </div>
    <p className="showcase-note">Itens ilustrativos. As possibilidades são suas.</p>
  </div>;
}
