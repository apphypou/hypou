import { render } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { preloadImage } from '@/lib/mediaPreload';
import { GalleryPhoto } from '@/components/SwipeCard/GalleryPhoto';

afterEach(() => vi.unstubAllGlobals());
it('displays the downloaded protected image bytes without requesting the gateway again', async () => {
  const url='https://example.test/functions/v1/item-media/item-images/owner/item/photo.jpg?variant=full';
  const fetchImage=vi.fn(async()=>({ok:true,blob:async()=>new Blob(['pixels'],{type:'image/jpeg'})}));
  vi.stubGlobal('fetch',fetchImage);
  class DecodedImage { src=''; decode=()=>Promise.resolve(); }
  vi.stubGlobal('Image',DecodedImage);
  await preloadImage(url,'anonymous');
  const {container}=render(<GalleryPhoto><img src={url} crossOrigin='anonymous' alt='Produto'/></GalleryPhoto>);
  expect(fetchImage).toHaveBeenCalledTimes(1);
  expect(container.querySelector('img')?.src).toMatch(/^data:image\/jpeg;base64,/);
  await preloadImage(url,'anonymous');
  expect(fetchImage).toHaveBeenCalledTimes(1);
});
it('rejects denied media instead of preparing an error page as a photo', async () => {
  const url='https://example.test/functions/v1/item-media/item-images/owner/item/denied.jpg?variant=full';
  const fetchImage=vi.fn(async()=>({ok:false,status:404}));
  vi.stubGlobal('fetch',fetchImage);
  class DecodedImage { src=''; decode=()=>Promise.resolve(); }
  vi.stubGlobal('Image',DecodedImage);
  await expect(preloadImage(url,'anonymous')).rejects.toThrow();
});

it('aborts a stalled gateway download and starts a fresh request on retry', async () => {
  vi.useFakeTimers();
  try {
    const url = 'https://example.test/functions/v1/item-media/item-images/owner/item/stalled.jpg';
    let signal: AbortSignal | undefined;
    const fetchImage = vi.fn()
      .mockImplementationOnce((_url, init) => {
        signal = init.signal;
        return new Promise(() => {});
      })
      .mockResolvedValueOnce({ok:true,blob:async()=>new Blob(['pixels'],{type:'image/jpeg'})});
    vi.stubGlobal('fetch', fetchImage);
    vi.stubGlobal('Image', class { src = ''; decode = () => Promise.resolve(); });
    const failed = expect(preloadImage(url, 'anonymous')).rejects.toMatchObject({ name: 'TimeoutError' });
    await vi.advanceTimersByTimeAsync(8000);
    await failed;
    expect(signal?.aborted).toBe(true);
    vi.useRealTimers();
    await expect(preloadImage(url, 'anonymous')).resolves.toBeUndefined();
    expect(fetchImage).toHaveBeenCalledTimes(2);
  } finally {
    vi.useRealTimers();
  }
});
