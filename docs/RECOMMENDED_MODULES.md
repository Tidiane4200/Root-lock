# Modules LSPosed complémentaires recommandés (One UI)

Voici la liste des **modules communautaires recommandés** à combiner avec **Fluid Lock** pour une personnalisation complète de Samsung One UI (testés sur Galaxy S23 — One UI 9 / Android 17 avec Vector / LSPosed).

> Par respect pour les auteurs et pour toujours obtenir la dernière version officielle à jour, nous référençons directement leurs **dépôts GitHub ou canaux officiels** plutôt que de redistribuer leurs APK.

---

| Module | Paquet | Source officielle | Ce qu'il ajoute avec Fluid Lock |
| :--- | :--- | :--- | :--- |
| **OneFluid** | `com.fluidmilk.notifications` | [Telegram officiel (`@claixsmodule`)](https://t.me/claixsmodule) | Horloge animée lockscreen → accueil façon ColorOS (**Fluid Clock** avec profondeur IA), pop-ups de notifications liquide *Milk / Glass*, *Fluid Island* et *Fluid Lock*. |
| **Dynamic Island** | `dev.android.dynamicisland` | [github.com/sampple-korea/dynamicisland](https://github.com/sampple-korea/dynamicisland) | Remplace la capsule Now Bar autour du poinçon caméra par une Dynamic Island interactive style ColorOS / HyperOS (médias, appels, minuteurs, navigation, OTP). |
| **One UI X** | `io.github.soclear.oneuix` | [github.com/SoClear/OneUIX](https://github.com/SoClear/OneUIX) | Extension système complète pour One UI : personnalisation avancée de la barre d'état, panneau rapide, luminosité AOD, icônes de notifications en couleur et levée de limites Samsung. |
| **MyColourfulGesture** | `io.github.cq61tech.mycolourfulgesture` | [github.com/cq61tech/MyColourfulGesture](https://github.com/cq61tech/MyColourfulGesture) | Personnalisation complète de la barre de navigation gestuelle (couleurs Monet ou dégradés, opacité, taille, forme et styles contextuels). |
| **PrismLock** | `io.github.aureliomo.prismlock` | [github.com/AurelioMo/prismlock](https://github.com/AurelioMo/prismlock) | Personnalise l'icône et les effets tactiles du capteur d'empreinte sous l'écran Samsung (catalogue intégré ou animations PNG/Lottie personnalisées). |

---

## Conseils de cohabitation avec Fluid Lock

- **Ne garde pas les anciens modules individuels** (`Fluid Motion`, `PageFlow`, `VerticalStack`, `Font Studio`) : ils sont déjà tous fusionnés dans **Fluid Lock**.
- Si tu utilises **OneFluid** + **Dynamic Island** ensemble, évite d'activer deux îlots dynamiques en même temps (garde celui que tu préfères).
- Après installation ou mise à jour d'un module, active-le dans **Vector / LSPosed** avec le scope conseillé par le module, puis redémarre **One UI Home** (ou fais un *Soft Reboot* pour les modules ciblant `SystemUI`).
