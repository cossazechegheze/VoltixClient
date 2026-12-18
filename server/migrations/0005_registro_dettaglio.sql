-- 2.0.4: il registro dei developer ricorda anche un dettaglio (es. la versione pubblicata).
-- Le righe vecchie restano come sono (dettaglio vuoto).
ALTER TABLE registro_sviluppatori ADD COLUMN dettaglio TEXT;
