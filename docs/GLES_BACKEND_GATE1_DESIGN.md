# Gate 1 — Architecture du backend Plume OpenGL ES 3.2

Date : 2026-12-09  
Cible de validation : Infinix Hot 60i, ARM Mali-G52 MC2, OpenGL ES 3.2  
Plume intégré : sous-module RT64, révision `51b1ad443b9f202c5cfc930ae25345d3f2ba7716`

## Décision

Créer un backend Plume indépendant nommé GLES, activable explicitement à la compilation Android. Ne pas remplacer ni supprimer Vulkan : le backend Vulkan reste la référence et le fallback sur les appareils compatibles.

Le probe exécuté sur le Hot 60i valide les fonctions de base GLES 3.2 (GLSL graphics, framebuffer RGBA8 + depth24, compute shader/dispatch). Il ne valide pas encore les fonctions RHI de Plume ni les shaders de RT64.

## Faits relevés dans l'interface Plume

L'interface commune est définie dans `plume_render_interface.h`. Elle expose notamment :

- `RenderDevice` : création des ressources, shaders, samplers, pipelines, framebuffers, queues et query pools.
- `RenderCommandQueue` / `RenderCommandList` : soumission et enregistrement des commandes.
- `RenderPool`, `RenderBuffer`, `RenderTexture` : mémoire et ressources.
- `RenderDescriptorSet` / `RenderPipelineLayout` : association des ressources aux shaders.
- `RenderSwapChain` : acquisition, présentation, redimensionnement et synchronisation.
- Les commandes couvrent aussi les accélérations ray tracing, qui ne seront pas prises en charge dans ce backend GLES.

L'interface commune expose des formats shader `DXIL`, `SPIRV`, `METAL`; aucun format GLSL n'est défini. Le chemin réaliste est donc d'accepter les SPIR-V générés par RT64 et de les convertir vers GLSL ES 3.20 au moment de la création du shader, avec SPIRV-Cross.

## Matrice de capacités initiale

| Fonction RHI | Stratégie GLES 3.2 |
|---|---|
| Contexte Android | EGL + ANativeWindow, cycle de vie Android explicite |
| Swapchain | FBOs couleur en offscreen + blit vers framebuffer EGL + eglSwapBuffers |
| Buffers vertex/index/UBO/SSBO | GL buffers; vérifier chaque usage et alignement |
| Textures 2D/3D/cubemap | Textures GLES; vérifier format et extensions |
| Samplers | Sampler objects GLES |
| Shaders SPIR-V | SPIRV-Cross vers ESSL 3.20; compilation/link GLES |
| Descriptor sets | Aplatir (set,binding) en espaces de binding GLES séparés par type |
| Push constants | Uniforms ou UBO dédié; mise à jour via réflexion SPIRV-Cross |
| Pipelines graphiques | Programmes GL + état dynamique explicite |
| Compute | GLES 3.1+; dispatch + glMemoryBarrier selon les usages |
| Barrières | Traduction prudente vers glMemoryBarrier; synchronisation CPU/GPU séparée |
| Copies/résolution | glCopyBufferSubData, glCopyImageSubData si supporté, FBO/blit sinon |
| Queries | Optionnel; activer uniquement après détection des extensions |
| Ray tracing / AS / SBT | Non supporté; capacités false et appels refusés clairement |
| Bindless / BDA / scalar block layout | Non supportés dans le profil de base GLES |
| Géométrie | Vérifier la présence réelle de GLES 3.2 et les limites du pilote |

Les capacités doivent être renseignées depuis le contexte réel, pas codées en dur : `GL_VENDOR`, `GL_RENDERER`, `GL_VERSION`, limites GL, extensions, formats renderable et sample counts.

## Points de conversion shader obligatoires

1. Lire le SPIR-V et créer un compilateur SPIRV-Cross ciblant ESSL 3.20.
2. Réfléchir les ressources et les décorations DescriptorSet/Binding.
3. Construire une table de bindings stable et sans collision, en tenant compte des espaces distincts UBO, SSBO, textures et samplers.
4. Combiner les images et samplers séparés quand le shader le requiert.
5. Convertir les push constants en uniforms/UBO, avec les offsets et tailles reflétés.
6. Vérifier les layouts de buffers : les layouts Vulkan/DX ne peuvent pas être supposés identiques à std140/std430 sur toutes les structures.
7. Appliquer la convention de coordonnées et le flip Y une seule fois; comparer le résultat avec Vulkan.
8. Refuser un shader si une capacité requise est absente, plutôt que de produire silencieusement un rendu incorrect.

SPIRV-Cross documente explicitement la conversion vers GLSL ES, l'aplatissement des descriptor sets, la combinaison image/sampler et la réflexion des push constants. Ces opérations sont nécessaires pour une traduction fiable; une simple conversion de texte ne suffit pas.

## Synchronisation et swapchain

OpenGL ES est un contexte d'exécution séquencé, pas un clone des queues explicites Vulkan. Le premier backend doit utiliser une seule queue GLES sérialisée. Les fences internes peuvent s'appuyer sur `glFenceSync` / `glClientWaitSync`; les sémaphores inter-queues ne doivent pas prétendre fournir une synchronisation inexistante.

Le swapchain doit gérer EGL et Android : perte/recréation de surface, pause/reprise, dimensions qui changent, destruction de contexte. Les textures de rendu internes doivent être copiées/blittées vers le framebuffer de présentation avant `eglSwapBuffers`.

## Étapes d'implémentation et critères d'acceptation

- **G1.1 — Sélection backend** : option CMake explicite `AERO_RENDERER=VULKAN|GLES`; le défaut reste Vulkan; la configuration GLES ne doit pas inclure le loader Vulkan.
- **G1.2 — Contexte/device** : EGL + ANativeWindow, description GPU, limites et capacités interrogées; test de création/destruction et reprise de surface.
- **G1.3 — Ressources** : buffers, textures, views, samplers et framebuffers; tests de lecture/écriture et validation des formats.
- **G1.4 — Shaders** : intégrer SPIRV-Cross, convertir un vertex/fragment et un compute SPIR-V de test, compiler et lier sur appareil.
- **G1.5 — Pipeline/commandes** : draw, indexed draw, dispatch, clear, copy et barrières; comparer des images de référence.
- **G1.6 — RT64 vertical slice** : afficher une scène AeroGauge réelle; ensuite seulement mesurer FPS, stabilité et chauffe.

## Risques bloquants connus

- L'interface Plume comporte un grand nombre de méthodes abstraites; une implémentation partielle ne peut pas être présentée comme un backend opérationnel.
- Les opérations Vulkan de descripteurs, push constants, layouts mémoire et barrières exigent une traduction explicite.
- Les textures compressées BC/DXT ne sont pas garanties par GLES de base; il faudra détecter les extensions ou décompresser en formats pris en charge.
- Les fonctions de ray tracing et acceleration structures doivent être désactivées et vérifiées dans RT64 avant de créer un device GLES.
- Le test physique actuel ne fournit aucune mesure de performance et ne garantit pas le bon fonctionnement de shaders RT64.

## État

- [x] Probe GLES 3.2 compilé en CI.
- [x] Probe exécuté sur Infinix Hot 60i : graphics, framebuffer et compute PASS.
- [x] Contrat RHI Plume et options Android actuelles inspectés.
- [x] Architecture et critères d'acceptation Gate 1 documentés.
- [ ] Backend Plume GLES implémenté.
- [ ] Conversion SPIR-V RT64 vers ESSL 3.20 intégrée.
- [ ] Scène AeroGauge rendue sur le Hot 60i.
- [ ] APK AeroGauge GLES construit et testé.

**Important :** ce document est une spécification d'implémentation et non une déclaration qu'un backend GLES existe déjà.
