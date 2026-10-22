/** Only photos and the thumbnail may reach the AI service. Never the video bytes/URL. */
export async function moderationImageInputs(
  images: Array<{ image_url: string }>,
  videos: Array<{ thumbnail_url: string | null; video_url: string }>,
  sign: (url: string) => Promise<string>,
) {
  const urls = new Set(images.map(image => image.image_url));
  if (videos[0]?.thumbnail_url) urls.add(videos[0].thumbnail_url);
  return Promise.all([...urls].map(async url => ({ type: "image_url", image_url: { url: await sign(url) } })));
}
