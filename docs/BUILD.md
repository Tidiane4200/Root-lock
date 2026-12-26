# Guide de compilation & signature — Fluid Lock

## Prérequis
- **JDK 17** (`JAVA_HOME` pointant vers un JDK 17)
- **Android SDK** avec `compileSdk 36` (et `build-tools`)
- **Gradle 8.13+**

## 1. Configurer le SDK local
Crée un fichier `local.properties` à la racine du dépôt (ignoré par Git) :
```properties
sdk.dir=/chemin/vers/ton/Android/Sdk
```

## 2. Compiler une version Debug (rapide)
```bash
gradle assembleDebug
```
L'APK généré se trouve dans :
`app/build/outputs/apk/debug/app-debug.apk`

## 3. Compiler une version Release signée
Par sécurité, le keystore `.jks` n'est pas inclus dans le dépôt Git. Pour générer le tien une seule fois :
```bash
keytool -genkeypair -v \
  -keystore app/fluidlock-release.jks \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -alias fluidmotion \
  -storepass fluidmotion123 -keypass fluidmotion123 \
  -dname "CN=FluidLock, O=Custom, C=FR"
```
*(Tu peux bien sûr personnaliser le mot de passe et l'alias dans `app/build.gradle`.)*

Puis compile l'APK signé :
```bash
gradle assembleRelease
```
L'APK final se trouve dans :
`app/build/outputs/apk/release/app-release.apk`

## 4. Installer via ADB
```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```
