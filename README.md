# Fluid Lock

Suite de personnalisation **tout-en-un façon Samsung Good Lock** pour **One UI 9 (Android 17)** avec LSPosed / Vector et KernelSU Next.

## Modules inclus
- **Fluid Motion 2.1** (`dev.flexy.fluidmotion`) : 18 presets d'animations (déverrouillage, retour appli, volet rapide) + réglages fins en temps réel.
- **PageFlow 1.1** (`dev.flexy.pageflow`) : 10 transitions 3D/fluides au changement de page sur l'écran d'accueil et le tiroir d'applis.
- **VerticalStack 1.3** (`dev.flexy.verticalstack`) : piles de widgets verticales façon iOS Smart Stack (8 animations + indicateur vertical).
- **TaskFlow 1.0** (`dev.flexy.taskflow`) : 10 animations 3D pour le Task Changer (Applis récentes).
- **Font Studio** (`dev.flexy.fontstudio`) : changement de police système en 1 clic (sans ZIP ni flash manuel par police), aperçu interactif et import `.ttf/.otf`.

## Compilation
```bash
./gradlew assembleRelease
# ou avec gradle système :
gradle assembleRelease
```

> **Note sur la signature** : le fichier `app/fluidlock-release.jks` n'est volontairement pas versionné dans Git. Recrée un keystore local ou conserve une copie hors-ligne de ton `.jks` pour pouvoir installer les futures mises à jour par-dessus l'APK existant.
