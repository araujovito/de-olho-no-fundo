// Ícone do site: quadrado na cor da marca com três barras brancas ordenadas (o gráfico de maiores devedores reduzido
// a um sinal). Um desenho só, em grade de 32: gera app/icon.svg e app/favicon.ico (PNG de 16, 32 e 48 px dentro do
// ICO). Os retângulos caem em pixel inteiro nos três tamanhos, então o raster é exato, sem antisserrilhado.
//
// Uso (da pasta frontend/): node scripts/icones.mjs
import { writeFileSync } from 'node:fs';
import { deflateSync } from 'node:zlib';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

export const MARCA = [0x0a, 0x2d, 0x5c];
/** Barras na grade de 32: [x, y, largura, altura]. */
export const BARRAS = [[6, 6, 20, 4], [6, 14, 14, 4], [6, 22, 8, 4]];

export function svg() {
  return '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 32 32">'
    + '<rect width="32" height="32" fill="#0a2d5c"/>'
    + BARRAS.map(([x, y, w, h]) => `<rect x="${x}" y="${y}" width="${w}" height="${h}" fill="#fff"/>`).join('')
    + '</svg>\n';
}

/** RGBA do ícone em `lado` px; exige que as barras caiam em pixel inteiro. */
export function raster(lado) {
  const k = lado / 32;
  const px = new Uint8Array(lado * lado * 4);
  for (let i = 0; i < lado * lado; i++) px.set([...MARCA, 255], i * 4);
  for (const [x, y, w, h] of BARRAS) {
    const [x0, y0, x1, y1] = [x * k, y * k, (x + w) * k, (y + h) * k];
    if (![x0, y0, x1, y1].every(Number.isInteger)) throw new Error(`barra fora da grade em ${lado} px`);
    for (let r = y0; r < y1; r++) for (let c = x0; c < x1; c++) px.set([255, 255, 255, 255], (r * lado + c) * 4);
  }
  return px;
}

const TABELA_CRC = Array.from({ length: 256 }, (_, n) => {
  let c = n;
  for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
  return c >>> 0;
});
function crc32(buf) {
  let c = 0xffffffff;
  for (const b of buf) c = TABELA_CRC[(c ^ b) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}
function bloco(tipo, dados) {
  const t = Buffer.from(tipo, 'ascii');
  const tam = Buffer.alloc(4); tam.writeUInt32BE(dados.length);
  const crc = Buffer.alloc(4); crc.writeUInt32BE(crc32(Buffer.concat([t, dados])));
  return Buffer.concat([tam, t, dados, crc]);
}

export function png(lado) {
  const px = raster(lado);
  const linhas = Buffer.alloc(lado * (lado * 4 + 1));
  for (let r = 0; r < lado; r++) {
    linhas[r * (lado * 4 + 1)] = 0; // filtro "nenhum"
    Buffer.from(px.buffer, r * lado * 4, lado * 4).copy(linhas, r * (lado * 4 + 1) + 1);
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(lado, 0); ihdr.writeUInt32BE(lado, 4); ihdr[8] = 8; ihdr[9] = 6; // 8 bits, RGBA
  return Buffer.concat([Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]), bloco('IHDR', ihdr),
    bloco('IDAT', deflateSync(linhas, { level: 9 })), bloco('IEND', Buffer.alloc(0))]);
}

/** ICO com uma imagem PNG por tamanho (formato aceito pelos navegadores desde o Windows Vista). */
export function ico(lados = [16, 32, 48]) {
  const imagens = lados.map(png);
  const cab = Buffer.alloc(6); cab.writeUInt16LE(0, 0); cab.writeUInt16LE(1, 2); cab.writeUInt16LE(lados.length, 4);
  let pos = 6 + 16 * lados.length;
  const entradas = lados.map((lado, i) => {
    const e = Buffer.alloc(16);
    e[0] = lado % 256; e[1] = lado % 256; e.writeUInt16LE(1, 4); e.writeUInt16LE(32, 6);
    e.writeUInt32LE(imagens[i].length, 8); e.writeUInt32LE(pos, 12);
    pos += imagens[i].length;
    return e;
  });
  return Buffer.concat([cab, ...entradas, ...imagens]);
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const app = join(dirname(fileURLToPath(import.meta.url)), '..', 'app');
  writeFileSync(join(app, 'icon.svg'), svg());
  writeFileSync(join(app, 'favicon.ico'), ico());
  console.log('app/icon.svg e app/favicon.ico gravados');
}
