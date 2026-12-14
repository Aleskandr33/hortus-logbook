# Hortus Logbook — Carnet de bord du jardin

🇬🇧 [English version](README.md)

Application Android pour tenir le journal de son potager et de son jardin : semis, plantations, récoltes, plan du jardin, conseils de culture et statistiques. Sans publicité, disponible en français, anglais, allemand, espagnol, italien et portugais.

## Fonctionnalités

- **Calendrier** des activités : semis, plantation, rempotage, arrosage, floraison, récolte, amendement, traitement, taille, multiplication, achat
- **Journal** des activités passées et liste **À faire** des activités prévues, avec rappels par notification
- **Fiches plantes** annuelles (graines) et vivaces : périodes de culture, photos, notes, prix
- **Scan de sachets de graines** (OCR) et identification de plantes par photo (PlantNet)
- **Plan du jardin** : parcelles, allées et emplacements des plantes
- **Assistant** : rotation des cultures, associations de plantes, tâches en retard
- **Récoltes, budget et statistiques** : tendances, classements, économies réalisées
- **Notes**, recherche globale, export PDF, sauvegarde et restauration JSON, synchronisation avec l'agenda Android
- Thème clair et sombre, 6 langues

## Compiler le projet

Prérequis : [Android Studio](https://developer.android.com/studio) récent (JDK 17 inclus) et le SDK Android 36.

1. Cloner le dépôt et l'ouvrir dans Android Studio.
2. **Firebase** : le build attend un fichier `app/google-services.json`, qui n'est pas versionné. Créez un projet Firebase gratuit avec une application Android `com.hortusapp.hortuslogbook`, puis placez le fichier téléchargé dans `app/`.
3. **PlantNet** (facultatif) : pour l'identification de plantes par photo, ajoutez votre clé API [PlantNet](https://my.plantnet.org/) dans `local.properties` :
   ```properties
   plantnet.api.key=VOTRE_CLE
   ```
   Sans clé, l'application fonctionne, seule l'identification PlantNet est indisponible.
4. Lancer la configuration `app` (build *debug*).

En ligne de commande :

```bash
./gradlew :app:assembleDebug        # APK de debug
./gradlew :app:testDebugUnitTest    # tests unitaires
./gradlew :app:connectedDebugAndroidTest  # tests instrumentés (appareil ou émulateur connecté)
```

## Technologies

Kotlin, vues XML avec ViewBinding, architecture MVVM, Room, Hilt, Coroutines/Flow, WorkManager, DataStore, ML Kit (OCR), MPAndroidChart, iText (PDF), Glide, Firebase (Analytics, Crashlytics).

## Contribuer

Les rapports de bugs, suggestions et pull requests sont les bienvenus. Ouvrez d'abord une *issue* pour discuter des changements importants.

## Licence

Copyright © 2025-2026 Aleskandr33

Ce programme est un logiciel libre : vous pouvez le redistribuer et/ou le modifier selon les termes de la **GNU General Public License version 3**, telle que publiée par la Free Software Foundation. Il est distribué dans l'espoir qu'il sera utile, mais **sans aucune garantie**. Voir le fichier [LICENSE](LICENSE) pour le texte complet.

Les icônes de navigation proviennent de [Material Symbols](https://fonts.google.com/icons) (Google), distribuées sous [licence Apache 2.0](https://www.apache.org/licenses/LICENSE-2.0).
