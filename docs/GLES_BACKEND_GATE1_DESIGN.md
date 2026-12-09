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


## Intégration réelle dans RT64 et le port Android

L'inspection du code amont a révélé des points d'intégration supplémentaires qui doivent être traités avant le premier lancement GLES :

1. `src/hle/rt64_application.cpp` ne sélectionne actuellement que D3D12, Metal et Vulkan. Ajouter une classe Plume GLES ne suffit pas : RT64 doit exposer un choix GraphicsAPI GLES et créer l'interface correspondante.
2. `src/rt64_renderer.cpp` traduit la configuration du port vers les choix GraphicsAPI RT64. Il faut ajouter le choix GLES et empêcher le mode Automatic de retomber silencieusement sur Vulkan lorsque GLES est explicitement sélectionné.
3. `cmake/Android.cmake` force aujourd'hui `PLUME_SDL_VULKAN_ENABLED ON` et construit `aero_vulkan`. Le profil GLES doit activer SDL OpenGL, créer un contexte EGL/OpenGL et ne pas lier le loader Vulkan ni la bibliothèque de contournement Vulkan.
4. `src/main.cpp` crée actuellement la fenêtre SDL avec `SDL_WINDOW_VULKAN`. Le chemin GLES devra demander `SDL_WINDOW_OPENGL`, créer le contexte sur le thread graphique et le détruire proprement avant la fenêtre.
5. La pipeline shader RT64 choisit actuellement les formats shader via l'interface Plume. Le nouveau backend devra annoncer une stratégie shader compatible avec la compilation SPIR-V actuelle et convertir vers ESSL avant compilation GL. Il faudra vérifier les chemins raster ET compute, pas uniquement un shader de démonstration.

Ces points montrent que le travail traverse trois couches (port Android, sélection d'API RT64, backend Plume). Il faut garder une option de build indépendante et tester chaque couche avant de tenter un APK complet.

## Contrôle de sélection d'API

- [ ] L'option de build GLES ne configure plus Vulkan par erreur.
- [ ] La fenêtre Android utilise un contexte OpenGL/EGL, pas une surface Vulkan.
- [ ] RT64 expose et sélectionne explicitement GLES.
- [ ] Une erreur de création GLES retourne un diagnostic explicite; pas de fallback automatique silencieux vers Vulkan.
- [ ] Le backend Vulkan existant continue à compiler et reste inchangé quand GLES n'est pas sélectionné.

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
- [x] Points d'intégration RT64, SDL Android et CMake identifiés dans le code amont.
- [ ] Backend Plume GLES implémenté.
- [ ] Conversion SPIR-V RT64 vers ESSL 3.20 intégrée.
- [ ] Scène AeroGauge rendue sur le Hot 60i.
- [ ] APK AeroGauge GLES construit et testé.

**Important :** ce document est une spécification d'implémentation et non une déclaration qu'un backend GLES existe déjà.

## Reprise du dépôt — structure réelle vérifiée le 2026-12-09

Le dépôt personnel `viechrist3-alt/Aerogauge-` est le dépôt de configuration/build Android, pas le checkout des sources C++ du jeu. Son workflow `.github/workflows/android.yml` clone séparément `alondero/aerogauge-recomp` dans le dossier `source`, puis clone ce dépôt dans `config`. Les modifications de RT64/Plume doivent donc être conservées comme patches versionnés dans le dépôt de configuration et appliquées au sous-module du checkout source pendant le workflow. Modifier un chemin `src/...` directement à la racine du dépôt de configuration ne modifierait pas le code compilé.

Références vérifiées :
- AeroGauge upstream HEAD au moment de l'inspection : `2072f94169544d02ffc2e2e1b249fbdfe302d63e`.
- Sous-module RT64 épinglé par cet upstream : `f0728a2520d5aa735886240de3fee75cc805f6d6`.
- Sous-module N64ModernRuntime : `cdf5abbd5026fef5c364c676e4667c45e42b6863`.
- Sous-module RecompFrontend : `b1a1477c6556aeb7ed45defbfb5924f721efebc1`.

Le workflow Android actuel clone `alondero/aerogauge-recomp@main` avec les sous-modules, puis clone la configuration. Il télécharge la ROM privée dans le checkout temporaire source, applique le script de build upstream et produit l'APK. Le point d'injection maintenable est donc :
1. stocker les patches backend dans le dépôt personnel;
2. appliquer les patches au checkout `source/lib/rt64` après le checkout upstream et avant la compilation;
3. vérifier que chaque patch s'applique au commit épinglé;
4. construire et tester le backend avant de publier un APK.

## Confirmation du blocage Android existant

Le fichier upstream `cmake/Android.cmake` active explicitement `PLUME_SDL_VULKAN_ENABLED` et construit `aero_vulkan`. Le CMake racine active aussi les définitions `PLUME_SDL_VULKAN_ENABLED` et `RT64_SDL_WINDOW_VULKAN` sur Android.

La série de patches Android upstream confirme le contrôle de compatibilité dans RT64 : le patch `0019-rt64-android-cross-build.patch` vérifie que le périphérique Vulkan annonce `descriptorIndexing` et `scalarBlockLayout`; sinon le setup retourne `GraphicsDeviceNotFound`. Ce contrôle protège contre une initialisation Vulkan non prise en charge. Il ne faut pas le supprimer pour forcer le lancement.

Le patch `0020-plume-android-sdl-window.patch` configure la fenêtre SDL et l'initialisation Vulkan pour Android. Il ne constitue pas un backend GLES. Le futur backend doit remplacer cette sélection par une voie SDL OpenGL/EGL cohérente avec RT64 et Plume, tout en conservant le chemin Vulkan intact.

## Gate 1 — sous-étapes révisées

- **G1.0 — intégration des patches** : le workflow de configuration applique les patches du dépôt personnel au checkout source après vérification du commit RT64.
- **G1.1 — sélection API** : étendre l'énumération et la configuration RT64 pour GLES, ainsi que le mapping AeroGauge; le choix explicite GLES ne doit jamais basculer silencieusement sur Vulkan.
- **G1.2 — fenêtre/context** : créer le contexte OpenGL ES sur le thread SDL Android et gérer perte/recréation de surface.
- **G1.3 — Plume RHI** : fournir une implémentation complète de l'interface Plume requise par RT64; aucun backend incomplet ne doit être présenté comme compilable.
- **G1.4 — shaders** : SPIR-V vers ESSL 3.20, bindings, layouts et push constants validés.
- **G1.5 — scène verticale** : démarrer AeroGauge, afficher une vraie scène et vérifier les commandes raster/compute.
- **G1.6 — APK et test matériel** : construire l'APK final, vérifier installation, stabilité et performances sur le Hot 60i.

État de reprise : le dépôt de configuration et la branche sont accessibles; les références upstream et le point d'injection du workflow sont identifiés. Aucun code de backend GLES RT64/Plume n'est encore revendiqué.

## CI reprise du 2026-12-09

Le workflow Android `48336184113` a validé le checkout du commit source épinglé, le checkout du dépôt de configuration et l'injection du hook local dans `scripts/build_android.py`. Il s'est arrêté avant la compilation : le secret GitHub Actions `DROPBOX_ACCESS_TOKEN` est absent (`Missing DROPBOX_ACCESS_TOKEN secret`). Le téléchargement de la ROM privée n'a donc pas pu démarrer. Aucun problème de compilation C++ n'a été observé dans ce run, car les étapes de compilation ont été ignorées.

Pour éviter que l'absence de ROM bloque toutes les validations, un workflow indépendant `.github/workflows/host-tests.yml` a été ajouté. Il récupère le commit upstream épinglé sans sous-modules et exécute les tests CMake `AERO_HOST_TESTS_ONLY`, qui ne nécessitent ni ROM, ni sous-modules, ni secret Dropbox. Ce workflow ne valide pas RT64 ni le backend GLES; il fournit une vérification de non-régression du code hôte indépendant.

Résultat confirmé : workflow `48339587540` réussi. Les 12 tests hôtes sont passés (100 %, 0 échec). Cela valide uniquement la suite de tests sans ROM; ce n'est pas un test RT64/GLES.

## Audit concret de l'interface Plume — 2026-12-09

Inspection du sous-module exact `renderbag/plume@51b1ad443b9f202c5cfc930ae25345d3f2ba7716`, notamment `plume_render_interface.h` et `plume_render_interface_types.h`.

Le contrat Plume dépasse largement le rendu d'un triangle. Il expose la création de buffers, textures, vues, samplers, framebuffers, pipelines graphiques et compute; les layouts, descriptor sets et push constants; les barrières, dispatchs, copies et résolutions; les swapchains, acquisitions, présentations, sémaphores/fences; les pools, queries et capacités; ainsi que le ray tracing, les structures d'accélération et les shader binding tables.

Le CMake Plume actuel compile `plume_vulkan.cpp` et ne contient aucun `plume_gles.cpp` à cette révision. Ajouter uniquement un enum GraphicsAPI dans RT64 ne produirait donc pas un backend fonctionnel et risquerait de casser la compilation.

Découpage de réalisation :
1. Inventorier les appels Plume réellement utilisés par RT64 sur le chemin AeroGauge.
2. Implémenter un backend GLES distinct avec ressources, commandes et swapchain.
3. Traduire les descriptor sets vers bindings GLES, et les push constants vers une stratégie UBO vérifiée.
4. Intégrer SPIRV-Cross et valider les shaders raster et compute réels.
5. Désactiver proprement ray tracing/AS/SBT et signaler les capacités indisponibles.
6. Brancher la sélection RT64 et la fenêtre SDL/EGL dans le même patch compilable.

Aucun stub ne sera présenté comme un backend opérationnel. Le prochain changement de code doit compiler dans le vrai checkout upstream et passer CI.

## G1.1 — Inventaire du chemin RT64 et critères MVP

Audit ciblé du commit RT64 `f0728a2520d5aa735886240de3fee75cc805f6d6` :

### Sélection du backend
- `src/common/rt64_user_configuration.h` définit actuellement D3D12, Vulkan, Metal et Automatic.
- `src/hle/rt64_application.cpp` résout le choix, crée `RenderInterface`, puis `RenderDevice`, et construit ensuite les workers et la swapchain.
- Sur Windows seulement, le chemin automatique peut retenter avec l'autre API.
- Un workaround de compatibilité peut forcer Vulkan après création du périphérique. Une API GLES explicite devra être exclue de ce fallback.
- Le backend Vulkan est créé avec `CreateVulkanInterface(appWindow->windowHandle)` dans la configuration SDL Vulkan actuelle. GLES devra disposer de son propre constructeur d'interface et d'un contexte SDL/EGL créé avant `createDevice()`.

### Besoins réels observés dans le code RT64
- RT64 utilise plusieurs workers Plume : listes DIRECT et COPY; les opérations compute sont orchestrées par les workers graphiques.
- Les descripteurs déclarent des constant buffers, structured buffers, formatted buffers, textures et read/write textures.
- Les shaders raster du chemin SPIR-V sont précompilés et optimisés par specialization constants avant `device->createShader(..., RenderShaderFormat::SPIRV)`.
- Les ensembles de descripteurs du framebuffer incluent des ressources de compute et des sorties read/write.
- Les structures de descripteurs contiennent aussi les ressources ray tracing (BVH, hit data, accumulations); elles sont conditionnelles à la configuration `raytracing`, ce qui doit être désactivé pour le profil GLES initial.

### Conséquence pour le MVP GLES
Le premier backend ne peut pas se limiter à dessiner les triangles raster. Il doit au minimum supporter les capacités de Plume réellement requises par RT64 : buffers uniformes/structurés, textures et images read/write, samplers, framebuffers, pipelines graphics et compute, dispatch/barrières, copies, synchronisation et swapchain. Les fonctionnalités ray tracing/AS/SBT doivent être signalées absentes et leur création/appel évités par RT64.

### Critères d'acceptation avant de brancher l'API
1. Un test Plume GLES autonome crée un contexte SDL/EGL et un RenderDevice GLES.
2. Les shaders raster SPIR-V sont convertis en ESSL 3.20; la conversion couvre les layouts et les bindings utilisés par RT64.
3. Un test compute réel valide les SSBO, images read/write et les barrières; le simple probe compute antérieur ne suffit pas.
4. Un test de swapchain dessine et présente plusieurs frames, gère resize/recréation de surface et vérifie les erreurs GL.
5. Les tests sont exécutés sur Android émulateur/CI, puis sur le Mali-G52 réel.
6. Seulement après ces gates, ajouter `GraphicsAPI::OpenGLES` et connecter la création de l'interface dans RT64.

**Décision de périmètre :** la voie GLES complète est une tâche de portage de RHI, pas un simple patch de sélection d'API. Le MVP doit désactiver explicitement les fonctions RT non supportées, mais conserver tout le chemin compute classique utilisé par RT64.


## Audit source RT64 — détails G1.1 vérifiés

Inspection directe du sous-module RT64 à la révision `f0728a2520d5aa735886240de3fee75cc805f6d6` :

- `src/common/rt64_user_configuration.h` définit `GraphicsAPI` avec D3D12, Vulkan, Metal et Automatic. La sérialisation JSON de cette énumération est déclarée dans le même fichier.
- `src/common/rt64_user_configuration.cpp` définit `isGraphicsAPISupported` et `resolveGraphicsAPI`. Sur Android/Linux, Automatic résout actuellement vers Vulkan.
- `src/hle/rt64_application.cpp` déclare les fonctions de création D3D12, Metal et Vulkan, puis fait un `switch` sur `chosenGraphicsAPI`. Une nouvelle valeur GLES doit avoir une vraie fonction de création; sinon l'édition ne doit pas être considérée comme intégrée.
- Le chemin de création d'interface est distinct de la création du device : `renderInterface->createDevice()`. Les deux doivent réussir avant que RT64 continue.
- `src/hle/rt64_application_window.cpp` contient encore un `static_assert(false && "Android unimplemented")` pour la création autonome de fenêtre Android. Le port fournit donc une fenêtre externe via `core.window`; la voie GLES devra créer/attacher le contexte SDL/EGL de manière cohérente avec cette fenêtre, et non supposer que le chemin autonome fonctionne.
- La fenêtre SDL n'ajoute actuellement `SDL_WINDOW_VULKAN` que lorsque `RT64_SDL_WINDOW_VULKAN` est défini. Une voie OpenGL devra demander `SDL_WINDOW_OPENGL` et créer le contexte sur le thread correct. Le simple retrait du flag Vulkan ne crée pas le contexte.

### Ordre de réalisation corrigé

1. Ajouter le choix GLES dans l'énumération et le JSON uniquement avec un chemin de création concret disponible; garder Automatic → Vulkan tant que GLES n'est pas validé.
2. Ajouter le symbole de création GLES et l'implémentation du contexte EGL/SDL; en cas d'échec, retourner une erreur explicite, sans fallback implicite.
3. Ajouter le mapping du choix dans le port AeroGauge et l'interface utilisateur/configuration.
4. Faire compiler RT64 + Plume avec GLES activé, puis vérifier que Vulkan reste compilable dans sa configuration existante.
5. Seulement après, commencer les tests RHI et shaders.

**Barrière de qualité :** aucune modification de l'énumération seule ne sera présentée comme un backend. Aucun APK ne doit être étiqueté GLES tant qu'une scène AeroGauge n'est pas réellement rendue par cette voie.


## G1.2 — Décision d'architecture Plume GLES (après lecture de l'interface)

La révision Plume réellement embarquée par RT64 est `51b1ad443b9f202c5cfc930ae25345d3f2ba7716`. Son CMake ne compile actuellement que `plume_vulkan.cpp` sur Android/Linux; il n'existe aucun fichier backend GLES dans cette révision.

L'interface abstraite `plume_render_interface.h` est beaucoup plus large qu'un simple renderer de triangles. Elle impose notamment :

- ressources : buffers mappables, vues formatées, textures et vues, samplers, pools;
- pipeline : shaders, layouts, pipelines graphiques et compute, descriptor sets;
- exécution : queues, command lists, fences, semaphores, barrières;
- affichage : framebuffer, swapchain, acquisition et présentation;
- opérations : dispatch compute, draw indexed/instanced, copies, resolves, queries/timestamps;
- ray tracing : pipeline, trace rays, structures d'accélération et shader binding table.

### Décision

Ne pas créer une classe GLES qui implémente ces méthodes par des fonctions vides ou des assertions. Cela ferait compiler une façade mais casserait le jeu dès que RT64 utiliserait une fonctionnalité non prise en charge.

Le premier backend sera un **sous-ensemble explicite GLES 3.2**, avec refus propre des capacités indisponibles. La voie initiale exclura ray tracing/AS/SBT et les opérations sans équivalent GLES. Les fonctionnalités effectivement demandées par RT64 seront recensées à partir des appels réels et validées une par une. Le compute GLES 3.1+ est disponible en principe, mais les formats image, atomics et barrières devront être validés sur le pilote Mali réel.

### Découpage de réalisation obligatoire

- G1.2a : construire un test C++ Plume indépendant, avec contexte EGL/GLES 3.2 Android, sans toucher au moteur.
- G1.2b : démontrer dans ce test buffers, textures, framebuffer, shaders GLSL ES, compute, synchronisation et présentation.
- G1.2c : coder les classes concrètes Plume GLES et les intégrer au CMake, avec tests de compilation Android.
- G1.2d : ajouter le choix GLES dans RT64, le contexte fenêtre Android et le chemin de création device/swapchain.
- G1.2e : construire AeroGauge complet, résoudre les incompatibilités shader et valider une scène.
- G1.3 : produire l'APK, vérifier son contenu et le publier comme artefact CI.

### Critères d'acceptation avant APK

L'APK n'est pas considéré comme prêt si seule l'application de test GLES démarre. Il doit contenir AeroGauge recompilé, démarrer le jeu, afficher une scène 3D, recevoir les commandes tactiles et ne pas tenter d'utiliser le backend Vulkan sur le profil GLES. Les tests multijoueur et cheats sont des étapes ultérieures; ils ne seront pas présentés comme fonctionnels sans validation dédiée.

### Blocage externe déjà identifié

Le workflow Android télécharge la ROM privée via le secret GitHub Actions `DROPBOX_ACCESS_TOKEN`. Un précédent run s'est arrêté avant compilation parce que ce secret n'était pas présent. Le secret doit exister dans les paramètres Actions du dépôt; il n'est jamais nécessaire de le coller dans une conversation.
