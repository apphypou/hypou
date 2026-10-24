import { act, fireEvent, render } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { GalleryPhoto } from '@/components/SwipeCard/GalleryPhoto';

it('returns to the previous photo while the next one is loading without duplicate layers', async () => {
  const errors = vi.spyOn(console, 'error');
  const {container, rerender} = render(<GalleryPhoto><img src='/a.jpg' alt='Produto'/></GalleryPhoto>);
  for(let n=0;n<5;n++) {
    rerender(<GalleryPhoto><img src='/b.jpg' alt='Produto'/></GalleryPhoto>);
    rerender(<GalleryPhoto><img src='/a.jpg' alt='Produto'/></GalleryPhoto>);
    const incoming = container.querySelector<HTMLImageElement>('img[data-media-source]')!;
    fireEvent.load(incoming);
    await act(async()=>{await new Promise(r=>setTimeout(r,90));});
    expect(container.querySelectorAll('img')).toHaveLength(1);
    expect(incoming).toHaveStyle({opacity:'1'});
  }
  expect(errors.mock.calls.flat().join(' ')).not.toContain('same key');
  errors.mockRestore();
});
