# AeroGauge Android — build personnalisé

Ce dépôt prépare une compilation Android ARM64 du projet open source [AeroGauge: Recompiled](https://github.com/alondero/aerogauge-recomp).

## État

- Cible actuelle : Android ARM64. La branche `mali-gles-probe-integrated` étudie une voie OpenGL ES 3.2 pour le Mali-G52; aucun backend GLES n'est encore implémenté.
- APK prévu : debug, non signé pour publication.
- ROM : téléchargée temporairement depuis Dropbox; jamais stockée dans ce dépôt et jamais ajoutée à l'APK.
- Compilation : GitHub Actions, déclenchée manuellement. La branche de développement épingle le commit upstream `2072f94169544d02ffc2e2e1b249fbdfe302d63e` pendant le travail GLES.
- Patches RT64/Plume locaux : `patches/rt64/series.txt`; le workflow les applique après la série de patches Android upstream, avec `git apply --check` avant chaque application.
- Infinix Hot 60i / Mali-G52 : le probe OpenGL ES 3.2 a réussi sur le téléphone (graphics, framebuffer, compute). Cela ne valide pas encore RT64/Plume. Le backend GLES n'est pas implémenté et aucun APK du jeu compatible Mali n'est disponible. Voir `docs/MALI_GLES_HOT60I_DEVICE_RESULT.md` et `docs/GLES_BACKEND_GATE1_DESIGN.md`.

## Préparer Dropbox

La compilation exige ton propre dump USA de 8 Mio pendant la génération. Le workflow le récupère depuis la racine de ton Dropbox avec l'API Dropbox.

1. Dans la [Dropbox App Console](https://www.dropbox.com/developers/apps), crée une application **Scoped access** avec l'accès **Full Dropbox** (le fichier se trouve à la racine).
2. Dans l'onglet **Permissions**, active uniquement `files.content.read`, puis sauvegarde.
3. Dans l'onglet **Settings**, section **OAuth 2**, génère un access token.
4. Dans ce dépôt GitHub, ouvre **Settings → Secrets and variables → Actions → New repository secret**.
5. Ajoute un secret nommé `DROPBOX_ACCESS_TOKEN` et colle-y le token généré.

Ne colle jamais ce token dans une conversation et ne le commit pas dans un fichier. Le token généré depuis la console est temporaire : génère-en un nouveau si celui enregistré expire avant le lancement du workflow. Le scope `files.content.read` autorise la lecture du contenu, pas l'envoi ou la modification de fichiers.

Le workflow télécharge `/AeroGauge (USA).n64` depuis Dropbox, le place temporairement sous le nom attendu `AeroGauge (USA).z64` sur le runner GitHub, vérifie qu'il fait exactement 8 388 608 octets, lance la compilation puis supprime le fichier. Il ne le commit pas et vérifie qu'aucune ROM n'est incluse dans l'APK.

## Lancer

Ouvre **Actions → Build Android APK → Run workflow**. En cas de succès, récupère l'APK dans l'artifact `aerogauge-android-arm64-debug`.

## Limites importantes

Le projet amont utilise actuellement RT64 avec un chemin de rendu Vulkan sur Android. Le probe OpenGL ES 3.2 passe sur le Hot 60i, mais cela ne valide pas les fonctionnalités Vulkan ni un backend RT64 GLES. Une compilation réussie ne garantit donc ni le lancement ni de bonnes performances sur ce téléphone. La piste GLES exige un véritable backend dans Plume et une sélection d'API dans RT64; changer un drapeau CMake ne suffit pas.

Les contrôles tactiles, les options graphiques et le multijoueur local en écran partagé proviennent du projet amont. Le multijoueur en ligne n'est pas pris en charge.

## GLES 3.2 device probe (not the game)

The branch also contains a standalone Android test app under `gles-probe/`. The JNI capability scan now reports actual device limits for textures, UBO/SSBO, compute dispatch, image units, timer-query/debug/ASTC extensions and GL errors. Its workflow builds an APK that checks the phone's reported GLES version, compiles and links GLSL ES 3.20 graphics and compute shaders, dispatches a compute workload, creates an offscreen RGBA8 + depth24 framebuffer, and draws a triangle. This validates only Android GLES driver features and basic shader/render-target/compute paths; it is **not** AeroGauge, does not use RT64, and does not prove that a future RT64 GLES backend will work. The APK is published by the **Build Android GLES 3.2 Probe** workflow as the `aerogauge-gles32-probe` artifact. The physical Hot 60i probe passed all three checks (graphics GLSL, offscreen color+depth framebuffer, compute shader dispatch). See `docs/MALI_GLES_HOT60I_DEVICE_RESULT.md`. This confirms the GLES driver smoke test only; RT64/Plume compatibility is still unproven.
