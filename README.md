# ItemCustomizer

Plugin Paper pour créer des items personnalisés en jeu, par menus : objets RP, récompenses d'événement, items à pouvoirs.
Il édite aussi les recettes de [TheBrewingProject](https://github.com/BreweryTeam/TheBrewingProject) s'il est installé.

## Ce qu'il fait

- **Éditeur en menus** : nom et description en couleur (MiniMessage ou `&c`), rareté, apparence, têtes, potions,
  enchantements, attributs.
- **Pouvoirs** : actions au clic (messages, effets, commandes...), effets passifs, protections, recharge et nombre
  d'utilisations.
- **Bibliothèque** : items enregistrés, à prendre ou à donner ; `{joueur}`, `{date}`, `{numero}` et `{max}` sont remplacés
  au moment du don. Éditions limitées et certificats d'authenticité.
- **Brassage** (TheBrewingProject) : créer et modifier les recettes en jeu, les garder « en test » pour l'équipe avant de
  les ouvrir aux joueurs, utiliser les items de la bibliothèque comme ingrédients.
- **Indices de recettes** (BreweryRecipes) : papiers et livre à donner aux joueurs.

## Installation

| | Version |
|---|---|
| Paper | 26.2 |
| Java | 25 |
| TheBrewingProject (facultatif) | 3.3.3 |
| BreweryRecipes (facultatif, avec TheBrewingProject) | 2.1.0 |

Mettre le jar dans `plugins/` et redémarrer le serveur. Au démarrage, un cadre dans la console indique ce qui est chargé.

La commande est `/itemcustomizer`, avec les raccourcis `/ic` et `/icustom`. Si un autre plugin a déjà pris `/ic` (CMI par
exemple), utiliser `/icustom` : la console, les menus et les messages donnent le bon nom.

## Permissions

Chaque niveau comprend le précédent.

| Permission | Par défaut | Permet |
|---|---|---|
| `itemcustomizer.utiliser` | tous | profiter des pouvoirs des items reçus |
| `itemcustomizer.animateur` | op | ouvrir la bibliothèque, prendre et donner ses items, sauf ceux qui lancent des commandes |
| `itemcustomizer.staff` | op | créer et modifier les items, éditions limitées, recettes, commandes dans les items |
| `itemcustomizer.admin` | op | supprimer de la bibliothèque, `reload` |

> **Attention** : `itemcustomizer.staff` équivaut à un accès à la console, puisqu'il permet de créer un item qui lance
> n'importe quelle commande. À réserver aux personnes de confiance.

## Commandes

| Commande | Rôle | Permission |
|---|---|---|
| `/ic` | éditeur de l'item en main ; bibliothèque pour un animateur | animateur |
| `/ic biblio`, `/ic liste` | bibliothèque en menu, liste des identifiants | animateur |
| `/ic prendre <id> [quantité]` | prendre un item | animateur |
| `/ic donner <joueur\|@a> <id> [quantité]` | donner un item, aussi depuis la console | animateur |
| `/ic info` | authenticité et protections de l'item en main | animateur |
| `/ic creer`, `/ic nom`, `/ic lore` | créer un item, changer son nom ou sa description | staff |
| `/ic sauver <id> [remplacer]` | enregistrer l'item en main | staff |
| `/ic edition <id> <nombre\|illimitee>` | édition limitée | staff |
| `/ic recettes` | recettes de TheBrewingProject | staff |
| `/ic supprimer <id>` | retirer de la bibliothèque | admin |
| `/ic reload` | recharger les fichiers | admin |

## Fichiers (`plugins/ItemCustomizer/`)

| Fichier | Contenu |
|---|---|
| `config.yml` | réglages, commentés dans le fichier |
| `creation.yml` | items proposés par « Créer un objet » |
| `raretes.yml` | paliers de rareté |
| `bibliotheque.yml` | items enregistrés |
| `recettes-en-test.yml` | recettes réservées à l'équipe |
| `cle-actions.key` | **clé secrète** qui signe les pouvoirs et les certificats |

`cle-actions.key` ne doit jamais être partagée ni publiée : avec elle, on peut fabriquer un item qui lance des commandes en
console. Si elle est perdue, les pouvoirs des items existants ne fonctionnent plus. La sauvegarder avec `bibliotheque.yml`.

## Compiler

Il faut un JDK 25.

```
./gradlew build
```

Le jar sort dans `build/libs/`. Sous Windows : `gradlew.bat build`.

## Licence

[MIT](LICENSE) : réutilisation et modification libres, en gardant le nom de l'auteur.

`src/test/resources/brewing/recipes.yml` vient de TheBrewingProject (MIT aussi), sa licence est à côté.
