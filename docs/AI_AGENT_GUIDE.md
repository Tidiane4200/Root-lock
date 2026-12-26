# Guide d'installation assistée par IA (minimum d'actions humaines)

Ce guide est pensé pour qu'un assistant IA (Gemini, Claude, Codex, Antigravity, Cursor…) **automatise tout ce qui est possible via ADB** tout en guidant l'utilisateur en 1 phrase à chaque clic manuel indispensable.

> **Règles de sécurité** : l'IA ne demande jamais le code PIN/mot de passe de l'utilisateur et ne contourne aucun verrouillage. L'humain déverrouille son écran et valide lui-même les autorisations système/root ; l'IA gère tout le reste (téléchargements, compilation, installations ADB, ouverture des applis au bon écran, redémarrage du launcher et vérification des logs).

---

## Résumé : qui fait quoi ?

| Étape | Fait par l'IA (automatique via ADB) | Fait par l'humain (1 clic) |
| :--- | :--- | :--- |
| 1. Connexion | Vérifie `adb devices`, le modèle et la version One UI | Déverrouille l'écran et accepte la popup USB/Wi-Fi |
| 2. Root & LSPosed | Vérifie si `su` et Vector/LSPosed sont actifs ; ouvre l'appli gestionnaire si besoin | Active son environnement root (**KernelSU Next**) et installe **Vector / LSPosed** |
| 3. Fluid Lock | Compile (ou récupère l'APK) et lance `adb install -r` | Aucune action |
| 4. Modules bonus | Télécharge les releases GitHub officielles voulues et les installe via `adb install -r` | Choisit quels modules il veut (optionnel) |
| 5. Activation Vector | Ouvre l'appli Vector / LSPosed sur le téléphone | Coche **Fluid Lock** (+ scope `One UI Home` & `Interface système`) et dit « c'est bon » |
| 6. Finalisation | Redémarre `One UI Home`, ouvre **Fluid Lock**, vérifie `adb logcat` | Profite des animations (ou fait un Soft Reboot pour `SystemUI`) |

---

## Procédure pas à pas pour l'IA

### Étape 1 — Connexion & diagnostic
Demande simplement à l'utilisateur de brancher son Samsung (ou d'activer le débogage sans fil) et de garder l'écran déverrouillé, puis lance :
```bash
adb devices
adb shell getprop ro.product.model
adb shell getprop ro.build.version.release
adb shell pm path com.sec.android.app.launcher
```

### Étape 2 — Vérifier le root et LSPosed / Vector
Teste si le root est déjà actif sur l'appareil :
```bash
adb shell "su -c id" 2>&1
```
- **Si `uid=0(root)` apparaît** : passe directement à l'étape 3.
- **Sinon** : guide l'utilisateur en quelques lignes claires pour préparer son environnement root (**[KernelSU Next](https://github.com/KernelSU-Next/KernelSU-Next)**) et le module Zygisk **Vector / LSPosed**, puis attends qu'il te confirme que le root est actif. *(S'il possède déjà les APK nécessaires en local dans son dossier Téléchargements, l'IA peut les installer par `adb install -r`, ouvrir l'application avec `adb shell monkey -p <package> 1`, et lui indiquer exactement sur quels boutons appuyer.)*

### Étape 3 — Compiler et installer Fluid Lock
```bash
# Compiler (ou utiliser un APK déjà compilé)
gradle assembleRelease
# (fallback sans keystore : gradle assembleDebug)

# Installer sur le téléphone
adb install -r app/build/outputs/apk/release/app-release.apk
```

### Étape 4 — Installer les modules complémentaires (optionnel)
Propose à l'utilisateur s'il souhaite aussi installer les modules listés dans **[RECOMMENDED_MODULES.md](RECOMMENDED_MODULES.md)** :
- **Dynamic Island** : `https://github.com/sampple-korea/dynamicisland`
- **One UI X** : `https://github.com/SoClear/OneUIX`
- **MyColourfulGesture** : `https://github.com/cq61tech/MyColourfulGesture`
- **PrismLock** : `https://github.com/AurelioMo/prismlock`
- **OneFluid** *(horloge animée Fluid Clock)* : `https://t.me/claixsmodule`

Pour chaque module choisi par l'utilisateur, télécharge le dernier APK officiel (GitHub Releases) ou installe l'APK fourni par l'utilisateur :
```bash
adb install -r <module.apk>
```

### Étape 5 — Activation guidée dans Vector / LSPosed
Si le gestionnaire LSPosed/Vector est installé en appli, ouvre-le ou demande à l'utilisateur de l'ouvrir, puis donne-lui exactement cette consigne courte :
> 1. Va dans l'onglet **Modules** → ouvre **Fluid Lock**.
> 2. Active l'interrupteur et vérifie que **One UI Home** (`com.sec.android.app.launcher`) et **Interface système** (`com.android.systemui`) sont cochés.
> 3. Active les éventuels modules complémentaires installés, puis dis-moi **« c'est bon »**.

### Étape 6 — Rechargement, ouverture du Hub & vérification
Dès que l'utilisateur confirme :
```bash
# Redémarrer One UI Home pour activer Fluid Motion, PageFlow, VerticalStack et TaskFlow
adb shell am force-stop com.sec.android.app.launcher

# Ouvrir le Hub Fluid Lock directement à l'écran
adb shell am start -n dev.flexy.fluidlock/.HubActivity

# Vérifier les logs (aucun crash)
adb logcat -d | grep -iE "FluidLock|FluidMotion|PageFlow|VerticalStack|TaskFlow" | tail -n 40
```
Indique enfin à l'utilisateur :
- Que **PageFlow**, **VerticalStack**, **TaskFlow** et le **déverrouillage Fluid Motion** fonctionnent déjà en direct.
- Qu'un **Soft Reboot** (une seule fois) est nécessaire uniquement pour activer le volet rapide (`SystemUI`) de Fluid Motion et les modules `SystemUI` complémentaires.
- Que pour **Font Studio**, il suffit d'accorder l'accès root à **Fluid Lock** dans **KernelSU Next** lors de la première application de police.
