import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';

@Component({
  selector: 'simap-root',
  imports: [RouterOutlet],
  template: `<h1 class="p-8 text-2xl font-bold">SIMAP</h1>
    <router-outlet />`,
})
export class App {}
