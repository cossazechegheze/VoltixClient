// Disegno delle "teste" dei giocatori e di una skin di base.
"use strict";

/** Crea una skin 64x64 semplice (stile Steve) e la restituisce come data URL. */
function skinDiBase() {
  if (skinDiBase.cache) return skinDiBase.cache;
  const c = document.createElement("canvas");
  c.width = 64; c.height = 64;
  const g = c.getContext("2d");
  const r = (col, x, y, w, h) => { g.fillStyle = col; g.fillRect(x, y, w, h); };
  const pelle = "#c58b6b", capelli = "#3b2817", maglia = "#1fa5c9", pantaloni = "#3a3f9a", scarpe = "#4b4b4b";
  // testa (tutte le facce) + capelli
  r(pelle, 0, 0, 32, 16);
  r(capelli, 8, 0, 8, 8);                 // sopra
  r(capelli, 0, 8, 32, 2);                // fascia di capelli attorno
  r(capelli, 24, 8, 8, 8);                // dietro
  // faccia davanti (8..16, 8..16)
  r(capelli, 8, 10, 1, 1); r(capelli, 15, 10, 1, 1);
  r("#ffffff", 9, 12, 1, 1); r("#4a3aa8", 10, 12, 1, 1);
  r("#4a3aa8", 13, 12, 1, 1); r("#ffffff", 14, 12, 1, 1);
  r("#8d5a43", 11, 13, 2, 1);
  r("#6b3e2e", 10, 14, 4, 1);
  // corpo, braccia, gambe
  r(maglia, 16, 16, 24, 16);
  r(maglia, 40, 16, 16, 6); r(pelle, 40, 22, 16, 10);
  r(maglia, 32, 48, 16, 6); r(pelle, 32, 54, 16, 10);
  r(pantaloni, 0, 16, 16, 12); r(scarpe, 0, 28, 16, 4);
  r(pantaloni, 16, 48, 16, 12); r(scarpe, 16, 60, 16, 4);
  skinDiBase.cache = c.toDataURL("image/png");
  return skinDiBase.cache;
}

/** Disegna la faccia (8x8) di una skin su un canvas, con il secondo strato (cappello). */
function disegnaTesta(canvas, sorgente) {
  if (!canvas) return;
  const g = canvas.getContext("2d");
  const img = new Image();
  img.onload = () => {
    canvas.width = 8; canvas.height = 8;
    g.imageSmoothingEnabled = false;
    g.clearRect(0, 0, 8, 8);
    g.drawImage(img, 8, 8, 8, 8, 0, 0, 8, 8);    // faccia
    g.drawImage(img, 40, 8, 8, 8, 0, 0, 8, 8);   // secondo strato
  };
  img.src = sorgente || skinDiBase();
}

/** Disegna il mantello (parte posteriore 10x16 da un'immagine 64x32) su un canvas. */
function disegnaMantello(canvas, sorgente, alErrore) {
  const g = canvas.getContext("2d");
  const img = new Image();
  img.onload = () => {
    const scala = img.width / 64;
    canvas.width = 10; canvas.height = 16;
    g.imageSmoothingEnabled = false;
    g.drawImage(img, 1 * scala, 1 * scala, 10 * scala, 16 * scala, 0, 0, 10, 16);
  };
  img.onerror = () => alErrore && alErrore();
  img.src = sorgente;
}
