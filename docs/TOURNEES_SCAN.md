# Tournées et scan des colis

Voir aussi [la configuration et la planification assistée](PLANIFICATION_ASSISTEE.md).

## Démonstration

1. Créer deux expéditions avec poids et volumes renseignés, dont une avec deux colis. Télécharger les nouvelles étiquettes. Les anciens exemplaires papier doivent être remplacés. Chaque colis porte son propre code PCL.
2. Dans **Scan des colis**, choisir **Réception au dépôt** et saisir le code du centre, par exemple CASA-01. Scanner les trois colis.
3. Dans **Tournées**, choisir le chauffeur, le véhicule et les deux expéditions à l’aide des cases à cocher. Indiquer CASA-01 au départ. Pour un transfert, saisir RABAT-01 à destination. Pour une livraison finale, laisser la destination vide.
4. Utiliser **Charger** sur la tournée. Scanner les colis. Vérifier qu'un doublon ou une mauvaise tournée est refusé. Chaque expédition passe en transit après le chargement de son dernier colis.
5. Pour un transfert, utiliser **Recevoir RABAT-01** à l'arrivée. Après réception de tous les colis d'une expédition, valider sa mission. Son statut reste AT_HUB. Créer ensuite une tournée locale depuis RABAT-01.
6. Pour une livraison finale, le chauffeur connecté au compte lié à la tournée ouvre **Scanner la livraison** dans ses missions. Scanner tous les colis de l'expédition, puis enregistrer une preuve et valider la remise.
7. Vérifier que le chauffeur et le véhicule restent occupés jusqu'à la dernière mission. Consulter l'historique depuis **Scan des colis** avec un compte administrateur.

## Conditions et limites

- Lancer ensemble les versions mises à jour de la gateway, des services expéditions, chauffeurs, véhicules et du frontend. Protéger les services internes de tout accès direct depuis le réseau public. Les identités proviennent de la gateway.
- Utiliser HTTPS ou localhost. La lecture caméra requiert un navigateur compatible avec BarcodeDetector. Une douchette clavier avec touche Entrée ou la saisie manuelle sont aussi possibles.
- La sélection porte sur des expéditions entières. Les dépôts sont configurables et partagés avec les scans. Le trajet interurbain se prépare étape par étape. Une sélection en livraison finale peut être ordonnée par l’optimiseur avant confirmation.
- Avant un pilote, tester en environnement intégré les migrations de données, les réservations concurrentes, les coupures entre services, la reprise après erreur et la lecture des étiquettes imprimées. Une panne entre validation distante et validation locale peut nécessiter une réconciliation manuelle.
