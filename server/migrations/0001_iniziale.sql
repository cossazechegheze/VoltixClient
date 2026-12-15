-- Prima versione del database Voltix.
-- Salviamo SOLO quello che serve: niente email, niente indirizzi IP, niente token.

-- I giocatori che usano VoltixClient
CREATE TABLE utenti (
  uuid TEXT PRIMARY KEY,            -- UUID Minecraft (32 caratteri, senza trattini)
  nome TEXT NOT NULL,               -- nome Minecraft (es. "Steve")
  nome_minuscolo TEXT NOT NULL,     -- lo stesso nome in minuscolo, per cercarlo velocemente
  ultima_presenza INTEGER,          -- ultima volta che il gioco ha detto "ci sono" (millisecondi)
  logo INTEGER DEFAULT 1,           -- 1 = mostra il logo Voltix vicino al nome
  mantello INTEGER DEFAULT 0,       -- 1 = indossa il mantello Voltix
  creato INTEGER                    -- quando si è registrato (millisecondi)
);
CREATE INDEX idx_utenti_nome ON utenti (nome_minuscolo);

-- Le amicizie: ogni coppia è salvata UNA volta sola, con utente_a < utente_b
CREATE TABLE amicizie (
  utente_a TEXT NOT NULL,
  utente_b TEXT NOT NULL,
  creata INTEGER,
  PRIMARY KEY (utente_a, utente_b)
);
CREATE INDEX idx_amicizie_b ON amicizie (utente_b);

-- Le richieste di amicizia in attesa ("da" chiede a "a")
CREATE TABLE richieste (
  da TEXT NOT NULL,
  a TEXT NOT NULL,
  creata INTEGER,
  PRIMARY KEY (da, a)
);
CREATE INDEX idx_richieste_a ON richieste (a);

-- Le notizie mostrate nel launcher
CREATE TABLE notizie (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  titolo TEXT,
  testo TEXT,
  data INTEGER,                     -- data in millisecondi
  link TEXT,
  immagine TEXT
);
