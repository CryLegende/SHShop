<div align="center">

<img src="assets/logo.png" alt="SkyHand" width="140">

# SHShop

*Boutique du serveur : menus d'achat et de vente, /vendre, menu de dépôt, bâtons de vente, rachat des ventes, cours du marché et évènements de prix.*

<img src="https://img.shields.io/badge/Paper-26.4-f2a900?style=for-the-badge" alt="Paper 26.4"> <img src="https://img.shields.io/badge/Java-25-e76f00?style=for-the-badge" alt="Java 25"> <img src="https://img.shields.io/badge/SkyHand-Opale-3aa655?style=for-the-badge" alt="SkyHand Opale">

</div>

---

## Présentation

La boutique du serveur. Les joueurs achètent et vendent par les menus de `/shop` (une catégorie par fichier), vendent leur inventaire en une commande (`/vendre tout`, `/vendre pages`, `/vendre main`), déposent leurs objets dans le menu de `/vendre` pour voir leur prix avant de vendre, vendent le contenu d'un coffre d'un clic avec un bâton de vente, et rachètent leurs ventes récentes avec `/rachat`. Le staff règle tout dans les fichiers : catégories, prix, menus, textes, sons, évènements de prix, cours du marché, barème et bâtons.

Utilisé sur : **Opale**.

## Prix

Un seul calcul sert aux menus, à `/vendre` et aux autres plugins :

```
prix d'une unité = prix de base × modificateur de permission × évènements actifs × cours du marché
```

- **Modificateurs de permission** (`modificateurs` de `config.yml`) : un pourcentage sur l'achat et la vente par nœud ; le meilleur de chaque sens s'applique.
- **Évènements de prix** (`evenements.yml`) : un pourcentage sur des catégories, articles, matériaux ou tags d'objets, pendant leurs dates, qui peuvent revenir tous les N jours aux mêmes heures (`repetition`, par exemple un week-end sur quatre), ou quand le staff (ou un autre plugin, par commande) les lance avec `/shshop evenement start <id> [durée]`. Des commandes partent de la console quand un évènement commence et quand il finit (`commandes-debut`, `commandes-fin`, par exemple une annonce). Un évènement peut limiter le bonus de chaque joueur (`plafond`) et ne pas compter sur certains canaux (`sans-bonus`, par exemple la vente automatique des coffres). Les articles touchés le montrent dans leur description, le menu principal a un bouton pendant l'évènement, `/shshop evenement list` donne l'état et la prochaine date de chacun, `/shshop evenement bilan <id>` ce que les joueurs ont touché. Un évènement dont une date est illisible ne se lance plus qu'à la main.
- **Cours du marché** (`marche` de `config.yml`) : un indice par article, borné à ±10 % par défaut, recalculé chaque heure à partir du nombre de joueurs différents qui ont vendu l'article chaque jour (moyenne des 7 derniers jours contre celle des 30 derniers). Plus de vendeurs que d'habitude : le prix baisse ; moins : il monte. Un très gros vendeur ne pèse pas plus qu'un autre joueur. Chaque recalcul ne fait qu'une partie du chemin : le cours ne saute jamais.
- **Barème des ventes** (`bareme` de `config.yml`, coupé par défaut) : tranches sur le montant vendu par un joueur dans la journée, tous canaux, chacune avec son taux. Quand il s'applique, le joueur le voit dans le menu de dépôt et dans le message de vente.
- Un article ne se vend jamais plus cher qu'il ne s'achète au même joueur (`vente.jamais-au-dessus-de-l-achat`).

Un objet de l'inventaire se vend s'il correspond à un article : même objet et rien de plus par défaut (un objet renommé, enchanté, usé ou marqué par un plugin ne se vend pas), ou même matériau seulement pour un article `comparer: materiau`.

## Ventes et achats

- Clic gauche sur un article : menu d'achat ; clic droit : menu de vente ; shift + clic droit : tout vendre de cet article.
- Menus de quantité : 1, -10, -1, +1, +10, une pile, **Quantité précise** (le joueur écrit 500, 1k, 2,5k… dans un dialogue du jeu, ou dans le chat pour un client trop ancien), **Remplir l'inventaire**, **Acheter plus** (achat par piles, avec la raison quand une quantité est trop chère ou ne tient pas).
- Achat : l'argent puis la place (inventaire porté et, avec SHInventoryPages, les autres pages) sont vérifiés avant de prélever ; ce qui ne tient pas est posé sur le joueur.
- `/vendre tout` lit l'inventaire en un passage, regroupe par article et paie une seule fois ; les objets sont retirés avant le paiement et remis si l'économie le refuse.
- Menu de dépôt (`/vendre` seul) : les vrais objets sont gardés à part, le menu n'affiche que des copies marquées avec leur prix ; fermer le menu vend, un menu fermé autrement (mort, déconnexion, arrêt) rend tout. Tant qu'il est ouvert, ce qui ne se vend pas est voilé de blanc dans l'inventaire du joueur (`menu.yml`, `depot.voiler-invendable`) ; ailleurs, un objet de `menu.yml` se voile avec `voile: true`.
- Rachat (`/rachat`) : les ventes de la dernière heure, regroupées par objet identique, rachetables au prix touché.
- Recherche : un bouton du menu principal demande le nom d'un objet (français, anglais ou identifiant, fautes de frappe comprises) et montre les articles de toutes les catégories qui lui ressemblent.

## Bâtons de vente

Un clic droit avec un bâton sur un conteneur vend tout ce qui s'y vend, au prix du joueur fois le multiplicateur du bâton ; le barème s'applique ensuite comme pour `/vendre`. Chaque vente qui rapporte quelque chose use le bâton d'une utilisation (aucune en créatif) ; à 0, il casse.

- **Bâtons** (`batons.yml`) : id, multiplicateur, utilisations, matériau, nom, description (`{utilisations}`, `{maximum}`, `{multiplicateur}`), éclat, modèle d'un pack de ressources. Un bâton dont `batons.yml` change l'apparence est refait à l'identique dans les inventaires et coffres (mêmes utilisations), au prochain passage : connexion, ouverture d'un conteneur, toutes les 30 s pour les joueurs en ligne. Un bâton d'un format plus ancien encore en circulation (id et utilisations à la racine de ses données) devient le bâton actuel de la même façon, ou dès qu'il sert.
- **Conteneurs** : ceux de la liste `conteneurs` (coffre, coffre piégé, tonneau, boîte de Shulker ; un grand coffre en entier), et ceux d'autres plugins qui enregistrent le service `ConteneurVente` (coffres à pages, réserves de shops).
- **Confirmation** (`confirmation`) : le premier clic sur un conteneur montre le prix de son contenu (le conteneur s'ouvre comme d'habitude), un second clic sur le même dans le délai le vend.
- **Protections** (`protections`) : le clic est rejoué aux seuls écouteurs des plugins listés (îles, régions) ; s'ils refusent le bloc au joueur, il ne vend rien.
- **Réunion** (`reunir` de `batons.yml`) : dans son inventaire, un joueur pose un bâton sur un autre du même multiplicateur et ils n'en font plus qu'un, utilisations additionnées ; celui qui reçoit garde son nom. Un double clic réunit d'un coup tous ceux du même nom. `{maximum}` monte avec les utilisations, et chaque réunion a sa ligne dans les fichiers du staff.
- **En 3D** (`affichage-3d` de `batons.yml`) : avec `SH3DItems`, un bâton se voit dans la main de son porteur comme un cochon tirelire assis au bout de l'outil, sans pack de ressources. Son aspect suit le multiplicateur, ses fêlures ce qui lui reste ; il réagit au prix montré, à la vente et à la casse. La boutique dit seulement quel modèle et quand (`LienObjets3D`).
- **Une vente** : les piles qui se vendent sont retirées du conteneur pendant sa lecture, sous son verrou, puis la boutique paie en une fois ce qui a été retiré. Paiement refusé : la vente est annulée et les piles reviennent dans le conteneur. Un bâton posé dans le conteneur ne se vend jamais.
- **Suivi** : chaque vente est notée dans le journal de la boutique (canal `baton`) et en une ligne dans les fichiers du staff (SHLogs, fichier `batons`). `/shshop stats` donne le coût médian d'une vente au bâton.

## Données

Base MariaDB (`base-de-donnees` de `config.yml`), écrite par un seul fil, en lots, jamais depuis un fil de jeu :

- `shshop_jours` : par jour, joueur, article et canal, quantités et montants vendus (touchés et bruts) et achetés : barème, cours du marché, statistiques ; gardés 90 jours.
- `shshop_transactions` : le détail de chaque transaction faite dans la boutique ; gardé 30 jours.
- `shshop_amorce` : vendeurs par jour et par matériau d'avant la boutique, encore lus par le cours du marché.

Sans base joignable, la boutique marche quand même : les écritures attendent en mémoire. Compteur de ventes, classement, rachats, cours du marché, évènements lancés à la main et bonus touchés pendant un évènement sont dans `donnees/` ; un fichier illisible y est gardé de côté, jamais écrasé.

Au chargement, la console dit une option inconnue, un nombre écrit en texte, un objet, une catégorie ou un article qui n'existe pas. `/shshop reload` avec un fichier mal écrit garde l'ancienne configuration et donne la ligne à corriger. Au démarrage, la boutique ouvre quand même : textes et menus illisibles sont remplacés par ceux livrés, évènements et bâtons illisibles attendent la correction.

## API

`org.Cry_Legende.sHShop.api.SHShopAPI`, par le ServicesManager ou `SHShopAPI.get()`, sûre depuis n'importe quel fil :

- `prixVente(joueur, objet)` / `prixAchat(joueur, objet)` : prix d'une unité pour ce joueur, `-1` si l'objet ne se vend ou ne s'achète pas. Joueur absent : sans modificateur ni contrôle des permissions d'article et de catégorie.
- `declarerVente(joueur, objet, quantité, montantBrut, canal)` : une vente payée par un autre plugin (vente automatique des coffres) ; applique le barème, compte la vente et renvoie le montant à verser (`montantBrut` tel quel quand le barème est coupé). Le nom noté au journal vient du joueur en ligne ou du cache des profils du serveur, jamais de son fichier de joueur (« ? » pour un joueur inconnu du cache).
- `annulerVente(joueur, objet, quantité, montantBrut, montantVersé, canal)` : retire une vente déclarée que l'appelant n'a pas pu payer.
- `estUnBaton(objet)` : l'objet est un bâton de vente (format actuel ou plus ancien).
- `ConteneurVente` : un plugin ajoute ses conteneurs aux bâtons de vente en enregistrant ce service (`ServicesManager`) ; la boutique lui demande les piles qui se vendent, qu'il retire sous son verrou, et ce qu'il faut remettre si le paiement échoue.
- Évènements Bukkit `SHShopVenteEvent` et `SHShopAchatEvent` après chaque transaction de la boutique et chaque vente au bâton.

Placeholders : `%shshop_prix_vente_<MATERIAU>%`, `%shshop_prix_achat_<MATERIAU>%`, `%shshop_cours_<MATERIAU>%`, `%shshop_ventes%` (nombre de ventes du joueur : une vente = une opération payée, un clic, un `/vendre`, tout un `/vendre pages`, quel que soit le nombre d'objets différents), `%shshop_ventes_montant%` (SHCoins touchés en vendant depuis le début, sur les canaux de `compteur-montant.canaux` : menu, vendre, dépôt et bâton par défaut, jamais la vente automatique des coffres), `%shshop_ventes_jour%`, `%shshop_evenement%`, `%shshop_evenement_<quoi>%` (description, resume, effet, court, fin, reste, fin_minutes, bonus, plafond, plafond_reste), `%shshop_top_<n>%`, `%shshop_top_<n>_nom%`, `%shshop_top_<n>_quantite%`, `%shshop_top_<n>_montant%` (aussi dans les menus de la boutique sans PlaceholderAPI).

## Dépendances

- Obligatoire : `Vault` (et une économie)
- Optionnelles : `PlaceholderAPI`, `SHInventoryPages` (place dans les autres pages, `/vendre pages`), `ViaVersion` (version du client pour les dialogues), `SHLogs` (une ligne par vente au bâton dans les fichiers du staff), `SH3DItems` (les bâtons en 3D dans la main)
- MariaDB pour les totaux, le journal et le cours du marché

## Commandes

| Commande | Alias | Description | Permission |
|---|---|---|---|
| `/shop [catégorie] [page]` | `/boutique`, `/shops` | Menu principal, ou une catégorie. | `shshop.use` |
| `/vendre` | `/sell`, `/ssell` | Menu de dépôt : les objets déposés montrent leur prix, fermer le menu vend. | `shshop.vendre` |
| `/vendre tout` | `all`, `a` | Vend tout ce qui se vend dans l'inventaire porté. | `shshop.vendre.tout` |
| `/vendre pages` | `allpages` | Vend l'inventaire porté puis chacune des autres pages d'inventaire. | `shshop.vendre.pages` |
| `/vendre main [quantité]` | `hand`, `h` | Vend l'objet en main (toute la pile, ou la quantité donnée). | `shshop.vendre.main` |
| `/vendre maintout` | `handall`, `ha` | Vend tous les objets du même article que celui en main. | `shshop.vendre.maintout` |
| `/rachat [joueur]` | `/buyback` | Rachète vos ventes récentes ; avec un joueur, consulte les siennes. | `shshop.rachat`, `shshop.admin.rachat` |
| `/shshop reload` | | Relit tous les fichiers ; un fichier illisible ne change rien et le message le nomme. | `shshop.admin.reload` |
| `/shshop journal <joueur> [jours]` | | Dernières transactions d'un joueur. | `shshop.admin.journal` |
| `/shshop stats [jours]` | | Ventes et achats par canal, articles les plus vendus, coût d'un `/vendre tout` (médiane des derniers, part du paiement), d'une vente au bâton et d'un prix. | `shshop.admin.stats` |
| `/shshop marche [article]` | | Cours du marché : les plus forts écarts, ou le détail d'un article. | `shshop.admin.marche` |
| `/shshop prix <matériau\|main>` | | Prix d'un objet et le détail du calcul. | `shshop.admin.prix` |
| `/shshop evenement list\|start <id> [durée]\|stop <id>\|bilan <id>` | | Évènements de prix : état, lancement et arrêt à la main, bonus touché pendant celui en cours. | `shshop.admin.evenement` |
| `/shshop top` | | Classement des objets les plus vendus, valeurs exactes. | `shshop.admin.top` |
| `/shshop baton give <joueur> <bâton> [quantité] [utilisations]` | `donner` | Donne des bâtons de vente à un joueur connecté (sans message pour lui), comme un `/give`. | `shshop.admin.baton` |
| `/shshop baton list` | `liste` | Les bâtons de `batons.yml` et les plugins qui ajoutent leurs conteneurs. | `shshop.admin.baton` |

`/shshop` marche aussi depuis la console. Sans argument, il rappelle les sous-commandes que l'on a le droit d'utiliser.

## Permissions

| Permission | Description | Par défaut |
|---|---|---|
| `shshop.use` | Ouvrir la boutique. | `true` |
| `shshop.vendre` | Menu de dépôt. | `true` |
| `shshop.vendre.tout` | `/vendre tout`. | `true` |
| `shshop.vendre.pages` | `/vendre pages`. | `true` |
| `shshop.vendre.main` | `/vendre main`. | `op` |
| `shshop.vendre.maintout` | `/vendre maintout`. | `op` |
| `shshop.acheter.piles` | Bouton « Acheter plus » des menus d'achat. | `true` |
| `shshop.rachat` | `/rachat`. | `true` |
| `shshop.baton` | Vendre un conteneur avec un bâton de vente. | `true` |
| `shshop.admin` | Toute l'administration (parent des permissions suivantes). | `op` |
| `shshop.admin.reload` | `/shshop reload`. | `op` |
| `shshop.admin.journal` | `/shshop journal`. | `op` |
| `shshop.admin.stats` | `/shshop stats`. | `op` |
| `shshop.admin.marche` | `/shshop marche`. | `op` |
| `shshop.admin.prix` | `/shshop prix`. | `op` |
| `shshop.admin.evenement` | `/shshop evenement`. | `op` |
| `shshop.admin.top` | `/shshop top`. | `op` |
| `shshop.admin.rachat` | Consulter le rachat d'un autre joueur. | `op` |
| `shshop.admin.baton` | `/shshop baton`. | `op` |

## Configuration

Fichiers par défaut, avec des valeurs d'exemple. Cliquez sur un fichier pour l'ouvrir :

<pre>
plugins/SHShop/
├── <a href="src/main/resources/config.yml">config.yml</a>        réglages (en-tête : commandes, permissions, placeholders, API)
├── <a href="src/main/resources/messages.yml">messages.yml</a>      textes du chat
├── <a href="src/main/resources/menu.yml">menu.yml</a>          menu principal, boutons communs, quantité, piles, dépôt, rachat, recherche
├── <a href="src/main/resources/evenements.yml">evenements.yml</a>    évènements de prix
├── <a href="src/main/resources/batons.yml">batons.yml</a>        bâtons de vente (réglages et liste)
├── categories/       une catégorie par fichier (/shop &lt;id&gt;)
│   ├── <a href="src/main/resources/categories/blocs.yml">blocs.yml</a>     format complet en tête du fichier
│   └── <a href="src/main/resources/categories/agriculture.yml">agriculture.yml</a>
├── donnees/          écrit par le plugin
└── assets/           noms des objets, refaits à chaque version du jeu
</pre>

## Compilation

Java 25 et Maven :

```bash
mvn clean package
```

SHInventoryPages, SHLogs et SH3DItems doivent être installés dans le dépôt Maven local (`mvn install` dans chacun). Le pom parent et les classes communes viennent de [SHSocle](https://github.com/CryLegende/SHSocle) : `mvn install` dans son dossier avant la première compilation.

Le jar est généré dans `target/`.

---

<div align="center">

<sub>Développé par <b>Cry_Legende</b> pour le serveur <b>SkyHand</b> · Tous droits réservés</sub>

</div>
