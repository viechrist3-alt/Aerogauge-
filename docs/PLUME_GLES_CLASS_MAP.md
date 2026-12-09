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


## Intégration RT64 vérifiée (révisions épinglées)

L'inspection des sources amont confirme les points suivants :

- `RT64::Application::setup` ne déclare et ne sélectionne que D3D12, Metal et Vulkan. Il n'existe pas encore de branche OpenGL ES ni de factory `CreateGLESInterface`.
- Le choix du backend passe par `UserConfiguration::GraphicsAPI`; ajouter seulement une classe Plume ne suffit donc pas. Il faudra ajouter proprement l'option GLES, sa sérialisation et sa validation de disponibilité.
- Le CMake Plume ajoute actuellement `plume_vulkan.cpp` comme source de base, puis Metal ou D3D12 selon la plateforme. Le backend GLES devra être ajouté explicitement pour Android, sans retirer Vulkan des autres cibles.
- Les shaders RT64 sont compilés depuis HLSL en SPIR-V. Le compilateur RT64 traite actuellement DXIL et SPIR-V, pas ESSL. Un backend GLES ne peut donc pas transmettre directement les blobs SPIR-V à `glShaderSource`.
- Le sous-module SPIRV-Cross est déjà présent dans RT64, mais l'outil actuellement configuré dans `src/tools/spirv_cross_msl` ne lie que `spirv-cross-core` et `spirv-cross-msl`. Il faudra activer/relier explicitement le backend `spirv-cross-glsl` et utiliser son mode ESSL (ou créer une conversion au build). Les bindings, push constants, layouts, images de stockage et compute doivent être testés avant de déclarer les shaders compatibles.
- Le chemin de création de fenêtre RT64 contient encore des branches Android marquées « unimplemented » lorsque l'application doit créer elle-même une fenêtre. Le port doit réutiliser le `ANativeWindow` fourni par le frontend Android et gérer le cycle de vie de la surface EGL.

## Ordre d'intégration corrigé

1. Ajouter un choix GLES Android dans RT64 et une factory, tout en conservant Vulkan comme backend de secours sur les appareils compatibles.
2. Créer et détruire le contexte EGL à partir du `ANativeWindow` fourni; gérer perte/recréation de surface.
3. Ajouter la traduction SPIR-V vers ESSL et les tests de shaders vertex/fragment/compute.
4. Implémenter les ressources Plume et le RHI graphique, puis le compute.
5. Brancher le backend dans le workflow Android et compiler le véritable `libmain.so` / APK AeroGauge.
6. Tester sur le Hot 60i avec les capacités réellement détectées.

Ces constats proviennent des sources épinglées RT64 `f0728a2520d5aa735886240de3fee75cc805f6d6` et Plume `51b1ad443b9f202c5cfc930ae25345d3f2ba7716`. Ils décrivent le travail restant; ils ne prétendent pas que le backend existe déjà.

## Limite actuelle

Le dépôt contient un probe Java GLES 3.2 et des documents d'audit. Aucun backend Plume GLES C++ n'a encore été écrit ou compilé. Ce fichier est un plan de classes, pas une preuve de support graphique.
