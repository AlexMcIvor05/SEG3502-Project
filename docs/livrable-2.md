# SentierCairn – Livrable 2 : Domaine

Université d’Ottawa · Faculté de génie  
SEG 3502 · Automne 2026 · Groupe 12  
Professeur : Kalonji Kalala  
Date : 27 novembre 2026 (version d’exercice)  
Rayane Badaoui – 300372367 – GitHub : RayaneBGit  
Alex McIvor – 300377249 – GitHub : AlexMcIvor05

**Produit :** Système de gestion des événements de randonnée du Cairn (CAR-HMS).

## 2. Sommaire exécutif
Ce document présente le modèle du domaine de SentierCairn et la réalisation des neuf cas d’utilisation demandés. Il s’adresse à l’équipe de développement et explique comment les règles de randonnée, d’inscription et de gestion des profils sont traduites dans le code Kotlin.

## 3. Équipe et rôles
| Membre | Rôle au livrable 1 | Contribution au livrable 2 |
|---|---|---|
| Rayane Badaoui | Analyse et documentation | Préparation et révision des diagrammes UML; rédaction et mise en forme de la documentation. |
| Alex McIvor | Code et contrats | Travail sur la configuration et le code liés à Gradle. |

Cette répartition décrit les tâches indiquées par les membres. Les pourcentages et les heures ne sont pas indiqués, puisqu’aucune mesure vérifiée n’a été fournie.

## 4. Hypothèses et décisions de conception
- Les hypothèses H1 à H12 du livrable 1 restent la base de cette proposition. Le cache CCN et les tâches planifiées seront fournis par des adaptateurs externes.
- Les inscriptions appartiennent à l’agrégat Hike afin que la capacité et la liste d’attente évoluent ensemble. Leur paquetage reste distinct pour conserver la structure initiale.
- La difficulté est ordonnée de 0 à 3. Selon CAR-Req-01, p. 7, un randonneur peut choisir une difficulté au plus supérieure d’un niveau à son habileté. Nous autorisons aussi les difficultés inférieures (interprétation du résumé du cas d’utilisation, qui diffère du glossaire).
- Une certification est valide du jour de délivrance au jour d’expiration inclus. Le niveau de l’organisateur doit être au moins égal à la difficulté.
- Les mois de mai à octobre représentent l’été dans cette version d’exercice; la règle exacte doit être confirmée avec les données CCN.
- L’état terminé est calculé à partir de la fin prévue, sans ajouter un cinquième statut persistant.
- Une inscription en attente est promue dans l’ordre d’ajout. Les inscriptions annulées sont conservées.
- Les identifiants sont des chaînes UUID pour les nouvelles randonnées et les nouveaux profils; la fabrique des inscriptions fournit leurs identifiants.
- Le contexte d’accès fournit l’identité authentifiée. Les mots de passe sont transmis à un service de hachage, jamais stockés en clair dans Hiker.
- Les dates sont traitées dans le fuseau de l’horloge injectée. Les erreurs de validation lèvent une exception; la couche HTTP n’est pas incluse.
- Les dépôts, fabriques et services externes restent des interfaces. Les opérations atomiques en base et les contrôles de concurrence devront être assurés par les futurs adaptateurs. Les échecs de notification sont signalés par un événement, sans annuler l’opération métier.
- Les champs adresse et habileté sont ajoutés aux DTO des profils avec valeurs par défaut pour préserver les appels du livrable 1. L’habileté initiale est BEGINNER si non fournie.
- Les rappels répétés ne sont pas dédupliqués dans cette version. Les rapports comptent les inscriptions confirmées, non la présence réelle.

## 5. Modèle du domaine

Les diagrammes distinguent les racines d’agrégat, les entités, les objets-valeurs, les énumérations et les services. Une racine d’agrégat contrôle le cycle de vie des entités qu’elle contient. Les références vers d’autres agrégats sont conservées sous forme d’identifiants (`trailId`, `organizerId` et `hikerId`) afin de ne pas créer d’associations objet directes entre agrégats. Les classes de service et les ports techniques sont représentés pour expliquer les collaborations, mais ne sont pas des entités métier.

### 5.1 Gestion des randonnées

`Hike` est la racine de l’agrégat. Elle contrôle la capacité, les inscriptions et la liste d’attente. `Registration` est une entité interne à cet agrégat, même si son code est rangé dans un paquetage distinct. Les identifiants `trailId` et `organizerId` désignent des éléments externes à l’agrégat.

```mermaid
classDiagram
class Hike {
  <<AggregateRoot>>
  +String id
  +String title
  +String description
  +String trailId
  +String organizerId
  +LocalDateTime startsAt
  +int durationMinutes
  +LocalDateTime deadline
  +int capacity
  +HikeStatus status
  +remaining()
  +accepting(now)
  +finished(now)
  +add(hikerId, now, factory)
  +cancelRegistration(id, actor, now)
  +close(now)
  +cancel(now, reason)
}
class Registration {
  <<Entity>>
  +String id
  +String hikerId
  +LocalDateTime createdAt
  +RegistrationStatus status
}
class HikeStatus {
  <<enumeration>>
  OPEN
  FULL
  CLOSED
  CANCELLED
}
class RegistrationStatus {
  <<enumeration>>
  CONFIRMED
  WAITLISTED
  CANCELLED
}
Hike "1" *-- "0..*" Registration : contient
Hike --> "1" HikeStatus : état
Registration --> "1" RegistrationStatus : statut
note for Hike "trailId et organizerId sont des identifiants d'autres agrégats"
note for Registration "hikerId est l'identifiant d'un Hiker externe à l'agrégat"
```

### 5.2 Inscriptions et liste d’attente

Ce diagramme détaille l’entité `Registration` et ses états. Il ne définit pas un deuxième agrégat : les inscriptions sont créées, annulées et promues sous le contrôle de `Hike`, comme indiqué en 5.1. La fabrique et la façade d’inscription sont des mécanismes de création et de coordination, et non des entités métier.

```mermaid
classDiagram
class Hike {
  <<AggregateRoot>>
  +String id
  +int capacity
  +add(hikerId, now, factory)
  +cancelRegistration(id, actor, now)
}
class Registration {
  <<Entity>>
  +String id
  +String hikerId
  +LocalDateTime createdAt
  +RegistrationStatus status
}
class RegistrationStatus {
  <<enumeration>>
  CONFIRMED
  WAITLISTED
  CANCELLED
}
Hike "1" *-- "0..*" Registration : contrôle le cycle de vie
Registration --> "1" RegistrationStatus : statut
```

### 5.3 Profils et habilitations

`Hiker` est la racine de l’agrégat des profils. Le contact d’urgence et la certification sont représentés comme des objets-valeurs. L’habileté et l’état d’adhésion sont des énumérations. La certification est facultative; le contact d’urgence, l’habileté et l’état d’adhésion sont requis dans le modèle représenté. `guardian` est un renseignement facultatif conservé sous forme de chaîne dans cette version.

```mermaid
classDiagram
class Hiker {
  <<AggregateRoot>>
  +String id
  +String email
  +String firstName
  +String lastName
  +LocalDate birth
  +String phone
  +String address
  +String guardian
  +String passwordHash
  +Skill skill
  +Membership membership
  +Certification certification
  +compatible(difficulty)
}
class EmergencyContact {
  <<ValueObject>>
  +String name
  +String phone
}
class Certification {
  <<ValueObject>>
  +String number
  +LocalDate issued
  +LocalDate expires
  +Skill level
  +validOn(date, difficulty)
}
class Skill {
  <<enumeration>>
  BEGINNER
  INTERMEDIATE
  ADVANCED
  EXPERT
}
class Membership {
  <<enumeration>>
  ACTIVE
  EXPIRED
  SUSPENDED
}
Hiker "1" *-- "1" EmergencyContact : contact d'urgence
Hiker "1" *-- "0..1" Certification : détient
Hiker --> "1" Skill : habileté
Hiker --> "1" Membership : adhésion
Certification --> "1" Skill : niveau certifié
```

### 5.4 Catalogue des sentiers CCN

`Trail` représente un sentier fourni par le catalogue CCN. Les propriétés ci-dessous correspondent au modèle décrit dans cette version du projet. `Difficulty` et `Season` sont des énumérations utilisées comme valeurs du sentier. Les autres métadonnées disponibles dans le catalogue CCN sont mentionnées dans les limites lorsqu’elles ne sont pas encore représentées dans le code.

```mermaid
classDiagram
class Trail {
  <<AggregateRoot>>
  +String id
  +String name
  +Difficulty difficulty
  +Season season
  +Boolean hikingAllowed
  +String meetingPoint
  +openOn(date)
}
class Difficulty {
  <<enumeration>>
  EASY
  MODERATE
  DIFFICULT
  VERY_DIFFICULT
}
class Season {
  <<enumeration>>
  ALL_YEAR
  SUMMER
  WINTER
}
Trail --> "1" Difficulty : difficulté
Trail --> "1" Season : saison
```

### 5.5 Notifications et rappels

La notification est un objet-valeur construit à partir d’un destinataire, d’un sujet et d’un corps de message. `NotificationFacade` prépare le rappel. L’envoi effectif relève d’un service externe; la notification n’est pas un agrégat persistant dans cette version.

```mermaid
classDiagram
class Notification {
  <<ValueObject>>
  +String recipient
  +String subject
  +String body
}
class NotificationFacade {
  <<DomainService>>
  +reminder(recipient, details, warning)
}
class EmailService {
  <<ExternalService>>
  +send(notification)
}
NotificationFacade ..> Notification : construit
EmailService ..> Notification : transmet
```

### 5.6 Rapports d’utilisation

`TrailUsageReport` est un objet-valeur de résultat calculé à partir des randonnées et de leurs inscriptions. `ReportFacade` coordonne la lecture des randonnées; aucun agrégat de rapport n’est persisté dans l’implémentation actuelle.

```mermaid
classDiagram
class TrailUsageReport {
  <<ValueObject>>
  +int hikes
  +int participants
  +int cancellations
}
class ReportFacade {
  <<ApplicationService>>
  +generate(trailId, from, to)
}
class Hike {
  <<AggregateRoot>>
  +String id
  +String trailId
  +LocalDateTime startsAt
  +HikeStatus status
}
class Registration {
  <<Entity>>
  +String hikerId
  +RegistrationStatus status
}
ReportFacade ..> Hike : consulte
Hike "1" *-- "0..*" Registration : inscriptions
ReportFacade ..> TrailUsageReport : produit
```

### 5.7 Authentification et contrôle d’accès

`Actor` est un objet-valeur qui représente l’acteur courant et son indicateur d’administration. `AccessFacade` fournit le contexte d’accès à la couche application. L’identité de l’acteur est conservée sous forme d’identifiant; elle ne constitue pas une association objet directe avec `Hiker`.

```mermaid
classDiagram
class Actor {
  <<ValueObject>>
  +String id
  +Boolean administrator
}
class AccessFacade {
  <<DomainService>>
  +current()
}
AccessFacade ..> Actor : fournit
note for Actor "L'identifiant peut correspondre à celui d'un Hiker; le lien est établi par identifiant"
```

### 5.8 Persistance et audit

`DomainEvent` est un objet-valeur qui décrit un changement métier publié par les façades du domaine. `EventPublisher` est un port technique permettant de transmettre ces événements. Le mécanisme de publication n’est pas une entité métier et aucun agrégat d’audit persistant n’est implémenté dans cette version.

```mermaid
classDiagram
class DomainEvent {
  <<ValueObject>>
  +String type
  +String entityId
  +String actor
  +LocalDateTime at
}
class EventPublisher {
  <<DomainPort>>
  +publish(event)
}
EventPublisher ..> DomainEvent : publie
note for DomainEvent "entityId et actor sont des identifiants, pas des associations objet"
```

## 6. Réalisations des cas d’utilisation
Les diagrammes de niveau 1 montrent la coordination par la couche application. Ceux de niveau 2 détaillent les opérations métier, les dépôts et les événements. Les exceptions de validation interrompent l’opération avant sa modification.

### UC01 – Parcourir les randonnées

**Niveau 1**

```mermaid
sequenceDiagram
actor A as Acteur
participant U as UseCases
participant H as HikeFacade
participant P as ProfileFacade
participant T as TrailFacade
A->>U: browse(query)
U->>H: all()
U->>T: get(trailId)
U->>P: get(organizerId)
opt Randonneur connecté
 U->>P: get(requestingHikerId)
end
U-->>A: Liste triée des randonnées
```

**Niveau 2**

```mermaid
sequenceDiagram
actor A as Acteur
participant U as UseCases
participant H as HikeFacade
participant P as ProfileFacade
participant T as TrailFacade
participant R as Dépôt
U->>H: all()
H->>R: all()
R-->>H: Randonnées
H-->>U: Randonnées
loop Chaque randonnée admissible
 U->>T: get(trailId)
 U->>P: get(organizerId)
 opt Profil demandé
  U->>P: get(requestingHikerId)
 end
end
U-->>A: Résumés filtrés et triés
```

### UC02 – Enregistrer un randonneur

**Niveau 1**

```mermaid
sequenceDiagram
actor A as Acteur
participant U as UseCases
participant P as ProfileFacade
participant S as Service externe
A->>U: register(command)
U->>U: Vérifier profil et décharge
U->>S: hash(password)
U->>P: register(hiker, code, now)
P-->>U: Profil créé
U-->>A: Identifiant
```

**Niveau 2**

```mermaid
sequenceDiagram
actor A as Acteur
participant U as UseCases
participant P as ProfileFacade
participant R as Dépôt
participant F as Fabrique
participant I as InvitationRepository
participant E as EventPublisher
U->>P: register(hiker, code, now)
P->>I: valid(code)
P->>R: byEmail(email)
alt Code invalide ou courriel déjà utilisé
 P-->>U: Erreur
else Données valides
 P->>F: create(hiker)
 P->>R: save(hiker)
 P->>I: consume(code)
 P->>E: HikerRegistered
 P->>E: InvitationConsumed
 P-->>U: Profil créé
end
```

### UC05 – S’inscrire à une randonnée

**Niveau 1**

```mermaid
sequenceDiagram
actor A as Acteur
participant U as UseCases
participant H as HikeFacade
participant P as ProfileFacade
participant T as TrailFacade
participant X as AccessFacade
participant S as Service externe
A->>U: register(command)
U->>X: current()
U->>P: get(actorId)
U->>H: get(hikeId)
U->>T: get(trailId)
U->>U: Vérifier adhésion et niveau
U->>H: register(hikeId, actorId, now)
U->>S: Courriel de confirmation ou attente
U-->>A: Résultat
```

**Niveau 2**

```mermaid
sequenceDiagram
actor A as Acteur
participant U as UseCases
participant H as HikeFacade
participant R as Dépôt
participant D as Hike
participant F as Fabrique
participant G as RegistrationFacade
participant E as EventPublisher
U->>H: register(hikeId, actorId, now)
H->>R: find(hikeId)
H->>D: add(actorId, now, factory)
D->>D: Vérifier échéance et doublon
alt Place libre
 D->>G: create(CONFIRMED)
else Randonnée complète
 D->>G: create(WAITLISTED)
end
G->>F: create(hikerId, now, status)
D->>D: Ajouter et recalculer statut
H->>R: save(hike)
H->>E: RegistrationCreated
opt Statut randonnée changé
 H->>E: HikeStatusChanged
end
H-->>U: Inscription
```

### UC06 – Annuler une inscription

**Niveau 1**

```mermaid
sequenceDiagram
actor A as Acteur
participant U as UseCases
participant H as HikeFacade
participant P as ProfileFacade
participant X as AccessFacade
participant S as Service externe
A->>U: cancel(command)
U->>X: current()
U->>H: cancelRegistration(id, actorId, now)
opt Promotion
 U->>P: get(hikerId)
 U->>S: Courriel de promotion
end
U-->>A: Annulation
```

**Niveau 2**

```mermaid
sequenceDiagram
actor A as Acteur
participant U as UseCases
participant H as HikeFacade
participant R as Dépôt
participant D as Hike
participant E as EventPublisher
U->>H: cancelRegistration(id, actorId, now)
H->>R: all()
H->>D: cancelRegistration(id, actorId, now)
D->>D: Vérifier propriétaire et échéance
D->>D: Annuler inscription
opt Place confirmée libérée et attente non vide
 D->>D: Promouvoir première inscription
end
D->>D: Recalculer statut
H->>R: save(hike)
H->>E: RegistrationCancelled
opt Promotion
 H->>E: RegistrationPromoted
end
opt Statut changé
 H->>E: HikeStatusChanged
end
```

### UC07 – Mettre à jour un randonneur

**Niveau 1**

```mermaid
sequenceDiagram
actor A as Acteur
participant U as UseCases
participant P as ProfileFacade
participant X as AccessFacade
A->>U: update(command)
U->>X: current()
U->>P: get(hikerId)
U->>U: Vérifier droits et champs
U->>P: update(hiker, actorId, now)
U-->>A: Profil mis à jour
```

**Niveau 2**

```mermaid
sequenceDiagram
actor A as Acteur
participant U as UseCases
participant P as ProfileFacade
participant R as Dépôt
participant E as EventPublisher
U->>P: update(hiker, actorId, now)
P->>R: byEmail(email)
alt Courriel déjà attribué
 P-->>U: Erreur
else Courriel disponible
 P->>R: save(hiker)
 P->>E: HikerUpdated
end
```

### UC08 – Fermer une randonnée

**Niveau 1**

```mermaid
sequenceDiagram
actor A as Acteur
participant U as UseCases
participant H as HikeFacade
A->>U: close(command)
U->>H: close(evaluatedAt)
H-->>U: Nombre de fermetures
U-->>A: Résultat
```

**Niveau 2**

```mermaid
sequenceDiagram
actor A as Acteur
participant U as UseCases
participant H as HikeFacade
participant R as Dépôt
participant D as Hike
participant E as EventPublisher
U->>H: close(evaluatedAt)
H->>R: all()
loop Randonnées
 H->>D: close(evaluatedAt)
 opt Échéance atteinte et état ouvert ou complet
  D-->>H: true
  H->>R: save(hike)
  H->>E: HikeClosed
 end
end
H-->>U: Nombre de fermetures
```

### UC09 – Envoyer un rappel

**Niveau 1**

```mermaid
sequenceDiagram
actor A as Acteur
participant U as UseCases
participant H as HikeFacade
participant P as ProfileFacade
participant T as TrailFacade
participant S as Service externe
participant N as NotificationFacade
A->>U: send(command)
U->>H: all()
U->>T: get(trailId)
U->>S: Prévisions météo
loop Inscriptions confirmées
 U->>P: get(hikerId)
 U->>N: reminder(recipient, details, warning)
 U->>S: Envoyer rappel
end
U-->>A: Bilan
```

**Niveau 2**

```mermaid
sequenceDiagram
actor A as Acteur
participant U as UseCases
participant H as HikeFacade
participant P as ProfileFacade
participant T as TrailFacade
participant S as Service externe
participant R as Dépôt
participant E as EventPublisher
participant N as NotificationFacade
participant W as WeatherService
U->>H: all()
H->>R: all()
loop Randonnées non annulées du lendemain
 U->>T: get(trailId)
 U->>W: precipitation(meetingPoint, date)
 alt Météo indisponible
  U->>U: Sans avertissement
 else Prévisions disponibles
  U->>U: Avertissement si pluie ou neige
 end
 loop Inscriptions confirmées
  U->>P: get(hikerId)
  U->>N: reminder(recipient, details, warning)
  U->>S: send(notification)
  opt Échec de courriel
   U->>E: NotificationFailed
  end
 end
end
```

### UC10 – Créer une randonnée

**Niveau 1**

```mermaid
sequenceDiagram
actor A as Acteur
participant U as UseCases
participant H as HikeFacade
participant P as ProfileFacade
participant T as TrailFacade
participant X as AccessFacade
A->>U: create(command)
U->>X: current()
U->>P: get(actorId)
U->>T: get(trailId)
U->>U: Vérifier sentier et certification
U->>H: create(hike, actorId, now)
U-->>A: Identifiant
```

**Niveau 2**

```mermaid
sequenceDiagram
actor A as Acteur
participant U as UseCases
participant H as HikeFacade
participant R as Dépôt
participant F as Fabrique
participant E as EventPublisher
U->>U: Vérifier dates, capacité et durée
U->>H: create(hike, actorId, now)
H->>F: create(hike)
F-->>H: Randonnée ouverte
H->>R: save(hike)
H->>E: HikeCreated
H-->>U: Randonnée
```

### UC11 – Annuler une randonnée

**Niveau 1**

```mermaid
sequenceDiagram
actor A as Acteur
participant U as UseCases
participant H as HikeFacade
participant P as ProfileFacade
participant X as AccessFacade
participant S as Service externe
A->>U: cancel(command)
U->>X: current()
U->>H: get(hikeId)
U->>U: Vérifier autorisation
U->>H: cancel(hikeId, actorId, now, reason)
loop Inscriptions concernées
 U->>P: get(hikerId)
 U->>S: Courriel avec motif
end
U-->>A: Annulation
```

**Niveau 2**

```mermaid
sequenceDiagram
actor A as Acteur
participant U as UseCases
participant H as HikeFacade
participant R as Dépôt
participant D as Hike
participant E as EventPublisher
U->>H: cancel(hikeId, actorId, now, reason)
H->>R: find(hikeId)
H->>D: cancel(now, reason)
D->>D: Vérifier début et motif
D->>D: Annuler randonnée et inscriptions actives
D-->>H: Inscriptions concernées
H->>R: save(hike)
H->>E: HikeCancelled
loop Inscriptions concernées
 H->>E: RegistrationCancelled
end
H-->>U: Inscriptions concernées
```

## 7. Déclaration d’utilisation de l’IA générative

ChatGPT (GPT-6.2) a été utilisé comme outil d’assistance pendant la préparation de ce livrable. Son aide a notamment porté sur l’amélioration du vocabulaire et de la formulation de la documentation ainsi que l’analyse des erreurs rencontrées lors de l’exécution de Cucumber.

## 8. Références
- Kalonji Kalala, CAR-Req-01, Exigences initiales, 2026, p. 1–8.
- SEG 3502, Livrable 2 : Domaine, automne 2026, p. 1–3.
- Groupe 12, SentierCairn, Livrable 1, 17 octobre 2026.
- Dépôt du livrable 1 : https://github.com/RayaneBGit/Livrable1_SEG3502_Rayane_et_Alex

## 9. Exécution des contrats

Les neuf fichiers Gherkin sont conservés. La suite Cucumber utilise des dépôts en mémoire, des fabriques déterministes et des services simulés. La commande `./gradlew test` a été exécutée localement avec Java 17 et s’est terminée par `BUILD SUCCESSFUL`. Ce résultat confirme que la tâche de test Gradle s’est terminée sans échec lors de cette exécution.

## 10. Limites et éléments à valider

Les fabriques, dépôts et services simulés servent aux contrats; les adaptateurs externes réels restent à compléter dans les livrables ultérieurs. Les métadonnées supplémentaires du catalogue CCN mentionnées dans le modèle restent à vérifier par rapport aux exigences. L’équipe doit également valider elle-même le modèle du domaine, les réalisations des cas d’utilisation et les décisions de conception avec les documents de référence du cours. Le résultat `BUILD SUCCESSFUL` ne constitue pas, à lui seul, une validation de la conformité fonctionnelle ou documentaire de tous les éléments.
