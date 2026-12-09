# Plume GLES — classe map et ordre de portage

Référence : `renderbag/plume@51b1ad443b9f202c5cfc930ae25345d3f2ba7716`

Ce document sert de plan de portage du RHI réel. Il ne déclare aucune classe implémentée.

## Fichiers amont à préserver

- `plume_render_interface.h` : contrat abstrait partagé par tous les backends.
- `plume_render_interface_types.h` : descriptions, formats, usages, barrières et capacités.
- `plume_render_interface_builders.h` : helpers de construction.
- `plume_vulkan.h/.cpp` : référence comportementale pour la sémantique des ressources et commandes.

Le backend GLES devra être ajouté comme paire de fichiers `plume_gles.h/.cpp`; ne pas modifier le backend Vulkan pour le faire compiler sur les appareils Mali.

## Classes concrètes à créer

| Classe GLES | Interface Plume | Responsabilité |
|---|---|---|
| `GLESInterface` | `RenderInterface` | Détecter le contexte courant, décrire le GPU, créer le device |
| `GLESDevice` | `RenderDevice` | Capacités GLES, création de toutes les ressources et pipelines |
| `GLESBuffer` | `RenderBuffer` | Allocation GL buffer, mapping et vues compatibles |
| `GLESTexture` | `RenderTexture` | Allocation, format, mipmaps et vues |
| `GLESTextureView` | `RenderTextureView` | Vue typée d'une texture |
| `GLESSampler` | `RenderSampler` | État de filtrage et adressage |
| `GLESShader` | `RenderShader` | Source ESSL compilée et diagnostics |
| `GLESPipelineLayout` | `RenderPipelineLayout` | Réflexion des ressources et traduction des layouts |
| `GLESDescriptorSet` | `RenderDescriptorSet` | Table de ressources avec validation stricte |
| `GLESGraphicsPipeline` / `GLESComputePipeline` | `RenderPipeline` | État graphique ou compute lié au programme GL |
| `GLESFramebuffer` | `RenderFramebuffer` | Attachements, dimensions et statut de complétude |
| `GLESCommandList` | `RenderCommandList` | Enregistrement des opérations, exécution sur contexte propriétaire |
| `GLESCommandQueue` | `RenderCommandQueue` | Ordonnancement sérialisé, soumission et présentation |
| `GLESSwapChain` | `RenderSwapChain` | Surface EGL, acquisition, présentation et redimensionnement |
| `GLESFence` | `RenderCommandFence` | Synchronisation GPU/CPU |
| `GLESQueryPool` | `RenderQueryPool` | Résultats de requêtes et horodatages supportés |

## Sous-ensemble initial obligatoire

L'ordre de réalisation est volontairement strict :

1. Interface + Device, avec détection des limites GLES.
2. Buffer et Texture, sans annoncer de support de fonctionnalités absentes.
3. Shader ESSL et PipelineLayout/DescriptorSet.
4. GraphicsPipeline et Framebuffer.
5. CommandList pour draw, drawIndexed, clear, viewport/scissor et barrières.
6. ComputePipeline et dispatch, car RT64 utilise des passes compute.
7. SwapChain EGL, puis fences et copies.
8. Ajouter les fonctionnalités restantes uniquement après audit des appels RT64.

Les opérations ray tracing, acceleration structures et shader binding table restent explicitement indisponibles au premier jalon. Toute méthode non applicable doit échouer de manière explicite si elle est appelée; elle ne doit jamais simuler un succès.

## Critère de passage au portage RT64

Le backend ne doit être référencé dans le CMake RT64 qu'après :
- compilation NDK ARM64 du backend Plume;
- exécution de tests de ressources, graphics et compute sur un contexte EGL;
- tests de cycle de vie de surface;
- tests d'erreurs GL après chaque groupe d'opérations;
- vérification que les capacités annoncées sont un sous-ensemble exact des capacités réellement exposées.

## Limite actuelle

Le dépôt contient un probe Java GLES 3.2 et des documents d'audit. Aucun backend Plume GLES C++ n'a encore été écrit ou compilé. Ce fichier est un plan de classes, pas une preuve de support graphique.
