import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';

@Component({
  selector: 'simap-root',
  imports: [RouterOutlet],
  template: `<h1 class="bg-noche p-8 text-2xl font-bold text-blanco">SIMAP</h1><router-outlet />`,
})
export class App {}