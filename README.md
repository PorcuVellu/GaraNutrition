# Gara Nutrition

App Android per il piano alimentare in gara. Inserisci gel e barrette con i carboidrati, genera
o modifica il piano, premi PARTO: gli avvisi sono programmati con sveglie di sistema e arrivano
come notifiche sul telefono e sull'orologio (se le notifiche dell'app sono attive nell'app COROS).

## Ottenere l'APK con GitHub (senza Android Studio)

1. Crea un repository su GitHub (privato va bene) e carica il contenuto di questa cartella.
2. Vai nella scheda Actions, scegli "Build APK" e premi "Run workflow".
3. A fine lavoro scarica l'artefatto "GaraNutrition-apk" dalla pagina dell'esecuzione.
4. Decomprimi, copia app-debug.apk sul telefono e aprilo (consenti l'installazione da fonti sconosciute).

## Con Android Studio

Apri la cartella, lascia sincronizzare Gradle e premi Run con il telefono collegato.

## Note

- Gli avvisi usano le sveglie di sistema (compare l'icona della sveglia nella barra di stato).
- Se riavvii il telefono durante la gara gli avvisi programmati vanno persi.
- Dopo l'installazione apri Impostazioni > App > Gara Nutrition e verifica che le notifiche siano attive;
  nell'app COROS abilita le notifiche per questa app.
