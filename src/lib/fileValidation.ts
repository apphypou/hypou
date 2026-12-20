const ALLOWED_IMAGE_TYPES = ['image/jpeg', 'image/png', 'image/webp'];
const ALLOWED_HEIC_TYPES = ['image/heic', 'image/heif'];
const VIDEO_FORMATS = [
  { extension: 'mp4', mimeType: 'video/mp4' },
  { extension: 'webm', mimeType: 'video/webm' },
  { extension: 'mov', mimeType: 'video/quicktime' },
  { extension: 'm4v', mimeType: 'video/x-m4v' },
] as const;
const ALLOWED_AUDIO_TYPES = ['audio/webm', 'audio/ogg', 'audio/mpeg', 'audio/mp3', 'audio/mp4', 'audio/aac', 'audio/x-m4a', 'audio/m4a'];
const ALLOWED_AUDIO_EXTENSIONS = ['webm', 'ogg', 'mp3', 'mpeg', 'mp4', 'm4a', 'aac'];

const MAX_IMAGE_SIZE = 10 * 1024 * 1024; // 10MB
const MAX_HEIC_SIZE = 15 * 1024 * 1024; // 15MB (raw HEIC, will be compressed)
const MAX_VIDEO_SIZE = 50 * 1024 * 1024; // 50MB
const MAX_AUDIO_SIZE = 10 * 1024 * 1024; // 10MB
const UNSUPPORTED_VIDEO_MESSAGE = 'Tipo de vídeo não permitido. Use MP4, MOV, M4V ou WebM.';

/** Detect HEIC even when browsers don't set MIME (iOS Safari often returns ""). */
export const isHeicFile = (file: File): boolean => {
  if (ALLOWED_HEIC_TYPES.includes(file.type)) return true;
  const ext = file.name.toLowerCase().split('.').pop();
  return ext === 'heic' || ext === 'heif';
};

export const validateImageFile = (file: File): string | null => {
  if (isHeicFile(file)) {
    if (file.size > MAX_HEIC_SIZE) return 'Imagem HEIC muito grande. Máximo 15MB.';
    return null; // accepted — caller is responsible for converting
  }
  if (!ALLOWED_IMAGE_TYPES.includes(file.type)) {
    return 'Tipo de arquivo não permitido. Use JPG, PNG, WebP ou HEIC (iPhone).';
  }
  if (file.size > MAX_IMAGE_SIZE) {
    return 'Imagem muito grande. Máximo 10MB.';
  }
  return null;
};

const getVideoFormat = (file: File) => {
  const mimeType = file.type.toLowerCase().split(';')[0].trim();
  const extension = /\.([^.]+)$/.exec(file.name)?.[1].toLowerCase();
  return VIDEO_FORMATS.find(format => format.mimeType === mimeType)
    ?? VIDEO_FORMATS.find(format => format.extension === extension);
};

const videoValidationError = (file: File, format: ReturnType<typeof getVideoFormat>): string | null => {
  if (!format) {
    return UNSUPPORTED_VIDEO_MESSAGE;
  }
  if (file.size > MAX_VIDEO_SIZE) {
    return 'Vídeo muito grande. Máximo 50MB.';
  }
  return null;
};

export const validateVideoFile = (file: File): string | null => videoValidationError(file, getVideoFormat(file));

export const normalizeVideoFile = (file: File): File => {
  const format = getVideoFormat(file);
  const error = videoValidationError(file, format);
  if (!format || error) throw new Error(error ?? UNSUPPORTED_VIDEO_MESSAGE);

  const stem = file.name.replace(/\.[^.]+$/, '') || 'video';
  const name = `${stem}.${format.extension}`;
  if (file.name === name && file.type === format.mimeType) return file;
  // Storage uses the Blob's type for multipart uploads.
  return new File([file], name, { type: format.mimeType, lastModified: file.lastModified });
};

export const UNREADABLE_VIDEO_MESSAGE = 'Não foi possível abrir este vídeo. Selecione outro arquivo.';

export const hasVideoFrame = (video: HTMLVideoElement) => video.videoWidth > 0 && video.videoHeight > 0;

export const verifyVideoDecoding = async (file: File): Promise<void> => {
  const video = document.createElement('video');
  const url = URL.createObjectURL(file);
  try {
    await new Promise<void>((resolve, reject) => {
      const deadline = window.setTimeout(() => finish(false), 8_000);
      function finish(readable: boolean) {
        window.clearTimeout(deadline);
        video.onloadeddata = null;
        video.onerror = null;
        if (readable) resolve();
        else reject(new Error(UNREADABLE_VIDEO_MESSAGE));
      }
      video.preload = 'auto';
      video.muted = true;
      video.playsInline = true;
      video.onloadeddata = () => finish(hasVideoFrame(video));
      video.onerror = () => finish(false);
      video.src = url;
    });
  } finally {
    video.removeAttribute('src');
    URL.revokeObjectURL(url);
  }
};

export const validateAudioFile = (file: File): string | null => {
  const mimeType = file.type.toLowerCase().split(';')[0].trim();
  const ext = file.name.toLowerCase().split('.').pop() || '';
  if (!ALLOWED_AUDIO_TYPES.includes(mimeType) && !ALLOWED_AUDIO_EXTENSIONS.includes(ext)) {
    return 'Tipo de áudio não permitido.';
  }
  if (file.size > MAX_AUDIO_SIZE) {
    return 'Áudio muito grande. Máximo 10MB.';
  }
  return null;
};

export const validateChatMedia = (file: File, type: 'image' | 'video' | 'audio'): string | null => {
  switch (type) {
    case 'image': return validateImageFile(file);
    case 'video': return validateVideoFile(file);
    case 'audio': return validateAudioFile(file);
    default: return 'Tipo de mídia não suportado.';
  }
};

/**
 * Convert HEIC/HEIF to JPEG using heic2any (browser-only).
 * Returns the original file if it's not HEIC, or if conversion fails.
 * On native iOS via Capacitor Camera, files are already returned as JPEG.
 */
export const ensureWebCompatibleImage = async (file: File): Promise<File> => {
  if (!isHeicFile(file)) return file;
  let timer: ReturnType<typeof setTimeout> | undefined;
  try {
    const { default: heic2any } = await import('heic2any');
    const deadline = new Promise<never>((_, reject) => {
      timer = setTimeout(() => reject(new Error('A conversão HEIC não respondeu.')), 15_000);
    });
    const blob = (await Promise.race([
      heic2any({ blob: file, toType: 'image/jpeg', quality: 0.85 }),
      deadline,
    ])) as Blob;
    const newName = file.name.replace(/\.(heic|heif)$/i, '.jpg');
    return new File([blob], newName, { type: 'image/jpeg', lastModified: Date.now() });
  } catch (err) {
    console.warn('HEIC conversion failed:', err);
    return file; // fall back; upload may fail but we tried
  } finally {
    clearTimeout(timer);
  }
};

const COMPRESS_MIN_BYTES = 150 * 1024;
const COMPRESS_MAX_DIM = 1280;
const COMPRESS_QUALITY = 0.8;

async function decodeImageFile(file: File): Promise<HTMLImageElement> {
  const url = URL.createObjectURL(file);
  try {
    const image = new Image();
    image.src = url;
    await image.decode();
    return image;
  } finally {
    URL.revokeObjectURL(url);
  }
}

/** Resize larger images and keep the original if re-encoding would not save space. */
export const compressImage = async (file: File, decodedImage?: HTMLImageElement): Promise<File> => {
  if (typeof window === 'undefined' || typeof document === 'undefined') return file;
  if (file.size < COMPRESS_MIN_BYTES) return file;
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) return file;

  try {
    const img = decodedImage ?? await decodeImageFile(file);
    const ratio = Math.min(1, COMPRESS_MAX_DIM / Math.max(img.naturalWidth, img.naturalHeight));
    const w = Math.round(img.naturalWidth * ratio);
    const h = Math.round(img.naturalHeight * ratio);
    const canvas = document.createElement('canvas');
    canvas.width = w;
    canvas.height = h;
    const ctx = canvas.getContext('2d');
    if (!ctx) return file;
    // White background to avoid black PNG transparency when re-encoding to JPEG
    ctx.fillStyle = '#ffffff';
    ctx.fillRect(0, 0, w, h);
    ctx.drawImage(img, 0, 0, w, h);
    const blob: Blob | null = await new Promise((resolve) =>
      canvas.toBlob(resolve, 'image/jpeg', COMPRESS_QUALITY)
    );
    if (!blob || blob.size >= file.size) return file;
    const newName = file.name.replace(/\.(png|webp|jpg|jpeg)$/i, '.jpg');
    return new File([blob], newName, { type: 'image/jpeg', lastModified: Date.now() });
  } catch (err) {
    console.warn('Image compression failed:', err);
    return file;
  }
};

/** Convert, verify decoding, and compress before uploading an image. */
export const prepareImageForUpload = async (file: File): Promise<File> => {
  const web = await ensureWebCompatibleImage(file);
  if (isHeicFile(web)) {
    throw new Error('Não foi possível preparar esta foto HEIC. Tente selecionar outra imagem.');
  }
  const decodedImage = await decodeImageFile(web).catch(() => {
    throw new Error('Não foi possível abrir esta imagem. Tente selecionar outra foto.');
  });
  return compressImage(web, decodedImage);
};
