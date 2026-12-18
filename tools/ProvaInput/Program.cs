// ProvaInput: prova il gioco come lo userebbe un giocatore, con tastiera e mouse VERI di Windows.
//
// Uso:  ProvaInput <comando.json> <cartella-risultati> [--server http://127.0.0.1:8787] [--scenario nome]
//   comando.json: scritto da "VoltixClient.exe --prepara-gioco <cartella> <comando.json>" (stesso jar
//                 della release, copiato nell'istanza come fa il pulsante GIOCA).
//   --server: server Voltix locale in modalità prova (per logo e corona con un developer finto).
// Esce con 0 se tutte le prove sono riuscite, 1 se qualcuna è fallita.
using VoltixClient.ProvaInput;

if (args.Length < 2)
{
    Console.WriteLine("Uso: ProvaInput <comando.json> <cartella-risultati> [--server url] [--scenario nome]");
    return 2;
}
var cartella = Path.GetFullPath(args[1]);
Directory.CreateDirectory(cartella);
string? server = null;
var scenario = "tutto";
for (int i = 2; i + 1 < args.Length; i++)
{
    if (args[i] == "--server") server = args[i + 1];
    if (args[i] == "--scenario") scenario = args[i + 1];
}

var jvm = new List<string> { "-Dvoltix.osserva=1" };
var ambiente = new Dictionary<string, string>();
Osservatore? altro = null;
if (server != null)
{
    jvm.Add("-Dvoltix.server=" + server);
    // Come il launcher: diamo alla mod la sessione Voltix (qui di un developer FINTO del server locale).
    var uuid = Gioco.UuidDalComando(args[0]);
    using var http = new HttpClient();
    var r = await http.PostAsync(server + "/v1/prova/registra", new StringContent(
        $"{{\"uuid\":\"{uuid}\",\"nome\":\"ProvaInput\",\"developer\":true}}", System.Text.Encoding.UTF8, "application/json"));
    var testo = await r.Content.ReadAsStringAsync();
    var token = System.Text.Json.Nodes.JsonNode.Parse(testo)?["token"]?.GetValue<string>();
    if (token == null) { Console.WriteLine("Server locale: registrazione finta non riuscita: " + testo); return 1; }
    ambiente["VOLTIX_SESSIONE"] = token;
    Console.WriteLine("Developer finto registrato sul server locale (uuid " + uuid + ").");
    // Un secondo giocatore finto (non developer) che "guarda" la corona dal server.
    var r2 = await http.PostAsync(server + "/v1/prova/registra", new StringContent(
        "{\"uuid\":\"" + Guid.NewGuid().ToString("N") + "\",\"nome\":\"Spettatore\"}", System.Text.Encoding.UTF8, "application/json"));
    var token2 = System.Text.Json.Nodes.JsonNode.Parse(await r2.Content.ReadAsStringAsync())?["token"]?.GetValue<string>();
    if (token2 != null) altro = new Osservatore(server, token2, uuid);
}

using var gioco = new Gioco(args[0], Path.Combine(cartella, "gioco.log"), jvm, ambiente);
var prova = new Prova(cartella, gioco);
int codice;
try
{
    codice = Scenari.Esegui(scenario, gioco, prova, altro);
}
catch (FinestraPersaException ex)
{
    prova.Controlla("La prova è arrivata alla fine", false, "FERMATA PER SICUREZZA: " + ex.Message);
    codice = 1;
}
catch (Exception ex)
{
    prova.Controlla("La prova è arrivata alla fine", false, ex.GetType().Name + ": " + ex.Message);
    codice = 1;
}
finally
{
    gioco.Chiudi();
}
prova.Scrivi("Prove con input veri");
Console.WriteLine($"FINE: {prova.Esiti.Count - prova.Errori} su {prova.Esiti.Count} riuscite.");
return prova.Errori == 0 && codice == 0 ? 0 : 1;
