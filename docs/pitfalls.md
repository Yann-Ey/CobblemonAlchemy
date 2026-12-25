# Pièges connus

- **Cobblemon 1.8 en dev** : GraalVM en `localRuntime`, icu4j via `devServerExtra` pour le serveur (voir `build.gradle`).
- **Kotlin depuis Java** : passer tous les paramètres par défaut ; `subscribe(Priority.NORMAL, (Consumer<Event>) Classe::methode)`.
- **Espèces** : `getImplemented()` est faux pour Entei, Groudon, Heatran, Deoxys… (ajoutés par Complete Cobblemon Collection). `CreatedPokemon.species` les refuse.
- **Changer d'espèce** : `Evolution.applyTo` si l'évolution existe, sinon `setSpecies` + `initializeMoveset`.
- **GameTest** : deux tests qui touchent un état global ont des `batch` différents.
- Ne jamais recompiler pendant qu'un jeu de test tourne.

## Stade
- **Chunks gardés chargés** : sans ticket (`ArenaStructure.HOLD`), chaque bloc posé loin des joueurs recharge son chunk et fige le serveur.
- **Pose chunk par chunk** (`ArenaFile.order`) : couche par couche, la première fait de l'ombre sur tout le terrain et l'image se fige chez les joueurs proches.
- **Toit** : le stade est au-dessus du point de départ du monde. `ArenaZone` redescend sur le terrain un joueur sans lit qui réapparaît.

## Coupures et morts (essais du 25/12)

- Le mod enregistre sa partie toutes les 10 s, Minecraft le monde et les joueurs toutes les 5 min. Le monde est donc enregistré au lancement (`SavedGame.saveWorld`), sinon une coupure au début rend la partie sans le kit.
- Une mort coupe un combat Cobblemon : pas de dégâts pendant la finale (`ALLOW_DAMAGE`), sauf `/kill` et le vide.
- Le stade est sombre par endroits : `ArenaZone.noSpawn` y bloque les apparitions de Minecraft (mixin) et de Cobblemon.
- Un joueur mort à l'appel du combat final réapparaît avant (`GameManager.reviveAll`), sinon le combat démarre par-dessus son écran de mort.

## Enregistrement toutes les 30 s (2026-12-25)
- Minecraft n'enregistre joueurs et progression que toutes les 5 min, mais les blocs et coffres en continu. `PlayerSaves` enregistre donc joueurs et données du monde (`SavedData`) toutes les 30 s, comme Cobblemon ses équipes.
- Ne pas appeler `saveEverything` à la place : il réécrit aussi les entités et les chunks, d'où des à-coups.
- En solo, l'inventaire de l'hôte est relu dans `level.dat`, pas dans `playerdata` : `PlayerList.saveAll()` seul ne suffit pas.
- Restent à 5 min : les objets posés au sol et les autres entités. Mettre le jeu en pause en solo enregistre tout.
