import { cloneElement, useCallback, useEffect, useLayoutEffect, useRef, useState, type ImgHTMLAttributes, type ReactElement } from "react";

import { getDecodedImage } from "@/lib/mediaPreload";

type Photo = ReactElement<ImgHTMLAttributes<HTMLImageElement>>;

/** Keep the outgoing DOM image alive until the incoming layer has actually loaded. */
export function GalleryPhoto({ children, previewSrc, fallbackSrc, onPhotoReady }: { children: Photo; previewSrc?: string; fallbackSrc?: string; onPhotoReady?: (image: HTMLImageElement) => void }) {
  const identity = `${children.props.src}:${children.key ?? ""}`;
  const prepareSource = () => {
    const crossOrigin = children.props.crossOrigin === "anonymous" ? "anonymous" : undefined;
    const decoded = getDecodedImage(children.props.src, crossOrigin)
      || getDecodedImage(fallbackSrc, crossOrigin)
      || (previewSrc ? getDecodedImage(previewSrc, crossOrigin) : undefined);
    return { source: decoded?.src || previewSrc || children.props.src, decoded: !!decoded };
  };
  const [frame, setFrame] = useState(() => ({ identity, source: prepareSource().source, previous: null as { photo: Photo; source: string | undefined } | null, ready: true }));
  const preparedSource = frame.source;
  const lastPhoto = useRef({ photo: children, source: preparedSource });
  const imageRef = useRef<HTMLImageElement>(null);
  if (identity !== frame.identity) {
    const prepared = prepareSource();
    const previous = frame.ready ? lastPhoto.current : frame.previous;
    const returning = previous && `${previous.photo.props.src}:${previous.photo.key ?? ""}` === identity;
    // Reuse the visible layer when returning before the next photo has loaded.
    setFrame({ identity, source: returning ? previous.source : prepared.source, previous: returning ? null : previous, ready: !!returning || prepared.decoded });
  }
  // Snapshot the last rendered framing as well as the source for the outgoing layer.
  useLayoutEffect(() => {
    lastPhoto.current = { photo: children, source: preparedSource };
  }, [children, preparedSource]);

  const reveal = useCallback(() => {
    setFrame(previous => previous.identity === identity && !previous.ready ? { ...previous, ready: true } : previous);
  }, [identity]);
  useLayoutEffect(() => {
    if (imageRef.current?.complete && imageRef.current.naturalWidth) {
      onPhotoReady?.(imageRef.current);
      reveal();
    }
  }, [reveal, onPhotoReady]);
  useEffect(() => {
    if (!frame.ready || !frame.previous) return;
    const delay = window.matchMedia("(prefers-reduced-motion: reduce)").matches ? 0 : 70;
    const timer = window.setTimeout(() => setFrame(previous => previous.identity === identity ? { ...previous, previous: null } : previous), delay);
    return () => window.clearTimeout(timer);
  }, [frame.ready, frame.previous, identity]);

  return <>{[
    frame.previous && cloneElement(frame.previous.photo, {
      key: `photo:${frame.previous.photo.props.src}:${frame.previous.photo.key ?? ""}`,
      src: frame.previous.source,
      className: "swipe-media-outgoing",
      alt: "", "aria-hidden": true,
      onLoad: undefined, onError: undefined,
      style: { ...frame.previous.photo.props.style, opacity: frame.ready ? 0 : 1 },
    }),
    cloneElement(children, {
      key: `photo:${children.props.src}:${children.key ?? ""}`,
      // React's intrinsic img accepts ref; keep it out of the public photo props.
      ...{ ref: imageRef, "data-media-source": children.props.src },
      src: preparedSource,
      onLoad: event => { children.props.onLoad?.(event); onPhotoReady?.(event.currentTarget); reveal(); },
      onError: event => {
        if (fallbackSrc && preparedSource !== fallbackSrc) {
          setFrame(previous => previous.identity === identity ? { ...previous, source: fallbackSrc } : previous);
          return;
        }
        if (!previewSrc || fallbackSrc) children.props.onError?.(event);
      },
      className: `${children.props.className ?? ""}${frame.ready && frame.previous ? " swipe-photo-reveal" : ""}`,
      style: { ...children.props.style, opacity: frame.ready ? 1 : 0 },
    }),
  ]}</>;
}
