-- Versione 2.0.3: sfide monouso per l'accesso, nome Minecraft dei developer e corona.
-- Questa migrazione AGGIUNGE soltanto: non cancella e non riscrive nessun dato che c'era già
-- (utenti, amici, cosmetici e developer restano come sono).

-- Le sfide dell'accesso: casuali, valgono 2 minuti e UNA volta sola (vengono cancellate appena usate).
CREATE TABLE IF NOT EXISTS sfide (
  id TEXT PRIMARY KEY,              -- 40 caratteri esadecimali casuali
  nome_minuscolo TEXT NOT NULL,     -- il nome Minecraft per cui è stata chiesta
  scade INTEGER NOT NULL            -- millisecondi
);
CREATE INDEX IF NOT EXISTS sfide_scade ON sfide (scade);

-- Developer: collegamento (solo per loro) tra email e account Minecraft, e corona sul nametag.
-- Il collegamento lo fa il server SOLO quando nella stessa richiesta arrivano l'ID token Microsoft
-- (conferma l'email) e la sessione Voltix verificata con le firme di Mojang (conferma UUID e nome).
-- Il nome non si salva qui: si legge da "utenti", che si aggiorna a ogni accesso.
ALTER TABLE sviluppatori ADD COLUMN uuid TEXT;                        -- NULL = non è mai entrato
ALTER TABLE sviluppatori ADD COLUMN collegato_il INTEGER;
ALTER TABLE sviluppatori ADD COLUMN corona INTEGER NOT NULL DEFAULT 1; -- 1 = mostra la mia corona
CREATE UNIQUE INDEX IF NOT EXISTS sviluppatori_uuid ON sviluppatori (uuid) WHERE uuid IS NOT NULL;
