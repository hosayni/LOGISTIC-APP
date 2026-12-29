import { test, expect } from '@playwright/test';
import { resolve, join } from 'node:path';
import { existsSync } from 'node:fs';

// Isolated Angular checks. No request reaches a real host or database.
const root = resolve(process.env['QA_DIST'] || 'dist/frontend-angular/browser');
const example = { id: 41, clientId: 7, trackingCode: 'SL-QA41', status: 'OUT_FOR_DELIVERY',
  originAddress: 'Casa', destinationAddress: 'Rabat', priority: 'STANDARD', paymentMode: 'COD',
  codAmount: 1500, createdAt: '2026-12-01', parcels: [{ id: 18, weightKg: 2, volumeM3: 0.02 }] };
for (const role of ['ADMIN', 'CLIENT', 'DRIVER', 'NEW_CLIENT']) {
  test('Angular hors ligne · ' + role, async ({page}) => {
    expect(existsSync(join(root, 'index.html'))).toBeTruthy();
    const signup = role === 'NEW_CLIENT';
    const email = 'qa@example.invalid';
    const user = {userId: 15, fullName: 'Test QA', role: signup ? 'CLIENT' : role, email};
    const token = 'fixture.' + Buffer.from(JSON.stringify({...user, sub: email, exp: Date.now()/1000+600})).toString('base64url') + '.fixture';
    const api: string[] = [];
    let collected: string | null = null;
    let delivered = false;
    let parcelCount = 0;
    let dispatched: number[] = [];
    const errors: string[] = [];
    page.on('pageerror', e => errors.push(e.message));
    await page.route('**/*', route => {
      const url = new URL(route.request().url());
      if (url.origin !== 'http://localhost') return route.abort();
      const path = url.pathname;
      if (!path.startsWith('/api/')) {
        const file = route.request().isNavigationRequest() ? 'index.html' : path.slice(1);
        return route.fulfill({path: join(root, file)});
      }
      api.push(path);
      if (path === '/api/shipments/scans')
        return route.fulfill({json:{...route.request().postDataJSON(), parcelId:18}});
      if (path.endsWith('/pod/verify-otp')) return route.fulfill({json:{verified:true,message:'Code validé'}});
      if (path.endsWith('/complete')) {
        collected = url.searchParams.get('received');
        delivered = collected === '1500';
        return route.fulfill({status:delivered ? 200 : 400, json:{id:21}});
      }
      if (path.startsWith('/api/auth/')) return route.fulfill({json: {...user, token}});
      if (signup && /^\/api\/(shipments|invoices)/.test(path))
        return route.fulfill({status:403, json:{message:'Profil client absent'}});
      if (path === '/api/shipments' && route.request().method() === 'POST') {
        parcelCount = route.request().postDataJSON().parcels.length;
        return route.fulfill({status:201,json:{...example,status:'CREATED'}});
      }
      if (path === '/api/drivers') return route.fulfill({json:[{id:3, ...user, status:'AVAILABLE'}]});
      if (path === '/api/vehicles/available') return route.fulfill({json:[{id:4, licensePlate:'QA', maxWeightKg:200,maxVolumeM3:5}]});
      if (path === '/api/route-plans/dispatch') {
        dispatched = route.request().postDataJSON().shipmentIds;
        return route.fulfill({json:{id:8}});
      }
      if (path === '/api/shipments') return route.fulfill({json:{content:[
        role === 'ADMIN' ? {...example, status:'CREATED', totalWeightKg:2, totalVolumeM3:0.02} : example
      ],totalElements:1,totalPages:1}});
      if (path === '/api/shipments/41') return route.fulfill({json:example});
      if (path === '/api/drivers/by-email') return route.fulfill({json:{id:3, ...user, status:'ON_DELIVERY'}});
      if (path === '/api/assignments/driver/3') return route.fulfill({json:delivered ? [] : [{id:21,shipmentId:41,
        driverId:3,vehicleId:4,routePlanId:8,originHub:'CASA',status:'ACTIVE',assignedAt:'2026-12-01'}]});
      return route.fulfill({json:[]});
    });
    await page.goto('http://localhost/' + (signup ? 'register' : 'login'));
    if (signup) await page.locator('[formcontrolname="fullName"]').fill(user.fullName);
    await page.locator('input[type=email]').fill(email);
    await page.locator('input[type=password]').fill('fixture-only');
    await page.locator('button[type=submit]').click();
    await expect(page).toHaveURL(/dashboard/);
    const routes = role === 'ADMIN' ? ['shipments','dispatch','scan','billing'] :
      role === 'DRIVER' ? ['vehicles','shipments','drivers'] : ['users','shipments','billing'];
    for (const path of ['dashboard', ...routes]) {
      if (path !== 'dashboard') await page.goto('http://localhost/' + path);
      await page.waitForLoadState('networkidle');
      const view = await page.locator('body').innerText();
      console.log(role, path, new URL(page.url()).pathname, view.replace(/\s+/g, ' ').slice(-290));
      if (['users','vehicles'].includes(path)) await expect(page).toHaveURL(/unauthorized/);
      if (path === 'shipments' && role === 'ADMIN') expect(view).toContain('SL-QA41');
      if (path === 'shipments' && role === 'CLIENT') {
        await page.getByText('+ Nouvelle expédition').first().click();
        await page.locator('[formcontrolname=originAddress]').fill('Casablanca');
        await page.locator('[formcontrolname=destinationAddress]').fill('Rabat');
        await page.getByText('+ Ajouter un colis').click();
        await page.getByText("Créer l'expédition", {exact:true}).click();
        await expect.poll(() => parcelCount).toBe(2);
      }
      if (path === 'dispatch') {
        await page.locator('#driverId').selectOption('3');
        await page.locator('select[formcontrolname=vehicleId]').first().selectOption('4');
        await page.locator('[formcontrolname=originHub]').fill('CASA');
        await page.locator('[formcontrolname=shipmentIds]').selectOption({index:0});
        await page.getByText('Valider la tournée', {exact:true}).click();
        await expect.poll(() => dispatched).toEqual([41]);
      }
      if (path === 'drivers') {
        expect(view).toContain('41');
        await page.getByText('Scanner la livraison').click();
        await expect(page.locator('#scan-route')).toHaveValue('8');
        await expect(page.locator('#scan-hub')).toHaveValue('CASA');
        await page.locator('#scan-code').fill('PCL-18');
        await page.locator('.scan-form button[type=submit]').click();
        await expect(page.locator('body')).toContainText('PCL-18 valide');
        await page.goto('http://localhost/drivers');
        await page.getByText('Valider avec photo').click();
        await page.getByPlaceholder('Code 6 chiffres').fill('123456');
        await page.getByRole('button',{name:'Vérifier',exact:true}).click();
        const confirm = page.getByText('Confirmer la livraison avec la preuve enregistrée');
        await page.getByPlaceholder('Montant encaissé').fill('1400');
        await confirm.click();
        await expect(page.locator('body')).toContainText('Vérifiez le paiement');
        expect(api.some(x => x.endsWith('/complete'))).toBe(false);
        await page.getByPlaceholder('Montant encaissé').fill('1500');
        await confirm.click();
        await expect.poll(() => collected).toBe('1500');
        await expect(page.locator('body')).toContainText('Livraison confirmee');
      }
    }
    await page.locator('.logout-button').click();
    await expect(page).toHaveURL(/login/);
    await page.goto('http://localhost/shipments');
    await expect(page).toHaveURL(/login/);
    console.log(role, [...new Set(api)].join(', '));
    expect(errors).toEqual([]);
  });
}
