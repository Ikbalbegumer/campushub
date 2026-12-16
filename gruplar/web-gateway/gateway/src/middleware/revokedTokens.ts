import { createHash } from 'node:crypto';

// Cikis yapilan token'lar. JWT'nin kendisi iptal edilemedigi icin suresi dolana kadar burada tutulur.
// Liste bellektedir: gateway yeniden baslarsa sifirlanir.
const revoked = new Map<string, number>();

// Imza bolumu ayni degeri farkli yazimlarla tasiyabilir; imzalanan ilk iki bolum ise degistirilemez.
function keyOf(token: string): string {
  return createHash('sha256').update(token.split('.').slice(0, 2).join('.')).digest('base64');
}

export function revokeToken(token: string, expiresAtSeconds: number): void {
  const now = Date.now();
  for (const [key, expiresAt] of revoked) {
    if (expiresAt <= now) revoked.delete(key);
  }
  revoked.set(keyOf(token), expiresAtSeconds * 1000);
}

export function isRevoked(token: string): boolean {
  return revoked.has(keyOf(token));
}
