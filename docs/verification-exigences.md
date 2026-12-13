# Vérification CAR-Req-01

Matrice de recette à exécuter sur le système réel. Aucun résultat intégré n’est présumé.

| Cas | Vérification attendue |
|---|---|
| Parcourir | Visiteur, filtres nom/date/difficulté, tri, places et organisateur |
| Enregistrer | Invitation valide à usage unique, décharge, tuteur si mineur |
| Connexion | Courriel et mot de passe, rôle correct |
| Déconnexion | Session invalidée |
| Inscription | Adhésion active, difficulté admissible, capacité, FIFO, courriel |
| Annulation inscription | Avant échéance, promotion FIFO, courriel |
| Mise à jour | Profil personnel, statut et certification réservés à admin |
| Fermeture | Échéance atteinte, inscription et annulation refusées |
| Rappel | La veille, inscrits confirmés, météo indisponible sans avertissement |
| Création | Sentier CCN autorisé, saison, certification, niveau, échéance à 14 jours maximum |
| Annulation randonnée | Organisateur propriétaire ou admin, motif, notifications |
| Rapport | Admin, sentier et période, nombre de randonnées, participants, annulations |

## Écarts à résoudre
- Catalogue local CCN fourni : voir `catalog/README.md`. Vérifier son chargement au démarrage.
- Météo : le catalogue fournit les coordonnées des 12 lieux de rassemblement. Si la prévision est indisponible, le rappel part sans avertissement météo.
- Confidentialité : Les nouveaux corps des enregistrements SQLite sont chiffrés AES-GCM; SQLite reste sans authentification propre et les métadonnées ne sont pas chiffrées; exigence p. 2 non satisfaite intégralement.
- Le glossaire et le résumé du cas inscription diffèrent sur la difficulté admissible; vérifier les contrats du livrable 2 et confirmer avec le professeur.
- Tester les contrôles de rôle, la concurrence, les notifications et la persistance après redémarrage.

### Corrections supplémentaires
- Position en liste d'attente calculée sur l'agrégat relu après persistance, plutôt que sur une ancienne instance.
- Affichage du nom de l'organisateur, des places restantes et de la compatibilité du niveau.
- Restauration de la session au rechargement de la page.
- Procédure de lancement sans Docker Desktop dans le README.
- Ces corrections ne constituent pas une validation intégrée.

## Vérification des trois cas supplémentaires

Les tests HTTP dans `ApiTest.kt` couvrent la connexion et les rôles, la déconnexion et les rapports. Le rapport refuse les identifiants de sentier inconnus. Les contrôleurs délèguent au service `CairnService`. Compilation vérifiée et 30 tests réussis (25 scénarios Cucumber, 2 tests unitaires et 3 tests HTTP). Voir [la recette finale](validation-finale.md).
