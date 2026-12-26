export const driverSections = [
  {
    title: 'Ma tournée',
    links: [
      { label: 'Mes missions', route: '/drivers', description: 'Vérifier les adresses et les consignes, valider par photo ou signaler un échec.' },
      { label: 'Suivi en direct', route: '/tracking', description: 'Retrouver la position et les étapes du trajet avec un code de suivi.' },
      { label: 'Expéditions', route: '/shipments', description: 'Rechercher une expédition et mettre à jour son statut.' }
    ]
  },
  {
    title: 'Mon activité',
    links: [
      { label: 'Historique', route: '/drivers/history', description: 'Consulter les livraisons terminées, les échecs et les retours.' },
      { label: 'Mon profil', route: '/drivers/profile', description: 'Vérifier ma disponibilité, mon permis et mon temps de conduite restant.' }
    ]
  }
];
