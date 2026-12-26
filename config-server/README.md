# Config Server

Port 8070, backend Spring Cloud Config `native`, sans dépôt Git distant.
Sources : `src/main/resources/configurations/`.

| Profil | Utilisation |
|---|---|
| `dev` / `prod` | Configuration Compose existante |
| `dev,kubernetes` | Services Kubernetes, URLs Feign et Eureka désactivé |

Les clients utilisent leurs noms Spring : `userservice`, `customerservice`,
`planservice`, `contractservice`, `billingservice`, `notificationservice`, `gatewayserver`.
Les valeurs sensibles proviennent de l’environnement ou des Secrets Kubernetes.
Conserver les clés de chiffrement pour les données existantes.

`CONFIG_SEARCH_LOCATIONS` permet un répertoire externe. Le laboratoire monte la
ConfigMap `crm-native-config` dans `/config` et utilise `file:/config/`.
Les générateurs lisent les sources depuis la racine du projet ; une configuration
montée n’impose pas de reconstruire les images pour être prise en compte après
mise à jour et redémarrage appropriés des clients.

Compose peut utiliser les configurations embarquées dans l’image ; les modifier
nécessite alors une nouvelle image Config Server. Ne pas confondre ces deux modes.
Procédure : [laboratoire Kubernetes](../docs/KUBERNETES_LAB.md).
SMTP : [Notification](../notification-service/README.md).
