// Questo script DISEGNA il mantello Voltix pixel per pixel e lo salva come PNG.
// Si lancia con:  node scripts/crea-mantello.mjs
// Non usa librerie esterne: scrive il file PNG "a mano" (con zlib, che c'è già in Node).

import { deflateSync } from "node:zlib";
import { writeFileSync, mkdirSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const LARGHEZZA = 64;
const ALTEZZA = 32;

// L'immagine è una lista di pixel: 4 numeri (rosso, verde, blu, trasparenza) per ogni pixel.
const pixel = new Uint8Array(LARGHEZZA * ALTEZZA * 4); // all'inizio tutto trasparente

// Trasforma un colore "#RRGGBB" in tre numeri.
function colore(esadecimale) {
  return [1, 3, 5].map((i) => parseInt(esadecimale.slice(i, i + 2), 16));
}

function metti(x, y, [r, g, b]) {
  const i = (y * LARGHEZZA + x) * 4;
  pixel[i] = r;
  pixel[i + 1] = g;
  pixel[i + 2] = b;
  pixel[i + 3] = 255; // 255 = per niente trasparente
}

// Mescola due colori: t=0 dà il primo, t=1 dà il secondo.
function mescola(a, b, t) {
  return a.map((v, i) => Math.round(v + (b[i] - v) * t));
}

// I colori di Voltix
const BLU_NOTTE_1 = colore("#0B1120");
const BLU_NOTTE_2 = colore("#111B33");
const AZZURRO = colore("#38BDF8");
const AZZURRO_CHIARO = colore("#E0F2FE");
const BORDO = colore("#7DD3FC");

// Riempie un rettangolo con la sfumatura blu notte (dall'alto verso il basso).
function sfondo(x0, y0, larghezza, altezza) {
  for (let y = 0; y < altezza; y++) {
    const t = altezza > 1 ? y / (altezza - 1) : 0;
    for (let x = 0; x < larghezza; x++) metti(x0 + x, y0 + y, mescola(BLU_NOTTE_1, BLU_NOTTE_2, t));
  }
}

// Disegna un bordo sottile chiaro attorno a un rettangolo.
function bordo(x0, y0, larghezza, altezza, c) {
  for (let x = 0; x < larghezza; x++) {
    metti(x0 + x, y0, c);
    metti(x0 + x, y0 + altezza - 1, c);
  }
  for (let y = 0; y < altezza; y++) {
    metti(x0, y0 + y, c);
    metti(x0 + larghezza - 1, y0 + y, c);
  }
}

// --- Schema del mantello di Minecraft (texture 64x32) ---
// Il mantello è una "scatola" larga 10, alta 16, spessa 1.
//   sopra:            x=1..10,  y=0
//   sotto:            x=11..20, y=0
//   lato sinistro:    x=0,      y=1..16
//   retro (si vede da dietro il giocatore): x=1..10, y=1..16
//   lato destro:      x=11,     y=1..16
//   davanti (verso la schiena):             x=12..21, y=1..16

// Sopra, sotto e lati: colore pieno con un filo di azzurro.
for (let x = 1; x <= 10; x++) metti(x, 0, BORDO);
for (let x = 11; x <= 20; x++) metti(x, 0, BLU_NOTTE_2);
for (let y = 1; y <= 16; y++) {
  metti(0, y, BLU_NOTTE_2);
  metti(11, y, BLU_NOTTE_2);
}

// Retro: sfondo, bordo e fulmine.
sfondo(1, 1, 10, 16);
bordo(1, 1, 10, 16, BORDO);

// Il fulmine (10 colonne x 16 righe). "#" = azzurro, "+" = riflesso chiaro, "." = niente.
const FULMINE = [
  "..........",
  "..........",
  ".....+##..",
  "....+##...",
  "...+##....",
  "..+##.....",
  "..+#####..",
  "....+##...",
  "...+##....",
  "..+##.....",
  "..+#......",
  ".+#.......",
  ".#........",
  "..........",
  "..........",
  "..........",
];
FULMINE.forEach((riga, y) => {
  [...riga].forEach((c, x) => {
    if (c === "#") metti(1 + x, 1 + y, AZZURRO);
    if (c === "+") metti(1 + x, 1 + y, AZZURRO_CHIARO);
  });
});

// Davanti (la parte che tocca la schiena): sfondo semplice con bordo più scuro.
sfondo(12, 1, 10, 16);
bordo(12, 1, 10, 16, mescola(BLU_NOTTE_2, AZZURRO, 0.35));

// --- Ora trasformiamo i pixel in un file PNG ---
// Ogni riga del PNG inizia con un byte "filtro" (0 = nessun filtro).
const righe = Buffer.alloc(ALTEZZA * (LARGHEZZA * 4 + 1));
for (let y = 0; y < ALTEZZA; y++) {
  righe[y * (LARGHEZZA * 4 + 1)] = 0;
  Buffer.from(pixel.buffer, y * LARGHEZZA * 4, LARGHEZZA * 4).copy(righe, y * (LARGHEZZA * 4 + 1) + 1);
}

// Il CRC è un "codice di controllo" che il PNG vuole alla fine di ogni pezzo.
const TABELLA_CRC = Array.from({ length: 256 }, (_, n) => {
  let c = n;
  for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
  return c >>> 0;
});
function crc32(buf) {
  let c = 0xffffffff;
  for (const b of buf) c = TABELLA_CRC[(c ^ b) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}
function pezzo(tipo, dati) {
  const lunghezza = Buffer.alloc(4);
  lunghezza.writeUInt32BE(dati.length);
  const tipoEDati = Buffer.concat([Buffer.from(tipo, "ascii"), dati]);
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(crc32(tipoEDati));
  return Buffer.concat([lunghezza, tipoEDati, crc]);
}

const intestazione = Buffer.alloc(13);
intestazione.writeUInt32BE(LARGHEZZA, 0);
intestazione.writeUInt32BE(ALTEZZA, 4);
intestazione[8] = 8; // 8 bit per colore
intestazione[9] = 6; // RGBA (colori + trasparenza)

const png = Buffer.concat([
  Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]), // la "firma" di ogni PNG
  pezzo("IHDR", intestazione),
  pezzo("IDAT", deflateSync(righe)),
  pezzo("IEND", Buffer.alloc(0)),
]);

const cartellaServer = join(dirname(fileURLToPath(import.meta.url)), "..");
const destinazioni = [
  join(cartellaServer, "assets", "mantello-voltix.png"),
  join(cartellaServer, "..", "src", "main", "resources", "assets", "voltixclient", "mantello.png"),
];
for (const file of destinazioni) {
  mkdirSync(dirname(file), { recursive: true });
  writeFileSync(file, png);
  console.log("Salvato:", file, `(${png.length} byte)`);
}
