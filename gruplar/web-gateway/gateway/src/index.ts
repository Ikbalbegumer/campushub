import { buildApp } from './app';
import { config } from './config';

async function start() {
  const app = await buildApp();
  await app.listen({ port: config.port, host: '0.0.0.0' });
  console.log(`Gateway ayakta: http://localhost:${config.port}/health`);
  console.log(`Swagger arayüzü: http://localhost:${config.port}/docs`);
}

start().catch((err) => {
  console.error('Gateway başlatılamadı:', err);
  process.exit(1);
});
