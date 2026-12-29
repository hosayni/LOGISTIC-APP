# Recette des corrections logistiques

Cette fiche complète le diagnostic initial de la révision a3f3478. Les opérations ci-dessous nécessitent une plateforme de recette isolée.

## Mise à niveau

1. Sauvegarder les bases et suspendre les écritures pendant la mise à niveau. Pour les bases PostgreSQL existantes, examiner les noms des contraintes de statut et les doublons de clients actifs liés au même compte. Le script utilise les noms par défaut du projet et ne modifie aucun historique.
2. Exécuter `psql -d postgres -f docker/postgres/workflow-upgrade.sql` avec une connexion disposant des droits nécessaires sur les quatre bases. Chaque base est traitée séparément. Pour un nouveau déploiement, initialiser d’abord les schémas.
3. Déployer ensemble les services, la passerelle et Angular. Vérifier la découverte des services, les échanges RabbitMQ et la file durable `billing.shipment.review.v1`. Réserver les routes internes aux services. Le contrôle du profil client dépend de la passerelle.
4. Pour les comptes non liés, vérifier l’identité puis utiliser le bouton d’association de la fiche client en tant qu’administrateur. L’adresse doit correspondre à un compte CLIENT actif. Réexaminer les anciens FAILED dont la dernière tentative impose un retour avant de les remettre en affectation.

## Scénarios à jouer

| Scénario | Résultat attendu |
|---|---|
| Compte 15 lié au client 7 | Filtrage des expéditions et factures sur 7. Refus des documents appartenant à un autre profil. Un compte sans fiche ne reçoit aucune donnée. |
| Refus ou dernière tentative | RETURN_IN_PROGRESS, exclusion du dispatch normal. Au centre d’origine, scanner RETURN_RECEIVE puis RETURN_HANDOVER lors de la restitution avec le numéro de tournée initial. Seul le dernier colis restitué donne RETURNED. |
| Paiement à la livraison | Vérifier le montant dans la mission. Une preuve seule ne suffit pas. Après saisie exacte, vérifier la présence d’une seule collecte, y compris après reprise. Une saisie chauffeur reste une déclaration à rapprocher à la caisse. |
| Prix | Une règle active sans tarif kilométrique permet de figer le montant avec poids facturable, volume, priorité et frais COD. Contrôler les événements sans tarif dans la file de revue. Vérifier les anciens envois et les RMA dont le prix est absent. Les contrats particuliers, taxes et distances doivent être validés séparément. |
| Code de remise | Renseigner l’email à la création. Vérifier le délai d’une minute entre envois et l’expiration après 15 minutes. Sans contact, utiliser une autre preuve autorisée. |
| Panne après quatre livraisons sur dix | Scanner les colis restants avec RESCUE depuis le centre d’origine de la tournée. Choisir un autre chauffeur lié et un véhicule conforme. Vérifier les six missions actives, les quatre missions terminées, le changement d’accès et la mise en maintenance de l’ancien véhicule. Une preuve existante impose une vérification avant transfert. |
| Écart sur colis | Signaler MISSING, DAMAGED ou LOST. Vérifier le blocage puis utiliser RESOLVED après contrôle physique. Une perte définitive reste en litige. Le système ne livre pas automatiquement les autres colis. |
| RMA partiel | Après livraison, sélectionner un seul colis. Vérifier que son envoi inverse est réservé au retour, bloqué avant approbation, et que la clôture exige sa livraison. Refuser un second retour du même colis. |
| Interruption réseau | Rejouer un scan depuis le même écran, vérifier un seul événement. Sur réponse incertaine du manifeste ou du transfert, surveiller les champs manifest_pending, rescue_previous_user et vehicle_awaiting_maintenance dans route_plans et les journaux du driver-service. Reprise toutes les 30 secondes. |

## Limites

Les reprises ciblent les réponses réseau incertaines. Elles ne garantissent pas l’atomicité entre bases en cas d’arrêt du processus avant validation locale. Contrôler les réservations sans mission et les collectes sans livraison après un incident. Une commande bloquée sur un refus métier nécessite une intervention de l’exploitation. Ne pas rejouer aveuglément un encaissement ou une restitution.
