# Nouvelle Architecture pour les Éléments du Jardin

Ce document explique la nouvelle architecture mise en place pour résoudre les problèmes d'affichage des chemins et des plantes vivaces dans le Plan de Jardin.

## Problèmes Résolus

1. **Affichage des chemins** : Les chemins n'apparaissaient pas correctement sur le plan lors de leur création
2. **Gestion des plantes vivaces** : Les plantes vivaces avaient des problèmes de visibilité et de rafraîchissement
3. **Code complexe et difficile à maintenir** : Les méthodes `setPlacements()` et `drawPlacement()` étaient trop complexes
4. **Typification insuffisante** : Utilisation de conditions pour déterminer le type d'élément

## Nouvelle Structure de Données

### Classes de Base

1. **GardenElement** (classe abstraite)
   - Propriétés communes à tous les éléments (id, position, dimensions, etc.)

2. **PlantPlacementElement** (pour les plantes)
   - Spécialisation pour les plantes (annuelles et vivaces)
   - Propriétés : seedId, perennialId, plantingDate, etc.
   - Méthodes utilitaires : isPerennial, isAnnual

3. **PathElement** (pour les chemins)
   - Spécialisation pour les chemins
   - Propriété spécifique : pathTexture

4. **GardenElementsState** (conteneur d'état)
   - Regroupe tous les éléments du jardin
   - Sépare clairement les chemins des plantes
   - Fournit des statistiques (totalElementsCount, perennialCount, etc.)

### Mappers

Des fonctions de conversion ont été créées pour assurer la compatibilité avec le modèle de données existant :

- `PlantPlacementElement.toEntity()` : Convertit en entité PlantPlacement pour la persistance
- `PathElement.toEntity()` : Convertit en entité PlantPlacement avec type PATH
- `PlantPlacement.toDomainObject()` : Convertit une entité en objet du domaine approprié
- `List<PlantPlacement>.toGardenElementsState()` : Convertit une liste d'entités en GardenElementsState

## Modifications Clés

### ViewModel

Le `GardenPlanViewModel` a été modifié pour :
- Exposer un `StateFlow<GardenElementsState>` contenant les éléments typés
- Fournir des méthodes spécifiques pour créer/manipuler chaque type d'élément
- Maintenir la compatibilité avec le code existant
- Simplifier le rafraîchissement des données

### Vue

Une nouvelle classe `GardenPlanViewExt` a été créée pour :
- Utiliser la nouvelle structure de données typée
- Implémenter des méthodes de dessin spécifiques à chaque type d'élément
- Améliorer la gestion des événements tactiles
- Réduire la quantité de logging et améliorer les performances

### Dialogue

Le `PathDialog` a été adapté pour utiliser la nouvelle architecture :
- Appel direct à `createPathElement()` plutôt qu'à `createPath()`
- Simplification du code de rafraîchissement
- Amélioration du débuggage conditionnel

## Avantages de la Nouvelle Architecture

1. **Séparation des Préoccupations** : Chaque type d'élément a sa propre classe
2. **Typification Forte** : Plus besoin de vérifier les types avec des conditions
3. **Code Plus Lisible** : Les méthodes de dessin sont spécifiques à chaque type
4. **Compatibilité** : Fonctionne avec la base de données existante
5. **Extensibilité** : Facilite l'ajout de nouveaux types d'éléments à l'avenir

## Comment Utiliser

### Création d'Éléments

```kotlin
// Créer un chemin
viewModel.createPathElement(
    name = "Mon chemin",
    xPosition = 100f,
    yPosition = 200f,
    widthCm = 50,
    heightCm = 100,
    rotationDegrees = 0f,
    pathTexture = PathTexture.CONCRETE.storageKey
)

// Créer une plante vivace
viewModel.createPlantElement(
    plotId = 1,
    perennialId = 42,
    name = "Romarin",
    xPosition = 150f,
    yPosition = 150f,
    widthCm = 30,
    heightCm = 30,
    isCircular = true
)
```

### Affichage des Éléments

```kotlin
// Dans un Fragment ou une Activité
viewLifecycleOwner.lifecycleScope.launch {
    viewModel.gardenElements.collect { elements ->
        gardenPlanView.setGardenElements(elements)
    }
}
```

### Migration Progressive

Pour une migration progressive, les deux approches peuvent coexister :

```kotlin
// Vue existante : utilise l'ancienne structure
gardenPlanView.setPlacements(viewModel.allPlacements.value)

// Nouvelle vue : utilise la nouvelle structure
gardenPlanViewExt.setGardenElements(viewModel.gardenElements.value)
```

## Améliorations Futures

1. Implémenter un système de calques pour afficher/masquer des types d'éléments
2. Ajouter un mode aperçu global avec zoom automatique
3. Améliorer les indications visuelles pour les plantes vivaces
4. Ajouter une légende pour les différents types d'éléments
5. Faciliter le positionnement précis des éléments
6. Créer un système de cache pour éviter les recalculs inutiles