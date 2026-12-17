-- Versione 2.0.1: i "developer" (sviluppatori) di Voltix.
-- Questa migrazione AGGIUNGE soltanto: non cancella e non riscrive nessuna tabella che c'era già
-- (utenti, amici, cosmetici restano come sono).
--
-- Privacy: qui salviamo l'email SOLO dei developer (serve per riconoscerli), un'impronta (hash)
-- del loro account Microsoft e il registro dei cambi. Le email dei giocatori normali non
-- vengono mai chieste né salvate.

-- I developer: chi può usare le pagine /v1/dev/*
CREATE TABLE IF NOT EXISTS sviluppatori (
  email TEXT PRIMARY KEY,           -- email in minuscolo (es. "nome@esempio.com")
  sub_hash TEXT,                    -- SHA-256 (esadecimale) del "sub" Microsoft; NULL finché non fa il primo accesso
  aggiunto_da TEXT NOT NULL,        -- email di chi l'ha aggiunto (o 'sistema')
  aggiunto_il INTEGER NOT NULL      -- quando (millisecondi)
);

-- Il registro: chi ha aggiunto/tolto chi, e quando
CREATE TABLE IF NOT EXISTS registro_sviluppatori (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  azione TEXT NOT NULL,             -- 'creato' | 'aggiunto' | 'tolto'
  email TEXT NOT NULL,              -- il developer interessato
  da TEXT NOT NULL,                 -- chi ha fatto l'azione
  quando INTEGER NOT NULL           -- millisecondi
);

-- Impostazioni del server modificabili dai developer (es. chiave 'regole')
CREATE TABLE IF NOT EXISTS configurazione (
  chiave TEXT PRIMARY KEY,
  valore TEXT NOT NULL,             -- JSON
  aggiornato_il INTEGER,
  aggiornato_da TEXT
);

-- La versione del launcher che usa ogni giocatore (per le statistiche)
ALTER TABLE utenti ADD COLUMN versione_launcher TEXT;

-- Il primo developer NON è scritto qui (il repository è pubblico e la sua email è privata):
-- lo inserisce il server alla prima richiesta Developer, leggendolo dal segreto Cloudflare
-- PRIMO_DEVELOPER (vedi src/sviluppatori.ts, funzione assicuraPrimoDeveloper).
