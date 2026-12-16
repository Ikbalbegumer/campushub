import '@fastify/jwt';
import { FastifyReply, FastifyRequest } from 'fastify';
import { isRevoked } from './revokedTokens';

export function bearerToken(request: FastifyRequest): string {
  return (request.headers.authorization ?? '').replace(/^Bearer\s+/i, '');
}

// Token'ın içindeki alanları TypeScript'e tanıt: request.user.userId yazabilelim
declare module '@fastify/jwt' {
  interface FastifyJWT {
    user: { userId: number; role: string; name?: string; sub?: string; exp?: number };
  }
}

export async function verifyJwt(request: FastifyRequest, reply: FastifyReply) {
  try {
    await request.jwtVerify();
    if (isRevoked(bearerToken(request))) throw new Error('token iptal edilmis (cikis yapilmis)');
  } catch (err) {
    // Sadece hata nedeni loglanir; token / Authorization header asla loglanmaz
    const e = err as { code?: string; message?: string };
    request.log.warn({ reason: e.code ?? 'UNKNOWN', detail: e.message }, 'JWT dogrulamasi basarisiz');
    return reply.status(401).send({
      error: 'UNAUTHORIZED',
      message: 'Geçersiz veya eksik JWT token.',
    });
  }
}