# User Service — comptes administrés

La création de comptes passe par `POST /api/auth/register`, accessible uniquement
à un utilisateur authentifié avec le rôle `ADMIN`. Un conseiller ne peut créer
aucun compte, y compris en envoyant `role: ADMIN`.

Le corps conserve `username`, `email`, `password`, `role`. Sans rôle explicite,
le compte reçoit `CUSTOMER_REPRESENTATIVE`. Un administrateur peut aussi créer
un autre administrateur. La réponse est **201 Created** avec l'enveloppe existante
`JwtResponseDTO` : `user`, `roles`, et `token` nul. Aucun jeton n'est émis pour
le nouveau compte ; l'authentification de l'administrateur n'est pas remplacée.
Le titulaire du nouveau compte doit ensuite se connecter normalement.

Les appels anonymes sont refusés ; les comptes sans rôle ADMIN reçoivent 403.
Les contrôles sont appliqués sur le contrôleur et sur la méthode métier, même
si la configuration de sécurité commune autorise les chemins `/api/auth/**`.

## Premier administrateur

L'initialisation est désactivée par défaut. Pour le premier démarrage uniquement,
fournir les variables suivantes au conteneur `user-service` :

| Variable | Valeur à fournir |
|---|---|
| `CRM_BOOTSTRAP_ADMIN_ENABLED` | `true` |
| `CRM_BOOTSTRAP_ADMIN_USERNAME` | Nom de connexion initial |
| `CRM_BOOTSTRAP_ADMIN_EMAIL` | Email initial |
| `CRM_BOOTSTRAP_ADMIN_PASSWORD` | Mot de passe conforme aux validations d'inscription |

Injecter les identifiants via un Secret Kubernetes (`secretKeyRef`) ou un mécanisme
équivalent du déploiement. Ne pas les ajouter aux ConfigMaps ou au dépôt.

Le runner encode le mot de passe avec le `PasswordEncoder` existant et crée le
compte directement dans PostgreSQL, sans connexion automatique ni publication
Kafka. Si un administrateur existe déjà, même supprimé logiquement, il ne fait
rien : il ne réinitialise jamais un mot de passe et ne restaure pas un compte.
Une collision de nom existant provoque un échec, sans promotion du compte.
Des identifiants absents ou invalides provoquent un échec sans afficher leur valeur.

Effectuer cette initialisation avec **une seule réplique**, puis désactiver
`CRM_BOOTSTRAP_ADMIN_ENABLED` et retirer les variables d'identifiants du déploiement.
Ce mécanisme n'est pas une procédure de récupération d'un administrateur supprimé.
Il s'exécute après l'initialisation Spring : les dépendances de démarrage existantes,
notamment Config Server et PostgreSQL, restent nécessaires.

## Vérification

Depuis la racine : `mvn -pl user-service -am test` (JDK 21 recommandé pour ce projet).
Les tests ajoutés utilisent des mocks et un contexte Spring de sécurité minimal,
sans démarrer PostgreSQL, Redis, Kafka, Eureka ou Config Server.

Les autres constats de la revue (suppression logique, différences entre connexions,
contrats Feign) restent hors du périmètre de cette modification.
