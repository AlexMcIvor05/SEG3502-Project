# SentierCairn – CAR-HMS

Livrable 3. Le démarrage Docker, l’affichage Angular et la connexion ont été observés sur le poste de développement avant la révision des libellés. Les contrats du livrable 2 sont conservés.

## Démarrage
Installer Docker Desktop, puis depuis la racine :

```sh
docker compose up --build
```

Ouvrir http://localhost:8080 et la boîte de courriels de test http://localhost:8025. Les données SQLite persistent dans le volume `data`.

## Comptes de démonstration
| Rôle | Courriel | Mot de passe |
|---|---|---|
| Administrateur | admin@example.org | Cairn-demo-2026 |
| Organisateur | organizer@example.org | Cairn-demo-2026 |
| Randonneur | hiker@example.org | Cairn-demo-2026 |

Code d’invitation à usage unique : `cairn-demo`. Ces comptes sont réservés au test local.

## Contrats
Exécuter les tests sans installer Java ni Gradle sur le poste (Docker doit être démarré) :

```sh
docker compose run --build --rm tests
```

`./gradlew test` (Windows : `gradlew.bat test`). Java 17 et Internet sont nécessaires au premier téléchargement. Dernière validation : 30 tests réussis (25 scénarios Cucumber, 2 tests unitaires et 3 tests HTTP). Voir [la recette finale](docs/validation-finale.md).

## Démonstration
Créer une randonnée sur le sentier `pioneers`, avec une date de début future et une date limite future située au maximum deux semaines avant le début. Les dates sont au format `2026-12-03T14:00:00` (adapter à la date réelle). Se connecter ensuite comme randonneur et s’inscrire. L’identifiant d’inscription est affiché dans le résultat.

L’administrateur peut lancer manuellement les actions Fermer les randonnées échues et Envoyer les rappels. La fermeture ne touche que les randonnées dont la date limite est passée; le rappel ne concerne que les randonnées du lendemain.

Pour simuler une panne météo, lancer `WEATHER_URL=http://invalid.invalid docker compose up -d --force-recreate app` (PowerShell : définir `$env:WEATHER_URL` avant la commande). Le rappel doit rester visible dans Mailpit sans avertissement météo.

## Limites avant remise
- Compilation et tests exécutés via Gradle et Angular. La procédure Docker Compose reste à vérifier sur un hôte Docker.
- Catalogue local de 12 itinéraires publiés par la CCN, chargé automatiquement par Docker Compose. Voir `catalog/README.md` pour les sources et limites.
- Les contrôleurs délèguent à CairnService. Les tests HTTP couvrent la connexion, la déconnexion et le rapport.
- Interface générique avec champs typés et sélection du catalogue; vérifier les rôles et les formulaires contre le cahier des charges.
- Les contributions détaillées restent à renseigner par les membres. La [vidéo](SentierCairn_demonstration.mp4) et la [recette](docs/validation-finale.md) sont incluses. Aucun bonus cartographique.

## Révision complémentaire
Les filtres date/difficulté, les champs de profil et les contrôles de statut de membre ont été complétés. Le dossier `catalog` est monté en lecture seule pour permettre l'import CCN. La compilation Kotlin isolée du domaine et de l'application a réussi; cela ne valide ni Spring Boot ni Angular ni les contrats Cucumber.

## Exécution sans Docker Desktop
Si Java 17 et Node.js 22 sont déjà disponibles, ouvrir un terminal dans `frontend`, exécuter `npm install` puis `npm run build`. Depuis la racine, copier le contenu de `frontend/dist/cairn/browser` dans `src/main/resources/static`, puis lancer `gradlew.bat run` sous Windows (ou `./gradlew run` sous Linux/macOS). Ouvrir http://localhost:8080. Un serveur SMTP local sur le port 1025 est nécessaire pour vérifier les courriels; définir `SMTP_HOST=localhost` dans l'environnement du processus. Cette procédure ne remplace pas le test Docker Compose demandé.

## Protection des données
Les nouveaux enregistrements SQLite sont chiffrés par AES-GCM (clé locale de 256 bits dans `cairn.db.key`). Conserver la clé avec les sauvegardes, mais ne jamais la publier dans Git. Les anciennes lignes non chiffrées restent lisibles : utiliser une base neuve pour la démonstration. Le fichier de clé local ne remplace pas un gestionnaire de secrets ni HTTPS. Le rapport passe désormais par un cas applicatif autorisé.
