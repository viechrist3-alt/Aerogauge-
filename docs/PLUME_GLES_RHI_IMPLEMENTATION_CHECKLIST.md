# Plume GLES — contrat d'implémentation G1.2

Révision auditée : `renderbag/plume@51b1ad443b9f202c5cfc930ae25345d3f2ba7716`  
Date : 2026-12-09

## Résultat de l'audit de l'interface C++

L'interface publique `plume_render_interface.h` contient **103 déclarations de méthodes virtuelles pures** réparties entre les ressources, les descripteurs, le swapchain, les commandes, les queues, les pools, les queries, le device et l'interface. Ce nombre est un inventaire mécanique des déclarations `virtual ... = 0` du fichier à la révision ci-dessus; il ne signifie pas que 103 fonctions GLES indépendantes sont nécessaires au rendu AeroGauge.

Un backend concret ne peut pas être un simple objet qui retourne « non supporté » partout : les méthodes appelées par RT64 doivent avoir une sémantique correcte, et les capacités annoncées doivent correspondre au pilote.

## Implémentation par lots

### Lot A — contexte et objets de base
- [ ] Interface GLES, sélection de device et description GPU.
- [ ] Device capabilities issues des limites/extensions GLES réelles.
- [ ] Buffer + map/unmap + vues structurées/formattées compatibles avec les usages réellement demandés.
- [ ] Textures + vues + formats renderables.
- [ ] Samplers.
- [ ] Framebuffers et validation de complétude.

### Lot B — shaders et ressources liées
- [ ] Conversion SPIR-V vers ESSL 3.20 avec SPIRV-Cross.
- [ ] Réflexion des ressources, descriptor sets et bindings.
- [ ] Layouts de pipeline et traduction des push constants.
- [ ] Descriptor sets avec validation stricte des indices et types.
- [ ] Pipelines compute et graphics.

### Lot C — commandes et synchronisation
- [ ] Command list GLES sérialisée sur le thread/context propriétaire.
- [ ] Draw, indexed draw, dispatch et états raster.
- [ ] Barrières mémoire GLES correctes selon les usages.
- [ ] Copies buffer/texture et resolve.
- [ ] Fence CPU/GPU et attente.
- [ ] Swapchain EGL : acquire, present, resize, pause/reprise et perte de surface.

### Lot D — intégration AeroGauge
- [ ] RT64 expose une valeur GraphicsAPI GLES explicite.
- [ ] Le mode GLES ne charge ni ne crée de device Vulkan.
- [ ] SDL Android crée un contexte OpenGL au lieu d'une fenêtre Vulkan.
- [ ] RT64 n'active pas les ressources ray tracing en mode GLES.
- [ ] Les shaders raster ET compute réellement utilisés par AeroGauge compilent.
- [ ] Une scène réelle est rendue avant toute annonce de compatibilité.

## Décisions de compatibilité

- **Ray tracing, acceleration structures et shader binding tables :** non pris en charge dans le premier backend. Le backend doit annoncer ces capacités comme indisponibles et RT64 doit éviter ces chemins.
- **Device address / bindless / descriptor indexing / scalar block layout :** ne pas simuler ces fonctions. Toute utilisation par un shader ou une commande doit être traduite explicitement ou rejetée.
- **Queues :** une queue GLES sérialisée pour le premier jalon; ne pas exposer de parallélisme fictif.
- **Échec d'une fonction :** diagnostic explicite et arrêt contrôlé; aucun fallback Vulkan silencieux si GLES a été demandé explicitement.

## Tests bloquants

1. Compilation NDK ARM64 avec le vrai sous-module Plume épinglé.
2. Création/destruction EGL sur Android et recréation après perte de surface.
3. Tests C++ des ressources et des commandes sur un contexte GLES réel.
4. Compilation et exécution d'un shader graphics et d'un shader compute issus du chemin SPIR-V → ESSL.
5. Validation des barrières, copies, framebuffers et présentation.
6. Rendu d'une scène AeroGauge sur l'appareil cible.
7. Seulement après ces tests : génération et publication de l'APK AeroGauge GLES.

## État honnête

Ce document est un contrat de travail dérivé du header amont. Il ne constitue pas une implémentation GLES. À cette étape, le probe Android GLES 3.2 existe, mais le backend Plume GLES, l'intégration RT64 et l'APK AeroGauge GLES restent à construire.
