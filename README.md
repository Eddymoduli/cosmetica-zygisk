# cosmetica-zygisk

Modulo Zygisk nativo (nessun APK, nessun package installato) per la cosmetica
dei Redmi 15C 5G (`tornado`, Android 15):

- storage mostrato 256 GB (x2 lineare di 128 GB);
- RAM mostrata 8 GB (x2 di 4 GB);
- valori coerenti in Impostazioni (Info telefono, Informazioni e specifiche
  dettagliate), Sicurezza (Spazio d'archiviazione, Dettagli app, categorie,
  File di sistema) e Pulizia.

## Come funziona

- `zygisk/arm64-v8a.so`: modulo Zygisk (`REGISTER_ZYGISK_MODULE`) che compila
  in statico LSPlant + Dobby + xDL. In `postAppSpecialize` dei soli package
  `com.android.settings`, `com.miui.securitycenter*` e `com.miui.cleaner*`:
  1. carica `hook.dex` con `InMemoryDexClassLoader`
     (`/system/etc/cosmetica/hook.dex`, fallback `/data/system/cosmetica/hook.dex`);
  2. registra il native `Hooker.doHook` (wrapper di `lsplant::Hook`);
  3. chiama `Installer.early()` che hooka `Instrumentation.callApplicationOnCreate`
     e, all'avvio dell'app, installa gli hook sui metodi target.
- `system/etc/cosmetica/hook.dex`: logica Java degli hook (ex fake256 v1.9).
- `post-fs-data.sh`: copia `hook.dex` in `/data/system/cosmetica/hook.dex`
  (context `system_data_file`, 0644) per i root che non montano i moduli in `/system`.

## Build

GitHub Actions (`.github/workflows/build.yml`): NDK 30.0.16248370, CMake 3.31.6,
Ninja, LSPlant (JingMatrix) e Dobby 1.2. Scarica l'artifact `cosmetica-module`
(`cosmetica-zygisk.zip`).

## Installazione

Modulo Magisk/Zygisk: installare `cosmetica-zygisk.zip` come modulo (Magisk,
KernelSU, APatch) con Zygisk Next attivo. Nessuna app viene installata.
