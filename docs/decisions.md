# Décisions

## Choisies par Yann
- 22/12/2026 : on combine des **éléments** (façon Infinite Craft), pas deux blocs.
- 22/12/2026 : l'atelier est une table d'alchimiste en textures 16x16, avec des clins d'œil Pokémon (dessinée par `tools/art/workshop_table.py`).
- 22/12/2026 : affichage en jeu sans panneau ni barre en haut : l'heure, puis la tête de chaque joueur et ses éléments. Une touche (H) le cache.
- 22/12/2026 : ombre derrière chaque Pokémon de l'atelier.
- 22/12/2026 : bois calme partout (Yann : « planches trop détaillées ») : lames de 16 pixels, presque unies, sans clous.
- 22/12/2026 : menu en stand de fête foraine, repris du code commun de CobblemonShinyRace (`FairGui`, `FairButton`, `SetupScreen`).

## Choix par défaut de Claude (modifiables)
- 5 éléments de départ, 60 min, 5 niveaux d'expérience offerts, pas de starter.
- Coût d'un Pokémon : 1 niveau (commun), 3 (rare), 8 (légendaire). Les combinaisons d'éléments sont gratuites.
- Le Pokémon fabriqué est réservé 60 s à son créateur, puis volable.
- Chaque Ball du créateur réussit au moins à 100 % (commun), 75 % (rare) ou 30 % (légendaire) : à l'essai, 5 Balls de suite rataient un Magmar déjà payé 3 niveaux. Un voleur garde les chances de Cobblemon.
- Les huit badges de Kanto du rebord s'allument avec les éléments découverts.
- Paire sans recette : « Ça ne donne rien ». Les paires déjà essayées sont grisées.

## Pas encore fait
Annulation des espèces en double, indices, cadenas, choix des 6 en 60 s, arbre de fin, légendaires de l'add-on Complete Cobblemon Collection, grand livre (150 éléments, 500 Pokémon).
