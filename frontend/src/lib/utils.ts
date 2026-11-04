export function formatSize(bytes: number): string {
  if (!bytes) return '0 B';
  const k = 1024;
  const sizes = ['B', 'KB', 'MB', 'GB', 'TB'];
  const i = Math.min(Math.floor(Math.log(bytes) / Math.log(k)), sizes.length - 1);
  return parseFloat((bytes / Math.pow(k, i)).toFixed(1)) + ' ' + sizes[i];
}

export function formatDateTime(iso?: string | null): string {
  if (!iso) return '—';
  const d = new Date(iso);
  if (isNaN(d.getTime())) return iso;
  return d.toLocaleString('ro-RO', { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' });
}

export function timeAgo(iso: string): string {
  const d = new Date(iso);
  const diff = Date.now() - d.getTime();
  const m = Math.floor(diff / 60000);
  if (m < 1) return 'acum';
  if (m < 60) return `acum ${m} min`;
  const h = Math.floor(m / 60);
  if (h < 24) return `acum ${h} h`;
  const days = Math.floor(h / 24);
  if (days < 7) return `acum ${days} zile`;
  return formatDateTime(iso);
}

export type FileKind = 'image' | 'pdf' | 'text' | 'video' | 'audio' | 'archive' | 'other';

export function fileKind(contentType?: string): FileKind {
  const t = contentType || '';
  if (t.startsWith('image/') && t !== 'image/svg+xml') return 'image';
  if (t === 'application/pdf') return 'pdf';
  if (t.startsWith('text/') || t === 'application/json' || t === 'application/xml') return 'text';
  if (t.startsWith('video/')) return 'video';
  if (t.startsWith('audio/')) return 'audio';
  if (t === 'application/zip' || t === 'application/gzip') return 'archive';
  return 'other';
}

// previzualizare inline doar pentru tipurile servite inline de backend
export function canPreview(contentType?: string): boolean {
  const t = contentType || '';
  return ['image/png', 'image/jpeg', 'image/gif', 'image/webp', 'image/bmp', 'application/pdf',
    'text/plain', 'text/markdown', 'text/csv', 'application/json'].includes(t);
}
