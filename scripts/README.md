# Scripts

Les commandes ci-dessous s’exécutent depuis la racine du projet.
Les chemins vers `.env.v1`, `.local/` et les sources sont calculés depuis cette racine.
Aucun script ne nécessite de reconstruire les images pour réorganiser les fichiers.

## Kubernetes

| Script dans `kubernetes/` | Usage |
|---|---|
| `prepare_kubernetes_lab.py` | Générer le socle et les configurations sans Eureka |
| `prepare_dapr_lab.py` | Générer les politiques et la variante Dapr |
| `prepare_operations_lab.py` | Générer supervision, RBAC et sauvegarde Customer |
| `Apply-KubernetesServices.ps1` | Appliquer les applications séquentiellement ; rétablit le socle sans Dapr |
| `Start-LabPortForwards.ps1` | Ouvrir ou rétablir les accès locaux |
| `Test-KubernetesBaseline.ps1` | Vérifier le parcours métier et l’email ; crée des données de démonstration |
| `Test-KubernetesFailures.ps1` | Arrêter temporairement Contract et Notification puis les rétablir |
| `Test-KubernetesReplicas.ps1` | Tester le remplacement d’un pod Customer avec deux répliques |
| `Test-KubernetesRollout.ps1` | Démontrer v1 → v2 → rollback → v2 ; exige Billing v1 au départ |
| `Test-DaprSecurity.ps1` | Vérifier les ACL, le jeton applicatif et la déduplication |

Les générateurs Python nécessitent PyYAML et écrivent dans `.local/k8s-lab/`.
Exécuter `prepare_operations_lab.py` après `prepare_kubernetes_lab.py` pour conserver
la supervision complète. L’application du socle et de la variante Dapr sont deux
étapes distinctes ; voir [les ressources Kubernetes](../k8s/README.md).

## Fiabilité

| Script dans `reliability/` | Usage |
|---|---|
| `Measure-CrmReliability.ps1` | Trois cycles de panne injectée sur Contract ; restaure les répliques initiales |
| `analyse_fiabilite.py` | Calculer les indicateurs de la dernière campagne terminée et produire le rapport |

```powershell
powershell -ExecutionPolicy Bypass -File scripts/reliability/Measure-CrmReliability.ps1
python scripts/reliability/analyse_fiabilite.py
```

Les échantillons bruts restent dans `.local/reliability/`. Les résultats partageables
sont dans `docs/fiabilite/` ; les limites méthodologiques figurent dans
[FIABILITE.md](../docs/FIABILITE.md).
