# Résultat du test réel — Infinix Hot 60i

Date du test : 2026-12-09  
Appareil : Infinix Hot 60i  
GPU : ARM Mali-G52 MC2  
Vendor : ARM  
API graphique annoncée : OpenGL ES 3.2  
Version du pilote rapportée par Android : `v1.r49p1-03bet0.19498e0ae1d5dac223383c39a2e58f04.none`

## Résultats observés sur l'appareil

La capture fournie par l'utilisateur montre explicitement :

| Vérification | Résultat |
|---|---|
| GLSL graphics | PASS |
| Offscreen color + depth framebuffer | PASS |
| Compute shader + dispatch | PASS |
| Triangle de test à l'écran | Visible |

Il s'agit d'une validation physique sur le GPU cible, et non d'une simple compilation CI. Le pilote accepte donc les opérations GLES 3.2 exercées par le probe.

## Ce que ce résultat prouve

- Le contexte OpenGL ES 3.2 fonctionne sur le Hot 60i.
- Le pilote compile et lie les shaders graphiques GLSL ES testés.
- Le pilote crée le framebuffer hors écran RGBA8 + depth24 utilisé par le test.
- Le pilote compile et exécute le petit compute shader de test.

## Ce que ce résultat ne prouve pas

- Il ne prouve pas que les shaders SPIR-V/HLSL de RT64 peuvent être traduits correctement en GLSL ES.
- Il ne valide pas les bindings/descripteurs, push constants, storage images/buffers, synchronisations ou copies complexes nécessaires à Plume.
- Il ne valide pas la gestion de surface EGL/SDL pendant pause, reprise, redimensionnement ou perte de contexte.
- Il ne prouve pas qu'un workload RT64 AeroGauge peut être rendu.
- Il ne donne aucune mesure de FPS ni de consommation thermique.

## Décision technique

Le test confirme que la piste GLES 3.2 est techniquement exploitable sur le téléphone au niveau du pilote. Il est donc pertinent de poursuivre vers un prototype backend Plume GLES, tout en gardant Vulkan intact.

La prochaine étape n'est pas de recompiler l'APK du jeu. Il faut d'abord ajouter un backend séparé et progressif à Plume, puis vérifier les objets RHI un par un : contexte/surface, buffers, textures, samplers, shaders, pipeline, framebuffer, commandes, compute et présentation.

**Statut AeroGauge :** aucun backend GLES RT64/Plume n'est encore implémenté; aucun APK jouable compatible Mali n'est revendiqué.
