import { test, expect, type Page } from '@playwright/test';
import { resolve, join } from 'node:path';

async function prepare(page: Page) {
  const root = resolve('dist/frontend-angular/browser');
  const email = 'admin@example.invalid';
  const user = {userId: 15, fullName: 'Admin QA', role: 'ADMIN', email};
  const token = 'test.' + Buffer.from(JSON.stringify({...user, sub: email, exp: Date.now()/1000+600}))
    .toString('base64url') + '.test';
  const vehicle = {id: 4, licensePlate:'TEST', maxWeightKg:200, maxVolumeM3:5, type:'VAN',status:'AVAILABLE'};
  const driver = {id:3, userId:6, status:'AVAILABLE', fullName:'Ali', licenseCategory:'B', remainingDrivingMinutes:100};
  const shipment = {id:41, trackingCode:'EX41', destinationAddress:'Rabat', status:'CREATED',
    totalWeightKg:2, totalVolumeM3:0.02, deliveryLat:34, deliveryLng:-6};
  const hub = {code:'CASA-01',label:'Casablanca',lat:33.5,lng:-7.6};
  const sends: any[] = [];
  let optimized: any;
  const errors: string[] = [];
  page.on('pageerror', err => errors.push(err.message));
  await page.route('**/*', route => {
    const url = new URL(route.request().url());
    if (url.origin !== 'http://localhost') return route.abort();
    const path = url.pathname;
    if (!path.startsWith('/api/')) {
      return route.fulfill({path: join(root, route.request().isNavigationRequest() ? 'index.html' : path.slice(1))});
    }
    if (path.startsWith('/api/auth/')) return route.fulfill({json: {...user,token}});
    if (path === '/api/drivers') return route.fulfill({json:[driver,{...driver, id:5,userId:7,fullName:'Badr'}]});
    if (path === '/api/vehicles/available') return route.fulfill({json:[vehicle,{...vehicle,id:7,licensePlate:'TEST2'}]});
    if (path === '/api/route-plans/hubs') return route.fulfill({json:[hub]});
    if (path === '/api/shipments/planning') return route.fulfill({json:[shipment,
      {...shipment,id:42,trackingCode:'EX42'}, {...shipment,id:43,trackingCode:'EX43',hub:'FES-01'},
      {...shipment,id:44,trackingCode:'EX44',blocked:'Adresse à corriger',status:'FAILED'}]});
    if (path === '/api/route-plans/optimize') {
      optimized = route.request().postDataJSON();
      return route.fulfill({json:{planId:10, totalDistanceKm:20, totalDurationMinutes:35,
        stops:[...optimized.stops].reverse().map((s,i)=>({...s,id:i+1,sequenceOrder:i+1}))}});
    }
    if (path === '/api/route-plans/preview') {
      return route.fulfill({json:{driverIds:[3,5], vehicleIds:[4,7], excluded:[], routes:[
        {driverId:3,vehicleId:4,shipmentIds:[41],weightKg:2,volumeM3:0.02},
        {driverId:5,vehicleId:7,shipmentIds:[42],weightKg:2,volumeM3:0.02}
      ]}});
    }
    if (path === '/api/route-plans/dispatch') {
      sends.push(route.request().postDataJSON());
      if (sends.length === 2) return route.fulfill({status:409, json:{message:'Véhicule réservé ailleurs'}});
      return route.fulfill({json:{id:8}});
    }
    return route.fulfill({json:[]});
  });
  await page.goto('http://localhost/login');
  await page.locator('input[type=email]').fill(email);
  await page.locator('input[type=password]').fill('fixture-only');
  await page.locator('button[type=submit]').click();
  await expect(page).toHaveURL(/dashboard/);
  await page.goto('http://localhost/dispatch');
  await page.locator('#originHub').selectOption('CASA-01');
  await expect(page.getByText(/Adresse à corriger/)).toBeVisible();
  await page.getByText('Ajouter les résultats (2)').click();
  return {sends,errors,optimized: () => optimized};
}

test('Dépôt, sélection, suggestion modifiable, optimisation et validation', async ({page}) => {
  const {sends,errors,optimized} = await prepare(page);
  await page.getByText('Proposer un chauffeur').click();
  await expect(page.locator('#driverId')).toHaveValue('3');
  await page.locator('#driverId').selectOption('5');
  await page.getByText('Optimiser l’ordre').click();
  await page.getByRole('button',{name:'Optimiser la tournée',exact:true}).click();
  await page.getByText('Appliquer cet ordre').click();
  expect(optimized()).toMatchObject({depotLat:33.5,depotLng:-7.6,maxPayloadKg:200,driverId:5});
  expect(optimized().stops[0]).toMatchObject({shipmentId:41,weightKg:2,lat:34,lng:-6});
  expect(sends[0]).toBeUndefined();
  await page.getByText('Lancer la livraison').click();
  await expect.poll(() => sends[0]).toMatchObject({driverId:5, vehicleId:4, originHub:'CASA-01',shipmentIds:[42,41]});
  expect(errors).toEqual([]);
});

test('La répartition bloque les doublons et conserve le résultat de chaque tournée', async ({page}) => {
  const {sends,errors} = await prepare(page);
  await page.getByText('Répartir en plusieurs tournées').click();
  const dialog = page.getByRole('dialog');
  const submit = dialog.getByRole('button',{name:'Confirmer les tournées (2)'});
  await expect(submit).toBeEnabled();
  const first = dialog.getByLabel('Chauffeur').first();
  await first.selectOption({index:1});
  await expect(submit).toBeDisabled();
  await first.selectOption({index:0});
  expect(sends).toHaveLength(0);
  await submit.click();
  await expect(dialog.getByText('Tournée #8 confirmée')).toBeVisible();
  await expect(dialog.getByText('Véhicule réservé ailleurs')).toBeVisible();
  expect(sends.map(s=>s.shipmentIds)).toEqual([[41],[42]]);
  await dialog.getByText('Voir les affectations').click();
  await expect(page.locator('.assignment-form-panel input[type=checkbox]:checked')).toHaveCount(1);
  await page.getByLabel('Dépôt par défaut').check();
  await page.reload();
  await expect(page.locator('#originHub')).toHaveValue('CASA-01');
  await page.goto('http://localhost/scan');
  await expect(page.locator('#scan-hub')).toHaveValue('CASA-01');
  await page.goto('http://localhost/scan?operation=HUB_RECEIVE&hub=FES-01&route=12');
  await expect(page.locator('#scan-hub')).toHaveValue('FES-01');
  expect(errors).toEqual([]);
});
