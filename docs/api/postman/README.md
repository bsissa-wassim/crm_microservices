# Collections Postman

Collections conservées pour les services REST actifs, sans modification de leurs requêtes.
Adapter leur URL de base au déploiement choisi : Gateway Compose `http://localhost:8080`
ou Gateway Kubernetes via port-forward `http://127.0.0.1:18080`.

| Service | Collection |
|---|---|
| User | [user-service-postman-collection.json](user-service-postman-collection.json) |
| Customer | [customer-service-postman-collection.json](customer-service-postman-collection.json) |
| Plan | [plan-service-postman-collection.json](plan-service-postman-collection.json) |
| Contract | [contract-service-postman-collection.json](contract-service-postman-collection.json) |
| Billing | [billing-service-postman-collection.json](billing-service-postman-collection.json) |

Les UUID d’exemple doivent être remplacés par les données du déploiement courant.
Les collections ne remplacent pas les contrôles d’intégration automatisés décrits
dans [le laboratoire](../../KUBERNETES_LAB.md).
