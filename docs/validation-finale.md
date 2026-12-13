# Validation du livrable 3

| Vérification | Résultat observé |
|---|---|
| Interface Angular, `npm run build` | Compilation réussie |
| Gradle 8.10.2 et Java 17, `gradle build installDist` | BUILD SUCCESSFUL |
| Suite automatisée | 30 tests réussis (25 scénarios Cucumber, 2 tests unitaires et 3 tests HTTP) |
| Démonstration Chromium sur le serveur Spring Boot | Vue publique, création de profil, connexion et déconnexion, modification de profil, création et annulation de randonnées, inscription et annulation d’inscription, fermeture, rapport et rappels |
| Compteurs du rapport | Deux randonnées, un participant confirmé, une annulation |
| Rappel météo | Coordonnées P3 vérifiées sur la requête. Courriel capturé par SMTP avec et sans avertissement lors d’une réponse météo simulée, puis d’une indisponibilité simulée |
| Persistance SQLite | La randonnée active est retrouvée après redémarrage |
| Catalogue | Coordonnées présentes pour les 12 points de départ |

[Vidéo de démonstration](../SentierCairn_demonstration.mp4). Il s’agit d’un enregistrement de l’application en fonctionnement. Le serveur a été démarré depuis la distribution Gradle avec le bundle Angular inclus. Docker Compose n’a pas été exécuté. Une requête directe à Open-Meteo a retourné deux prévisions pour P3. La démonstration emploie un service météo contrôlé pour reproduire l’indisponibilité. Les vérifications de déploiement et de sécurité sont décrites dans [la matrice](verification-exigences.md).
