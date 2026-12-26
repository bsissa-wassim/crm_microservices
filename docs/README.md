# Documentation

| Document | Contenu |
|---|---|
| [Publication GitHub](PUBLICATION_GITHUB.md) | Exclusions, commit, remote et push |
| [Architecture](../ARCHITECTURE.md) | Services, ports, API et communications |
| [Déploiement Kubernetes](DEPLOIEMENT_KUBERNETES.md) | Prérequis, déploiement, accès et commandes d’exploitation |
| [Laboratoire Kubernetes](KUBERNETES_LAB.md) | État validé, accès, expériences et limites |
| [Scénario de soutenance](SCENARIO_DEMONSTRATION.md) | Déroulement de la démonstration |
| [Fiabilité](FIABILITE.md) | Mesures MTTF/MTBF/MTTR et calculs |
| [Données de fiabilité](fiabilite/) | CSV horodaté et résultats JSON partageables |
| [Journal d’incidents](incidents.csv) | Pannes observées et références aux preuves |
| [Collections Postman](api/postman/README.md) | Requêtes des cinq services REST métier |
| [Chiffrement](security-encryption.md) | Fonctionnement et contraintes des clés existantes |

Les manifests contenant des Secrets et les traces locales restent dans `.local/`,
exclu de Git. La documentation distingue les expériences effectuées des limites
restantes ; les données synthétiques ne sont pas présentées comme des mesures réelles.
