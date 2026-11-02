import { fireEvent, render } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { GalleryPhoto } from '@/components/SwipeCard/GalleryPhoto';

it('reveals a loaded incoming photo immediately without waiting for animation frames', () => {
  const {container, rerender} = render(<GalleryPhoto><img src='/first.jpg' alt='Produto' /></GalleryPhoto>);
  const original=container.querySelector('img')!;
  rerender(<GalleryPhoto><img src='/next.jpg' alt='Produto' /></GalleryPhoto>);
  const next=container.querySelector<HTMLImageElement>('img[src="/next.jpg"]')!;
  expect(original.isConnected).toBe(true);
  expect(next.style.opacity).toBe('0');
  fireEvent.load(next);
  expect(next.style.opacity).toBe('1');
  expect(next.className).toContain('swipe-photo-reveal');
  expect(original.isConnected).toBe(true);
});

it('reports dimensions of a complete cached photo without another load event', () => {
  const complete = vi.spyOn(HTMLImageElement.prototype, 'complete', 'get').mockReturnValue(true);
  const width = vi.spyOn(HTMLImageElement.prototype, 'naturalWidth', 'get').mockReturnValue(1600);
  const height = vi.spyOn(HTMLImageElement.prototype, 'naturalHeight', 'get').mockReturnValue(900);
  const ready = vi.fn();
  try {
    const {container} = render(<GalleryPhoto onPhotoReady={ready}><img src='/cached.jpg' alt='Produto' /></GalleryPhoto>);
    expect(ready).toHaveBeenCalledWith(container.querySelector('img'));
    expect(ready.mock.calls[0][0].naturalWidth / ready.mock.calls[0][0].naturalHeight).toBe(16 / 9);
  } finally { complete.mockRestore(); width.mockRestore(); height.mockRestore(); }
});
