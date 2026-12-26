import { Component, input } from '@angular/core';

@Component({
  selector: 'app-tracking-icon',
  standalone: true,
  host: { 'aria-hidden': 'true' },
  styles: [':host { display: inline-flex; width: 1.15em; height: 1.15em; flex: none; vertical-align: middle; } svg { width: 100%; height: 100%; }'],
  template: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
    @switch (name()) {
      @case ('truck') { <path d="M1.5 5h13v12H1.5zM14.5 9h4l4 4v4h-8M17 9v5h5"/><circle cx="6" cy="18" r="2"/><circle cx="18" cy="18" r="2"/> }
      @case ('route') { <circle cx="5" cy="18" r="2.5"/><circle cx="19" cy="6" r="2.5"/><path d="M7.5 18h8a4 4 0 0 0 0-8h-7a4 4 0 0 1 0-8H13"/> }
      @case ('check') { <circle cx="12" cy="12" r="9"/><path d="m8 12 3 3 5-6"/> }
      @case ('alert') { <path d="M10.3 4.5 2.4 18a2 2 0 0 0 1.7 3h15.8a2 2 0 0 0 1.7-3L13.7 4.5a2 2 0 0 0-3.4 0Z"/><path d="M12 9v4m0 4h.01"/> }
      @case ('pin') { <path d="M20 10c0 5.7-8 11-8 11S4 15.7 4 10a8 8 0 1 1 16 0Z"/><circle cx="12" cy="10" r="2.5"/> }
      @case ('clock') { <circle cx="12" cy="12" r="9"/><path d="M12 7v5l4 2"/> }
      @case ('speed') { <path d="M4.8 18a9 9 0 1 1 14.4 0M12 12l4-4M5 14h2m10 0h2M12 5v2"/><circle cx="12" cy="12" r="1"/> }
      @case ('play') { <path d="m8 5 12 7-12 7Z" fill="currentColor" stroke="none"/> }
      @case ('pause') { <path d="M8 5v14M16 5v14" stroke-width="3"/> }
      @case ('reset') { <path d="M4 11a8 8 0 1 1 .7 5M4 5v6h6"/> }
      @case ('expand') { <path d="M4 9V4h5m6 0h5v5m0 6v5h-5m-6 0H4v-5"/> }
      @case ('shrink') { <path d="M9 4v5H4m16 0h-5V4m0 16v-5h5M4 15h5v5"/> }
      @case ('target') { <circle cx="12" cy="12" r="7"/><circle cx="12" cy="12" r="2"/><path d="M12 2v3m0 14v3M2 12h3m14 0h3"/> }
      @case ('signal') { <path d="M3 19h.01M7 15v4m5-8v8m5-12v12m4-16v16"/> }
      @case ('history') { <path d="M3 11a9 9 0 1 1 2 7M3 5v6h6m3-4v5l4 2"/> }
      @case ('search') { <circle cx="10.5" cy="10.5" r="6.5"/><path d="m16 16 5 5"/> }
      @case ('plus') { <path d="M12 5v14M5 12h14"/> }
      @case ('arrow') { <path d="M5 12h14m-6-6 6 6-6 6"/> }
      @case ('box') { <path d="m3 7 9-4 9 4v10l-9 4-9-4V7Zm0 0 9 4 9-4m-9 4v10M7.5 5l9 4"/> }
      @case ('link') { <path d="M10 13a4 4 0 0 0 6 0l3-3a4 4 0 0 0-6-6l-2 2m3 5a4 4 0 0 0-6 0l-3 3a4 4 0 0 0 6 6l2-2"/> }
      @case ('chevron') { <path d="m9 5 7 7-7 7"/> }
      @case ('layers') { <path d="m12 3 9 5-9 5-9-5 9-5Zm-9 9 9 5 9-5M3 16l9 5 9-5"/> }
      @default { <circle cx="12" cy="12" r="9"/><path d="M12 11v5m0-8h.01"/> }
    }
  </svg>`
})
export class TrackingIconComponent {
  readonly name = input.required<string>();
}
