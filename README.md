# AeroGauge Android — build personnalisé

Ce dépôt prépare une compilation Android ARM64 du projet open source [AeroGauge: Recompiled](https://github.com/alondero/aerogauge-recomp).

## État

- Cible : Android ARM64 / Vulkan.
- APK prévu : debug, non signé pour publication.
- ROM : jamais stockée dans ce dépôt et jamais ajoutée à l'APK.
- Compilation : GitHub Actions, déclenchée manuellement.
- Compatibilité Infinix Hot 60i / Mali-G52 : **non confirmée**. Le pilote Vulkan doit satisfaire les exigences RT64; Vulkan 1.3 seul ne suffit pas.

## Préparer la ROM en privé

La compilation du code recompilé exige le dump USA exact de 8 Mio pendant la génération. Ne l'envoie pas dans ce dépôt public.

1. Crée un dépôt GitHub **privé** séparé pour ton propre dump et ajoute-y le fichier `AeroGauge (USA).z64` à la racine.
2. Crée un token GitHub à accès limité à ce seul dépôt privé, avec la permission **Contents: Read-only**. Ne colle jamais le token dans une conversation.
3. Dans **Settings → Secrets and variables → Actions → New repository secret**, ajoute :
   - `ROM_REPO` : `ton-compte/nom-du-depot-prive`
   - `ROM_PATH` : `AeroGauge (USA).z64`
   - `ROM_TOKEN` : le token à lecture seule

Le workflow télécharge la ROM temporairement sur le runner GitHub, vérifie qu'elle fait exactement 8 388 608 octets, lance la compilation puis supprime le fichier. Il ne la commit pas et le script de packaging vérifie qu'aucune ROM n'est incluse dans l'APK.

## Lancer

Ouvre **Actions → Build Android APK → Run workflow**. En cas de succès, récupère l'APK dans l'artifact `aerogauge-android-arm64-debug`.

## Limites importantes

Le projet amont utilise RT64/Vulkan. Le pilote Mali du Hot 60i n'a pas encore été validé avec les fonctionnalités Vulkan requises. Une compilation réussie ne garantit donc ni le lancement ni de bonnes performances sur ce téléphone. Turnip est destiné aux GPU Qualcomm Adreno, pas à Mali.

Les contrôles tactiles, les options graphiques et le multijoueur local en écran partagé proviennent du projet amont. Le multijoueur en ligne n'est pas pris en charge.
