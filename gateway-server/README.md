# Gateway Server

Port 8080. Point d’entrée HTTP du CRM.

| Chemin | Service |
|---|---|
| `/api/auth/**`, `/api/users/**` | User |
| `/api/customers/**` | Customer |
| `/api/basic-plans/**`, `/api/plans/**` | Plan |
| `/api/contracts/**` | Contract |
| `/api/billings/**`, `/api/payments/**` | Billing |

Sous Kubernetes, le profil `kubernetes` route vers les Services Kubernetes.
Sous Compose, les routes par défaut utilisent Eureka. La validation du JWT et
les autorisations métier restent appliquées dans les services.
Notification reçoit les événements en interne ; aucune route publique n’est prévue.

La configuration centralisée se trouve dans
`config-server/src/main/resources/configurations/gatewayserver*.yml`, depuis la
racine du projet. Les endpoints Actuator sensibles ne sont pas exposés par la Gateway.
Architecture et expériences : [laboratoire Kubernetes](../docs/KUBERNETES_LAB.md).
