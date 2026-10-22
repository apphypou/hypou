import { fireEvent, render } from '@testing-library/react';
import { expect, it } from 'vitest';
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
